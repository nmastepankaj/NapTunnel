package com.codingnap.naptunnel.server;

import com.codingnap.naptunnel.common.dto.HttpRequestMeta;
import com.codingnap.naptunnel.common.dto.HttpResponseMeta;
import com.codingnap.naptunnel.common.dto.TunnelErrorPayload;
import com.codingnap.naptunnel.common.dto.TunnelInitPayload;
import com.codingnap.naptunnel.common.dto.TunnelRegisteredPayload;
import com.codingnap.naptunnel.common.protocol.FrameCodec;
import com.codingnap.naptunnel.common.protocol.FrameType;
import com.codingnap.naptunnel.common.protocol.ProtocolConstants;
import com.codingnap.naptunnel.common.protocol.TunnelFrame;
import com.codingnap.naptunnel.common.util.HeaderFilter;
import com.codingnap.naptunnel.server.persistence.entity.RequestLogEntity;
import com.codingnap.naptunnel.server.persistence.entity.TunnelSessionEntity;
import com.codingnap.naptunnel.server.persistence.repository.RequestLogRepository;
import com.codingnap.naptunnel.server.persistence.repository.TunnelSessionRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class TunnelEndToEndTest {

    private static final String ADMIN_KEY = "test-admin-secret";
    private static final ObjectMapper MAPPER = new ObjectMapper();

    @LocalServerPort
    private int serverPort;

    @Autowired
    private TunnelSessionRepository sessionRepository;

    @Autowired
    private RequestLogRepository requestLogRepository;

    private HttpServer localApp;
    private int localAppPort;
    private byte[] expectedBinaryPayload;

    @BeforeEach
    void startLocalApp() throws Exception {
        expectedBinaryPayload = new byte[200 * 1024]; // 200 KB -> spans 4 x 64 KB chunks
        for (int i = 0; i < expectedBinaryPayload.length; i++) {
            expectedBinaryPayload[i] = (byte) (i * 31 + 7);
        }

        localApp = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        localAppPort = localApp.getAddress().getPort();

        localApp.createContext("/hello", exchange -> {
            String query = exchange.getRequestURI().getQuery();
            byte[] resp = ("Hello " + (query != null ? query : "world")).getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("X-Local-App", "naptunnel-test");
            exchange.sendResponseHeaders(200, resp.length);
            exchange.getResponseBody().write(resp);
            exchange.close();
        });

        localApp.createContext("/echo", exchange -> {
            byte[] body = exchange.getRequestBody().readAllBytes();
            String contentType = exchange.getRequestHeaders().getFirst("Content-Type");
            if (contentType != null) {
                exchange.getResponseHeaders().add("Content-Type", contentType);
            }
            exchange.sendResponseHeaders(201, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });

        localApp.createContext("/binary", exchange -> {
            exchange.getResponseHeaders().add("Content-Type", "application/octet-stream");
            exchange.sendResponseHeaders(200, expectedBinaryPayload.length);
            exchange.getResponseBody().write(expectedBinaryPayload);
            exchange.close();
        });

        localApp.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        localApp.start();
    }

    @AfterEach
    void stopLocalApp() {
        if (localApp != null) {
            localApp.stop(0);
        }
    }

    @Test
    void enforcesAuthReservedSubdomainsProxyingAndAuditLogging() throws Exception {
        HttpClient httpClient = HttpClient.newHttpClient();

        // 0. Unauthenticated WebSocket handshake MUST be rejected (401)
        assertThrows(CompletionException.class, () -> httpClient.newWebSocketBuilder()
                .buildAsync(URI.create("ws://127.0.0.1:" + serverPort + ProtocolConstants.WS_CONNECT_PATH),
                        new WebSocket.Listener() {})
                .join());

        // 1. Mint two API keys via Admin API
        JsonNode keyA = createApiKey(httpClient, "laptop-a", 2);
        JsonNode keyB = createApiKey(httpClient, "laptop-b", 2);
        String tokenA = keyA.get("apiKey").asText();
        String tokenB = keyB.get("apiKey").asText();
        UUID keyAId = UUID.fromString(keyA.get("id").asText());

        // 2. Reserve subdomain "demo" for Key A
        HttpResponse<String> reserveRes = httpClient.send(
                HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + serverPort + "/_tunnel/admin/subdomains"))
                        .header("X-Admin-Key", ADMIN_KEY)
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(
                                "{\"subdomain\":\"demo\",\"apiKeyId\":\"" + keyAId + "\"}"))
                        .build(),
                HttpResponse.BodyHandlers.ofString()
        );
        assertEquals(201, reserveRes.statusCode());

        // 3. Key B attempting to claim reserved subdomain "demo" MUST receive TUNNEL_ERROR
        CompletableFuture<TunnelErrorPayload> errFuture = new CompletableFuture<>();
        ReentrantLock lockB = new ReentrantLock();
        WebSocket wsB = httpClient.newWebSocketBuilder()
                .header("Authorization", "Bearer " + tokenB)
                .buildAsync(URI.create("ws://127.0.0.1:" + serverPort + ProtocolConstants.WS_CONNECT_PATH), new WebSocket.Listener() {
                    private final ByteArrayOutputStream frag = new ByteArrayOutputStream();

                    @Override
                    public void onOpen(WebSocket webSocket) {
                        webSocket.request(1);
                    }

                    @Override
                    public CompletionStage<?> onBinary(WebSocket webSocket, ByteBuffer data, boolean last) {
                        byte[] bytes = new byte[data.remaining()];
                        data.get(bytes);
                        frag.writeBytes(bytes);
                        if (last) {
                            TunnelFrame frame = FrameCodec.decode(frag.toByteArray());
                            frag.reset();
                            if (frame.type() == FrameType.TUNNEL_ERROR) {
                                errFuture.complete(FrameCodec.fromJson(frame.metadataJson(), TunnelErrorPayload.class));
                            }
                        }
                        webSocket.request(1);
                        return CompletableFuture.completedFuture(null);
                    }
                }).join();
        sendLocked(wsB, lockB, TunnelFrame.control(
                FrameType.TUNNEL_INIT, FrameCodec.toJson(new TunnelInitPayload("demo", localAppPort, "test"))));
        TunnelErrorPayload errPayload = errFuture.get(5, TimeUnit.SECONDS);
        assertEquals("TUNNEL_INIT_REJECTED", errPayload.code());

        // 4. Key A connects and claims its reserved subdomain "demo"
        CompletableFuture<TunnelRegisteredPayload> registeredFuture = new CompletableFuture<>();
        ExecutorService workers = Executors.newVirtualThreadPerTaskExecutor();
        ReentrantLock wsSendLock = new ReentrantLock();
        ConcurrentHashMap<UUID, ByteArrayOutputStream> reqBodies = new ConcurrentHashMap<>();
        ConcurrentHashMap<UUID, HttpRequestMeta> reqMetas = new ConcurrentHashMap<>();

        WebSocket ws = httpClient.newWebSocketBuilder()
                .header("Authorization", "Bearer " + tokenA)
                .buildAsync(URI.create("ws://127.0.0.1:" + serverPort + ProtocolConstants.WS_CONNECT_PATH), new WebSocket.Listener() {
                    private final ByteArrayOutputStream frag = new ByteArrayOutputStream();

                    @Override
                    public void onOpen(WebSocket webSocket) {
                        webSocket.request(1);
                    }

                    @Override
                    public CompletionStage<?> onBinary(WebSocket webSocket, ByteBuffer data, boolean last) {
                        byte[] bytes = new byte[data.remaining()];
                        data.get(bytes);
                        frag.writeBytes(bytes);
                        if (last) {
                            TunnelFrame frame = FrameCodec.decode(frag.toByteArray());
                            frag.reset();
                            switch (frame.type()) {
                                case TUNNEL_REGISTERED -> registeredFuture.complete(
                                        FrameCodec.fromJson(frame.metadataJson(), TunnelRegisteredPayload.class));
                                case HTTP_REQ_START -> {
                                    reqMetas.put(frame.requestId(), FrameCodec.fromJson(frame.metadataJson(), HttpRequestMeta.class));
                                    reqBodies.put(frame.requestId(), new ByteArrayOutputStream());
                                }
                                case HTTP_REQ_CHUNK -> reqBodies.get(frame.requestId()).writeBytes(frame.payload());
                                case HTTP_REQ_END -> {
                                    UUID reqId = frame.requestId();
                                    HttpRequestMeta meta = reqMetas.remove(reqId);
                                    byte[] body = reqBodies.remove(reqId).toByteArray();
                                    workers.submit(() -> forwardToLocal(webSocket, wsSendLock, httpClient, reqId, meta, body));
                                }
                                default -> {
                                }
                            }
                        }
                        webSocket.request(1);
                        return CompletableFuture.completedFuture(null);
                    }
                }).join();

        UUID sessionId;
        try {
            TunnelInitPayload init = new TunnelInitPayload("demo", localAppPort, "test");
            sendLocked(ws, wsSendLock, TunnelFrame.control(FrameType.TUNNEL_INIT, FrameCodec.toJson(init)));

            TunnelRegisteredPayload reg = registeredFuture.get(5, TimeUnit.SECONDS);
            assertEquals("demo", reg.subdomain());
            sessionId = UUID.fromString(reg.sessionId());

            // Verify ACTIVE session persisted in DB
            TunnelSessionEntity activeSession = sessionRepository.findById(sessionId).orElseThrow();
            assertEquals(TunnelSessionEntity.STATUS_ACTIVE, activeSession.getStatus());
            assertEquals(keyAId, activeSession.getApiKeyId());

            // GET with query string & response header
            HttpResponse<String> getRes = sendThroughTunnel("demo", "GET", "/hello?name=NapTunnel", null, null);
            assertEquals(200, getRes.statusCode());
            assertEquals("Hello name=NapTunnel", getRes.body());
            assertEquals("naptunnel-test", getRes.headers().firstValue("X-Local-App").orElse(""));

            // POST JSON body
            String json = "{\"event\":\"push\",\"ok\":true}";
            HttpResponse<String> postRes = sendThroughTunnel("demo", "POST", "/echo", "application/json", json);
            assertEquals(201, postRes.statusCode());
            assertEquals(json, postRes.body());

            // 200 KB binary payload across multiple 64 KB chunks
            HttpResponse<byte[]> binRes = sendBinaryThroughTunnel("demo", "/binary");
            assertEquals(200, binRes.statusCode());
            assertArrayEquals(expectedBinaryPayload, binRes.body());

            // 10 concurrent requests
            List<CompletableFuture<Void>> futures = new ArrayList<>();
            for (int i = 0; i < 10; i++) {
                final int idx = i;
                futures.add(CompletableFuture.runAsync(() -> {
                    try {
                        HttpResponse<String> r = sendThroughTunnel("demo", "GET", "/hello?id=" + idx, null, null);
                        assertEquals(200, r.statusCode());
                        assertEquals("Hello id=" + idx, r.body());
                    } catch (Exception e) {
                        throw new RuntimeException(e);
                    }
                }, workers));
            }
            CompletableFuture.allOf(futures.toArray(new CompletableFuture[0])).get(10, TimeUnit.SECONDS);

            // Unknown subdomain -> 404
            HttpResponse<String> notFound = sendThroughTunnel("nonexistent", "GET", "/hello", null, null);
            assertEquals(404, notFound.statusCode());
        } finally {
            ws.sendClose(WebSocket.NORMAL_CLOSURE, "done").join();
            workers.shutdown();
        }

        // Verify CLOSED session & async request logs persisted
        Thread.sleep(400);
        TunnelSessionEntity closedSession = sessionRepository.findById(sessionId).orElseThrow();
        assertEquals(TunnelSessionEntity.STATUS_CLOSED, closedSession.getStatus());
        assertNotNull(closedSession.getDisconnectedAt());

        List<RequestLogEntity> logs = requestLogRepository.findTop100BySessionIdOrderByCreatedAtDesc(sessionId);
        assertTrue(logs.size() >= 13, "Expected at least 13 logged requests, found " + logs.size());

        // After disconnect, "demo" returns 404
        HttpResponse<String> afterClose = sendThroughTunnel("demo", "GET", "/hello", null, null);
        assertEquals(404, afterClose.statusCode());
    }

    private JsonNode createApiKey(HttpClient client, String name, int maxTunnels) throws Exception {
        HttpResponse<String> res = client.send(
                HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + serverPort + "/_tunnel/admin/keys"))
                        .header("X-Admin-Key", ADMIN_KEY)
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(
                                "{\"name\":\"" + name + "\",\"maxTunnels\":" + maxTunnels + "}"))
                        .build(),
                HttpResponse.BodyHandlers.ofString()
        );
        assertEquals(201, res.statusCode());
        return MAPPER.readTree(res.body());
    }

    private void forwardToLocal(
            WebSocket ws,
            ReentrantLock lock,
            HttpClient httpClient,
            UUID reqId,
            HttpRequestMeta meta,
            byte[] body
    ) {
        try {
            String pathWithQuery = meta.path() + (meta.query() != null ? "?" + meta.query() : "");
            HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + localAppPort + pathWithQuery))
                    .method(meta.method(), body.length > 0
                            ? HttpRequest.BodyPublishers.ofByteArray(body)
                            : HttpRequest.BodyPublishers.noBody());
            meta.headers().forEach((k, vals) -> {
                if (!HeaderFilter.isRestrictedForJavaHttpClient(k)) {
                    vals.forEach(v -> b.header(k, v));
                }
            });

            HttpResponse<InputStream> res = httpClient.send(b.build(), HttpResponse.BodyHandlers.ofInputStream());
            HttpResponseMeta resMeta = new HttpResponseMeta(res.statusCode(), HeaderFilter.filterHopByHop(res.headers().map()));
            sendLocked(ws, lock, TunnelFrame.dataMeta(FrameType.HTTP_RES_START, reqId, FrameCodec.toJson(resMeta)));

            try (InputStream is = res.body()) {
                byte[] buf = new byte[ProtocolConstants.CHUNK_SIZE];
                int read;
                while ((read = is.read(buf)) != -1) {
                    sendLocked(ws, lock, TunnelFrame.dataChunk(FrameType.HTTP_RES_CHUNK, reqId, Arrays.copyOf(buf, read)));
                }
            }
            sendLocked(ws, lock, TunnelFrame.dataEnd(FrameType.HTTP_RES_END, reqId));
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private void sendLocked(WebSocket ws, ReentrantLock lock, TunnelFrame frame) {
        lock.lock();
        try {
            ws.sendBinary(ByteBuffer.wrap(FrameCodec.encode(frame)), true).join();
        } finally {
            lock.unlock();
        }
    }

    private HttpResponse<String> sendThroughTunnel(
            String subdomain, String method, String path, String contentType, String body
    ) throws Exception {
        HttpClient client = HttpClient.newHttpClient();
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("http://" + subdomain + ".lvh.me:" + serverPort + path))
                .method(method, body != null
                        ? HttpRequest.BodyPublishers.ofString(body)
                        : HttpRequest.BodyPublishers.noBody());
        if (contentType != null) {
            b.header("Content-Type", contentType);
        }
        return client.send(b.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<byte[]> sendBinaryThroughTunnel(String subdomain, String path) throws Exception {
        HttpClient client = HttpClient.newHttpClient();
        HttpRequest req = HttpRequest.newBuilder(URI.create("http://" + subdomain + ".lvh.me:" + serverPort + path))
                .GET()
                .build();
        return client.send(req, HttpResponse.BodyHandlers.ofByteArray());
    }
}
