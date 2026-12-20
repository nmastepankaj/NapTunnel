package com.codingnap.naptunnel.server.api;

import com.auth0.jwt.JWT;
import com.auth0.jwt.algorithms.Algorithm;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class UserApiIntegrationTest {

    private static final String TEST_JWT_SECRET = "test-codingnap-jwt-secret-key-for-hs256";
    private static final ObjectMapper MAPPER = new ObjectMapper();

    @LocalServerPort
    private int port;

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
}
