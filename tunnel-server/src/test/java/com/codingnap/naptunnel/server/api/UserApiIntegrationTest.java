package com.codingnap.naptunnel.server.api;

import com.auth0.jwt.JWT;
import com.auth0.jwt.algorithms.Algorithm;
import com.codingnap.naptunnel.server.persistence.entity.RequestLogEntity;
import com.codingnap.naptunnel.server.persistence.repository.RequestLogRepository;
import com.codingnap.naptunnel.server.persistence.service.SessionAuditService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class UserApiIntegrationTest {

    private static final String TEST_JWT_SECRET = "test-codingnap-jwt-secret-key-for-hs256";
    private static final ObjectMapper MAPPER = new ObjectMapper();

    @LocalServerPort
    private int port;

    @Autowired
    private SessionAuditService sessionAuditService;

    @Autowired
    private RequestLogRepository requestLogRepository;

    private String mintCodingNapJwt(long userId, String username, String name, String tokenType) {
        return JWT.create()
                .withClaim("token_type", tokenType)
                .withClaim("user_id", userId)
                .withClaim("username", username)
                .withClaim("name", name)
                .withExpiresAt(Date.from(Instant.now().plusSeconds(3600)))
                .sign(Algorithm.HMAC256(TEST_JWT_SECRET));
    }

    @Test
    void enforcesJwtAuthAndUserIsolation() throws Exception {
        HttpClient client = HttpClient.newHttpClient();
        String base = "http://127.0.0.1:" + port + "/_tunnel/api";

        // 1. Missing token -> 401
        HttpResponse<String> noAuth = client.send(
                HttpRequest.newBuilder(URI.create(base + "/me")).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(401, noAuth.statusCode());

        // 2. Refresh token rejected -> 401
        String refreshJwt = mintCodingNapJwt(101L, "alice", "Alice", "refresh");
        HttpResponse<String> refreshAttempt = client.send(
                HttpRequest.newBuilder(URI.create(base + "/me"))
                        .header("Authorization", "Bearer " + refreshJwt)
                        .GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(401, refreshAttempt.statusCode());

        // 3. Alice authenticates and creates an API key + reserves a subdomain
        String aliceJwt = mintCodingNapJwt(101L, "alice", "Alice", "access");
        String bobJwt = mintCodingNapJwt(202L, "bob", "Bob", "access");

        HttpResponse<String> meRes = client.send(
                HttpRequest.newBuilder(URI.create(base + "/me"))
                        .header("Authorization", "Bearer " + aliceJwt)
                        .GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, meRes.statusCode());
        assertEquals("alice", MAPPER.readTree(meRes.body()).get("username").asText());

        HttpResponse<String> createKeyRes = client.send(
                HttpRequest.newBuilder(URI.create(base + "/keys"))
                        .header("Authorization", "Bearer " + aliceJwt)
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString("{\"name\":\"alice-mac\"}"))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(201, createKeyRes.statusCode());
        JsonNode createdKey = MAPPER.readTree(createKeyRes.body());
        String aliceKeyId = createdKey.get("id").asText();
        assertTrue(createdKey.get("apiKey").asText().startsWith("nt_live_"));

        // 4. Bob sees 0 keys, cannot revoke Alice's key, cannot bind subdomain to Alice's key
        HttpResponse<String> bobKeysRes = client.send(
                HttpRequest.newBuilder(URI.create(base + "/keys"))
                        .header("Authorization", "Bearer " + bobJwt)
                        .GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, bobKeysRes.statusCode());
        assertEquals(0, MAPPER.readTree(bobKeysRes.body()).size());

        HttpResponse<String> bobRevokeAlice = client.send(
                HttpRequest.newBuilder(URI.create(base + "/keys/" + aliceKeyId))
                        .header("Authorization", "Bearer " + bobJwt)
                        .DELETE().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(404, bobRevokeAlice.statusCode());

        HttpResponse<String> bobReserveWithAliceKey = client.send(
                HttpRequest.newBuilder(URI.create(base + "/subdomains"))
                        .header("Authorization", "Bearer " + bobJwt)
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(
                                "{\"subdomain\":\"aliceapp\",\"apiKeyId\":\"" + aliceKeyId + "\"}"))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(403, bobReserveWithAliceKey.statusCode());

        // 5. Alice reserves & releases her subdomain
        HttpResponse<String> aliceReserve = client.send(
                HttpRequest.newBuilder(URI.create(base + "/subdomains"))
                        .header("Authorization", "Bearer " + aliceJwt)
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(
                                "{\"subdomain\":\"aliceapp\",\"apiKeyId\":\"" + aliceKeyId + "\"}"))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(201, aliceReserve.statusCode());
        String subId = MAPPER.readTree(aliceReserve.body()).get("id").asText();

        HttpResponse<String> aliceRelease = client.send(
                HttpRequest.newBuilder(URI.create(base + "/subdomains/" + subId))
                        .header("Authorization", "Bearer " + aliceJwt)
                        .DELETE().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, aliceRelease.statusCode());
    }

    @Test
    void enforcesPerAccountSubdomainQuotaAndAdminOverride() throws Exception {
        HttpClient client = HttpClient.newHttpClient();
        String apiBase = "http://127.0.0.1:" + port + "/_tunnel/api";
        String adminBase = "http://127.0.0.1:" + port + "/_tunnel/admin";
        String carolJwt = mintCodingNapJwt(303L, "carol", "Carol", "access");

        // 1. Default account quota is 10
        HttpResponse<String> meRes = client.send(
                HttpRequest.newBuilder(URI.create(apiBase + "/me"))
                        .header("Authorization", "Bearer " + carolJwt)
                        .GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, meRes.statusCode());
        JsonNode meJson = MAPPER.readTree(meRes.body());
        assertEquals(10, meJson.get("maxSubdomains").asInt());
        assertEquals(0, meJson.get("usedSubdomains").asInt());

        // 2. Admin customizes Carol's account limit to 2 in DB
        HttpResponse<String> updateQuota = client.send(
                HttpRequest.newBuilder(URI.create(adminBase + "/accounts/303/quota"))
                        .header("X-Admin-Key", "test-admin-secret")
                        .header("Content-Type", "application/json")
                        .PUT(HttpRequest.BodyPublishers.ofString("{\"maxSubdomains\":2,\"username\":\"carol\"}"))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, updateQuota.statusCode());
        assertEquals(2, MAPPER.readTree(updateQuota.body()).get("maxSubdomains").asInt());

        // 3. Carol creates two API keys and reserves 2 subdomains across them
        HttpResponse<String> key1Res = client.send(
                HttpRequest.newBuilder(URI.create(apiBase + "/keys"))
                        .header("Authorization", "Bearer " + carolJwt)
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString("{\"name\":\"carol-k1\"}"))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        String key1Id = MAPPER.readTree(key1Res.body()).get("id").asText();

        HttpResponse<String> key2Res = client.send(
                HttpRequest.newBuilder(URI.create(apiBase + "/keys"))
                        .header("Authorization", "Bearer " + carolJwt)
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString("{\"name\":\"carol-k2\"}"))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        String key2Id = MAPPER.readTree(key2Res.body()).get("id").asText();

        assertEquals(201, client.send(
                HttpRequest.newBuilder(URI.create(apiBase + "/subdomains"))
                        .header("Authorization", "Bearer " + carolJwt)
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString("{\"subdomain\":\"carol1\",\"apiKeyId\":\"" + key1Id + "\"}"))
                        .build(),
                HttpResponse.BodyHandlers.ofString()).statusCode());

        assertEquals(201, client.send(
                HttpRequest.newBuilder(URI.create(apiBase + "/subdomains"))
                        .header("Authorization", "Bearer " + carolJwt)
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString("{\"subdomain\":\"carol2\",\"apiKeyId\":\"" + key2Id + "\"}"))
                        .build(),
                HttpResponse.BodyHandlers.ofString()).statusCode());

        // 4. 3rd subdomain on the same account is rejected with 409
        HttpResponse<String> blocked = client.send(
                HttpRequest.newBuilder(URI.create(apiBase + "/subdomains"))
                        .header("Authorization", "Bearer " + carolJwt)
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString("{\"subdomain\":\"carol3\",\"apiKeyId\":\"" + key2Id + "\"}"))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(409, blocked.statusCode());

        // 5. Admin raises Carol's quota to 3 -> 3rd subdomain now succeeds
        assertEquals(200, client.send(
                HttpRequest.newBuilder(URI.create(adminBase + "/accounts/303/quota"))
                        .header("X-Admin-Key", "test-admin-secret")
                        .header("Content-Type", "application/json")
                        .PUT(HttpRequest.BodyPublishers.ofString("{\"maxSubdomains\":3}"))
                        .build(),
                HttpResponse.BodyHandlers.ofString()).statusCode());

        assertEquals(201, client.send(
                HttpRequest.newBuilder(URI.create(apiBase + "/subdomains"))
                        .header("Authorization", "Bearer " + carolJwt)
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString("{\"subdomain\":\"carol3\",\"apiKeyId\":\"" + key2Id + "\"}"))
                        .build(),
                HttpResponse.BodyHandlers.ofString()).statusCode());
    }

    @Test
    void paginatesRequestLogsAndPurgesOlderThanSevenDays() throws Exception {
        HttpClient client = HttpClient.newHttpClient();
        String apiBase = "http://127.0.0.1:" + port + "/_tunnel/api";
        String daveJwt = mintCodingNapJwt(404L, "dave", "Dave", "access");

        // 1. Create an API key and open a session for Dave
        HttpResponse<String> keyRes = client.send(
                HttpRequest.newBuilder(URI.create(apiBase + "/keys"))
                        .header("Authorization", "Bearer " + daveJwt)
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString("{\"name\":\"dave-key\"}"))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        UUID keyId = UUID.fromString(MAPPER.readTree(keyRes.body()).get("id").asText());
        UUID sessionId = UUID.randomUUID();
        sessionAuditService.recordSessionOpened(sessionId, keyId, "davelogs", 3000, "127.0.0.1");

        // 2. Insert 5 recent logs + 2 expired logs (8 days old)
        Instant now = Instant.now();
        for (int i = 1; i <= 5; i++) {
            RequestLogEntity recent = new RequestLogEntity(
                    sessionId, UUID.randomUUID(), "GET", "/recent/" + i, 200, 0, 10, 5, "127.0.0.1");
            recent.setCreatedAt(now.minusSeconds(60L - i));
            requestLogRepository.save(recent);
        }
        for (int i = 1; i <= 2; i++) {
            RequestLogEntity old = new RequestLogEntity(
                    sessionId, UUID.randomUUID(), "GET", "/old/" + i, 200, 0, 10, 5, "127.0.0.1");
            old.setCreatedAt(now.minus(Duration.ofDays(8)));
            requestLogRepository.save(old);
        }

        // 3. Purge logs older than 7 days -> removes exactly the 2 expired logs
        int purged = sessionAuditService.purgeExpiredRequestLogs();
        assertEquals(2, purged);

        // 4. Paginate remaining 5 logs with size=2
        HttpResponse<String> page0Res = client.send(
                HttpRequest.newBuilder(URI.create(apiBase + "/sessions/" + sessionId + "/logs?page=0&size=2"))
                        .header("Authorization", "Bearer " + daveJwt)
                        .GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, page0Res.statusCode());
        JsonNode p0 = MAPPER.readTree(page0Res.body());
        assertEquals(2, p0.get("items").size());
        assertEquals(5, p0.get("totalElements").asInt());
        assertEquals(3, p0.get("totalPages").asInt());
        assertTrue(p0.get("hasNext").asBoolean());
        assertFalse(p0.get("hasPrevious").asBoolean());

        HttpResponse<String> page2Res = client.send(
                HttpRequest.newBuilder(URI.create(apiBase + "/sessions/" + sessionId + "/logs?page=2&size=2"))
                        .header("Authorization", "Bearer " + daveJwt)
                        .GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, page2Res.statusCode());
        JsonNode p2 = MAPPER.readTree(page2Res.body());
        assertEquals(1, p2.get("items").size());
        assertFalse(p2.get("hasNext").asBoolean());
        assertTrue(p2.get("hasPrevious").asBoolean());
    }
}
