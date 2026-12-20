package com.codingnap.naptunnel.cli.client;

import com.codingnap.naptunnel.cli.ui.ConsolePrinter;
import com.codingnap.naptunnel.common.dto.HttpRequestMeta;
import com.codingnap.naptunnel.common.dto.TunnelErrorPayload;
import com.codingnap.naptunnel.common.dto.TunnelInitPayload;
import com.codingnap.naptunnel.common.dto.TunnelRegisteredPayload;
import com.codingnap.naptunnel.common.protocol.FrameCodec;
import com.codingnap.naptunnel.common.protocol.FrameType;
import com.codingnap.naptunnel.common.protocol.ProtocolConstants;
import com.codingnap.naptunnel.common.protocol.TunnelFrame;

import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.nio.ByteBuffer;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Manages the persistent binary WebSocket connection to naptunnel-server with automatic reconnect.
 */
public final class TunnelWebSocketClient {

    private static final long INITIAL_BACKOFF_MS = 1_000L;
    private static final long MAX_BACKOFF_MS = 30_000L;

    private final URI serverWsUri;
    private final String authToken;
    private final String localHost;
    private final int localPort;
    private final boolean autoReconnect;

    private final LocalHttpForwarder forwarder;
    private final ExecutorService workerPool = Executors.newVirtualThreadPerTaskExecutor();
    private final ConcurrentHashMap<UUID, IncomingRequestBuffer> incomingRequests = new ConcurrentHashMap<>();
    private final ReentrantLock sendLock = new ReentrantLock();
    private final AtomicBoolean shutdownRequested = new AtomicBoolean(false);
    private final AtomicBoolean fatalError = new AtomicBoolean(false);

    private volatile String activeSubdomain;
    private volatile WebSocket webSocket;
    private volatile CountDownLatch currentClosedLatch;

    public TunnelWebSocketClient(
            String serverBaseUrl,
            String authToken,
            String requestedSubdomain,
            String localHost,
            int localPort,
            boolean autoReconnect
    ) {
        String normalized = serverBaseUrl.endsWith("/")
                ? serverBaseUrl.substring(0, serverBaseUrl.length() - 1)
                : serverBaseUrl;
        this.serverWsUri = URI.create(normalized + ProtocolConstants.WS_CONNECT_PATH);
        this.authToken = authToken;
        this.activeSubdomain = requestedSubdomain;
        this.localHost = localHost;
        this.localPort = localPort;
        this.autoReconnect = autoReconnect;
        this.forwarder = new LocalHttpForwarder(localHost, localPort);
    }

    public void connectAndWait() throws Exception {
        Runtime.getRuntime().addShutdownHook(new Thread(this::closeGracefully, "naptunnel-shutdown"));

        long backoffMs = INITIAL_BACKOFF_MS;
        while (!shutdownRequested.get() && !fatalError.get()) {
            boolean connectedOnce = false;
            try {
                connectedOnce = runSingleSession();
            } catch (Exception e) {
                String msg = e.getMessage() != null ? e.getMessage() : e.toString();
                if (msg.contains("401")) {
                    ConsolePrinter.printError(
                            "Authentication failed (401 Unauthorized). Run 'naptunnel auth <your-token>' first.");
                    fatalError.set(true);
                    break;
                }
                ConsolePrinter.printError("Connection failed: " + msg);
            }

            if (shutdownRequested.get() || fatalError.get() || !autoReconnect) {
                break;
            }

            if (connectedOnce) {
                backoffMs = INITIAL_BACKOFF_MS;
            }
            ConsolePrinter.printInfo("Reconnecting in " + (backoffMs / 1000.0) + "s...");
            try {
                Thread.sleep(backoffMs);
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
                break;
            }
            backoffMs = Math.min(MAX_BACKOFF_MS, backoffMs * 2);
        }

        workerPool.shutdown();
    }

    private boolean runSingleSession() throws Exception {
        ConsolePrinter.printInfo("Connecting to " + serverWsUri + " ...");
        CountDownLatch closedLatch = new CountDownLatch(1);
        this.currentClosedLatch = closedLatch;
        AtomicBoolean registered = new AtomicBoolean(false);
        incomingRequests.clear();

        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();

        WebSocket.Builder wsBuilder = client.newWebSocketBuilder()
                .connectTimeout(Duration.ofSeconds(10));
        if (authToken != null && !authToken.isBlank()) {
            wsBuilder.header("Authorization", "Bearer " + authToken.trim());
        }

        this.webSocket = wsBuilder.buildAsync(serverWsUri, new Listener(closedLatch, registered)).join();

        TunnelInitPayload init = new TunnelInitPayload(activeSubdomain, localPort, ProtocolConstants.CLI_VERSION);
        sendFrame(TunnelFrame.control(FrameType.TUNNEL_INIT, FrameCodec.toJson(init)));

        closedLatch.await();
        return registered.get();
    }

    public void closeGracefully() {
        shutdownRequested.set(true);
        WebSocket ws = this.webSocket;
        if (ws != null && !ws.isOutputClosed()) {
            try {
                ws.sendClose(WebSocket.NORMAL_CLOSURE, "CLI shutdown").join();
            } catch (Exception ignored) {
            }
        }
        CountDownLatch latch = this.currentClosedLatch;
        if (latch != null) {
            latch.countDown();
        }
    }

