package com.codingnap.naptunnel.server.ratelimit;

import com.codingnap.naptunnel.common.dto.HttpResponseMeta;
import com.codingnap.naptunnel.common.dto.TunnelInitPayload;
import com.codingnap.naptunnel.common.dto.TunnelRegisteredPayload;
import com.codingnap.naptunnel.common.protocol.FrameCodec;
import com.codingnap.naptunnel.common.protocol.FrameType;
import com.codingnap.naptunnel.common.protocol.TunnelFrame;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.net.http.WebSocketHandshakeException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "naptunnel.rate-limit.enabled=true",
        "naptunnel.rate-limit.store=memory",
        "naptunnel.rate-limit.proxy-ip-rpm=60",
        "naptunnel.rate-limit.proxy-ip-burst=3",
        "naptunnel.rate-limit.proxy-key-rpm=600",
        "naptunnel.rate-limit.proxy-key-burst=120",
        "naptunnel.rate-limit.ws-handshake-rpm=60",
        "naptunnel.rate-limit.ws-handshake-burst=3",
        "naptunnel.rate-limit.user-api-rpm=60",
        "naptunnel.rate-limit.user-api-burst=3",
        "naptunnel.rate-limit.admin-api-rpm=60",
        "naptunnel.rate-limit.admin-api-burst=3"
})
class RateLimitIntegrationTest {

    private static final String ADMIN_KEY = "test-admin-secret";
    private static final ObjectMapper MAPPER = new ObjectMapper();

    @LocalServerPort
    private int port;

    @Autowired
    private InMemoryRateLimitStore rateLimitStore;

    @BeforeEach
    void resetBuckets() {
        rateLimitStore.clear();
    }