    private void sendFrame(TunnelFrame frame) {
        byte[] encoded = FrameCodec.encode(frame);
        sendLock.lock();
        try {
            WebSocket ws = this.webSocket;
            if (ws != null && !ws.isOutputClosed()) {
                ws.sendBinary(ByteBuffer.wrap(encoded), true).join();
            }
        } catch (Exception e) {
            ConsolePrinter.printError("Failed to send frame " + frame.type() + ": " + e.getMessage());
        } finally {
            sendLock.unlock();
        }
    }

    private void handleFrame(TunnelFrame frame, AtomicBoolean registeredFlag) {
        switch (frame.type()) {
            case TUNNEL_REGISTERED -> {
                TunnelRegisteredPayload reg = FrameCodec.fromJson(frame.metadataJson(), TunnelRegisteredPayload.class);
                this.activeSubdomain = reg.subdomain();
                registeredFlag.set(true);
                ConsolePrinter.printBanner(reg.publicUrl(), "http://" + localHost + ":" + localPort, reg.sessionId());
            }
            case TUNNEL_ERROR -> {
                TunnelErrorPayload err = FrameCodec.fromJson(frame.metadataJson(), TunnelErrorPayload.class);
                ConsolePrinter.printError("Server rejected tunnel [" + err.code() + "]: " + err.message());
                fatalError.set(true);
                closeGracefully();
            }
            case HEARTBEAT_PING -> sendFrame(TunnelFrame.control(FrameType.HEARTBEAT_PONG, ""));
            case HEARTBEAT_PONG -> {
                // liveness confirmed
            }
            case HTTP_REQ_START -> {
                HttpRequestMeta meta = FrameCodec.fromJson(frame.metadataJson(), HttpRequestMeta.class);
                incomingRequests.put(frame.requestId(), new IncomingRequestBuffer(meta));
            }
            case HTTP_REQ_CHUNK -> {
                IncomingRequestBuffer reqBuf = incomingRequests.get(frame.requestId());
                if (reqBuf != null) {
                    reqBuf.append(frame.payload());
                }
            }
            case HTTP_REQ_END -> {
                IncomingRequestBuffer reqBuf = incomingRequests.remove(frame.requestId());
                if (reqBuf != null) {
                    UUID reqId = frame.requestId();
                    HttpRequestMeta meta = reqBuf.meta();
                    byte[] body = reqBuf.toByteArray();
                    workerPool.submit(() -> forwarder.forward(reqId, meta, body, this::sendFrame));
                }
            }
            default -> ConsolePrinter.printError("Unexpected frame type from server: " + frame.type());
        }
    }

    private final class Listener implements WebSocket.Listener {

        private final ByteArrayOutputStream fragmentBuffer = new ByteArrayOutputStream();
        private final CountDownLatch closedLatch;
        private final AtomicBoolean registeredFlag;

        Listener(CountDownLatch closedLatch, AtomicBoolean registeredFlag) {
            this.closedLatch = closedLatch;
            this.registeredFlag = registeredFlag;
        }

        @Override
        public void onOpen(WebSocket webSocket) {
            webSocket.request(1);
        }

        @Override
        public CompletionStage<?> onBinary(WebSocket webSocket, ByteBuffer data, boolean last) {
            byte[] bytes = new byte[data.remaining()];
            data.get(bytes);
            fragmentBuffer.writeBytes(bytes);

            if (last) {
                byte[] fullMessage = fragmentBuffer.toByteArray();
                fragmentBuffer.reset();
                try {
                    TunnelFrame frame = FrameCodec.decode(fullMessage);
                    handleFrame(frame, registeredFlag);
                } catch (Exception e) {
                    ConsolePrinter.printError("Failed to decode frame: " + e.getMessage());
                }
            }
            webSocket.request(1);
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public CompletionStage<?> onPing(WebSocket webSocket, ByteBuffer message) {
            sendLock.lock();
            try {
                webSocket.sendPong(message).join();
            } finally {
                sendLock.unlock();
            }
            webSocket.request(1);
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public CompletionStage<?> onClose(WebSocket webSocket, int statusCode, String reason) {
            ConsolePrinter.printInfo("Tunnel closed (" + statusCode + (reason != null && !reason.isEmpty() ? ": " + reason : "") + ")");
            closedLatch.countDown();
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public void onError(WebSocket webSocket, Throwable error) {
            ConsolePrinter.printError("WebSocket error: " + error.getMessage());
            closedLatch.countDown();
        }
    }

    private static final class IncomingRequestBuffer {
        private final HttpRequestMeta meta;
        private final ByteArrayOutputStream body = new ByteArrayOutputStream();

        IncomingRequestBuffer(HttpRequestMeta meta) {
            this.meta = meta;
        }

        HttpRequestMeta meta() {
            return meta;
        }

        void append(byte[] chunk) {
            if (chunk != null && chunk.length > 0) {
                body.writeBytes(chunk);
            }
        }

        byte[] toByteArray() {
            return body.toByteArray();
        }
    }
}