    @Test
    void rateLimitsControlPlaneUserApiAndExemptsHealth() throws Exception {
        HttpClient client = HttpClient.newHttpClient();
        URI meUri = URI.create("http://127.0.0.1:" + port + "/_tunnel/api/me");
        URI healthUri = URI.create("http://127.0.0.1:" + port + "/_tunnel/health");

        for (int i = 0; i < 3; i++) {
            HttpResponse<String> res = client.send(
                    HttpRequest.newBuilder(meUri).header("X-Real-IP", "10.0.0.1").GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(401, res.statusCode());
            assertTrue(res.headers().firstValue("X-RateLimit-Limit").isPresent());
        }

        HttpResponse<String> throttled = client.send(
                HttpRequest.newBuilder(meUri).header("X-Real-IP", "10.0.0.1").GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(429, throttled.statusCode());
        assertTrue(throttled.headers().firstValue("Retry-After").isPresent());
        assertTrue(throttled.body().contains("rate_limit_exceeded"));

        // Health endpoint remains unaffected
        HttpResponse<String> health = client.send(
                HttpRequest.newBuilder(healthUri).header("X-Real-IP", "10.0.0.1").GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, health.statusCode());
    }

    @Test
    void rateLimitsWebSocketHandshakesBeforeAuth() throws Exception {
        HttpClient client = HttpClient.newHttpClient();
        URI wsUri = URI.create("ws://127.0.0.1:" + port + "/_tunnel/connect");

        for (int i = 0; i < 3; i++) {
            HttpResponse<?> response = attemptFailedWebSocketHandshake(client, wsUri, "10.0.0.2");
            assertEquals(401, response.statusCode());
        }

        HttpResponse<?> throttled = attemptFailedWebSocketHandshake(client, wsUri, "10.0.0.2");
        assertEquals(429, throttled.statusCode());
        assertTrue(throttled.headers().firstValue("Retry-After").isPresent());
    }

    private HttpResponse<?> attemptFailedWebSocketHandshake(HttpClient client, URI wsUri, String realIp)
            throws Exception {
        try {
            client.newWebSocketBuilder()
                    .header("X-Real-IP", realIp)
                    .buildAsync(wsUri, new WebSocket.Listener() {})
                    .get(5, TimeUnit.SECONDS);
            throw new AssertionError("Expected WebSocket handshake to fail");
        } catch (ExecutionException e) {
            Throwable cause = e.getCause();
            if (cause instanceof WebSocketHandshakeException wse) {
                return wse.getResponse();
            }
            throw e;
        }
    }

    @Test
    void rateLimitsPublicProxyByVisitorIpAndPerApiKeyOverride() throws Exception {
        HttpClient client = HttpClient.newHttpClient();

        // 1. Create an API key with custom rateLimitRpm=2 via Admin API
        HttpResponse<String> createRes = client.send(
                HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/_tunnel/admin/keys"))
                        .header("X-Admin-Key", ADMIN_KEY)
                        .header("X-Real-IP", "10.0.0.3")
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(
                                "{\"name\":\"limited-key\",\"maxTunnels\":2,\"rateLimitRpm\":2}"))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(201, createRes.statusCode());
        JsonNode created = MAPPER.readTree(createRes.body());
        String apiKey = created.get("apiKey").asText();
        String keyId = created.get("id").asText();
        assertEquals(2, created.get("rateLimitRpm").asInt());

        // 2. Open a minimal echo WebSocket tunnel using that key
        CompletableFuture<String> registeredSubdomain = new CompletableFuture<>();
        WebSocket ws = client.newWebSocketBuilder()
                .header("Authorization", "Bearer " + apiKey)
                .header("X-Real-IP", "10.0.0.4")
                .buildAsync(URI.create("ws://127.0.0.1:" + port + "/_tunnel/connect"), new WebSocket.Listener() {
                    @Override
                    public CompletionStage<?> onBinary(WebSocket webSocket, ByteBuffer data, boolean last) {
                        byte[] bytes = new byte[data.remaining()];
                        data.get(bytes);
                        TunnelFrame frame = FrameCodec.decode(ByteBuffer.wrap(bytes));
                        if (frame.type() == FrameType.TUNNEL_REGISTERED) {
                            TunnelRegisteredPayload payload = FrameCodec.fromJson(
                                    frame.metadataJson(), TunnelRegisteredPayload.class);
                            registeredSubdomain.complete(payload.subdomain());
                        } else if (frame.type() == FrameType.HTTP_REQ_END) {
                            UUID reqId = frame.requestId();
                            HttpResponseMeta meta = new HttpResponseMeta(200, Map.of("Content-Type", List.of("text/plain")));
                            webSocket.sendBinary(ByteBuffer.wrap(FrameCodec.encode(
                                    TunnelFrame.dataMeta(FrameType.HTTP_RES_START, reqId, FrameCodec.toJson(meta)))), true);
                            webSocket.sendBinary(ByteBuffer.wrap(FrameCodec.encode(
                                    TunnelFrame.dataChunk(FrameType.HTTP_RES_CHUNK, reqId, "ok".getBytes(StandardCharsets.UTF_8)))), true);
                            webSocket.sendBinary(ByteBuffer.wrap(FrameCodec.encode(
                                    TunnelFrame.dataEnd(FrameType.HTTP_RES_END, reqId))), true);
                        }
                        webSocket.request(1);
                        return null;
                    }
                })
                .get(5, TimeUnit.SECONDS);

        try {
            TunnelInitPayload init = new TunnelInitPayload("rltest", 3000, "test-cli");
            ws.sendBinary(ByteBuffer.wrap(FrameCodec.encode(
                    TunnelFrame.control(FrameType.TUNNEL_INIT, FrameCodec.toJson(init)))), true).get(5, TimeUnit.SECONDS);
            String sub = registeredSubdomain.get(5, TimeUnit.SECONDS);
            assertEquals("rltest", sub);

            URI proxyUri = URI.create("http://rltest.lvh.me:" + port + "/ping");

            // 3. Send 2 requests from DIFFERENT visitor IPs -> succeeds (consumes key burst=2)
            for (int i = 1; i <= 2; i++) {
                HttpResponse<String> ok = client.send(
                        HttpRequest.newBuilder(proxyUri)
                                .header("X-Real-IP", "203.0.113." + i)
                                .GET().build(),
                        HttpResponse.BodyHandlers.ofString());
                assertEquals(200, ok.statusCode());
                assertTrue(ok.headers().firstValue("X-RateLimit-Limit").isPresent());
            }

            // 4. 3rd request from a fresh visitor IP -> rejected by per-API-key limit (429)
            HttpResponse<String> keyLimited = client.send(
                    HttpRequest.newBuilder(proxyUri)
                            .header("X-Real-IP", "203.0.113.99")
                            .GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(429, keyLimited.statusCode());
            assertTrue(keyLimited.headers().firstValue("Retry-After").isPresent());

            // 5. Verify PATCH /_tunnel/admin/keys/{id}/rate-limit updates the key
            HttpResponse<String> patchRes = client.send(
                    HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/_tunnel/admin/keys/" + keyId + "/rate-limit"))
                            .header("X-Admin-Key", ADMIN_KEY)
                            .header("X-Real-IP", "10.0.0.3")
                            .header("Content-Type", "application/json")
                            .method("PATCH", HttpRequest.BodyPublishers.ofString("{\"rateLimitRpm\":500}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(200, patchRes.statusCode());
            assertEquals(500, MAPPER.readTree(patchRes.body()).get("rateLimitRpm").asInt());
        } finally {
            ws.sendClose(WebSocket.NORMAL_CLOSURE, "done");
        }
    }
}
