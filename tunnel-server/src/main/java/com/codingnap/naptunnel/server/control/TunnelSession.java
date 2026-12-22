package com.codingnap.naptunnel.server.control;

import com.codingnap.naptunnel.common.protocol.FrameCodec;
import com.codingnap.naptunnel.common.protocol.TunnelFrame;
import org.springframework.web.socket.BinaryMessage;
import org.springframework.web.socket.PingMessage;
import org.springframework.web.socket.WebSocketSession;

import java.io.IOException;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Thread-safe wrapper around an active CLI WebSocket connection.
 */
public final class TunnelSession {

    private final UUID sessionId;
    private final UUID apiKeyId;
    private final Integer rateLimitRpm;
    private final String subdomain;
    private final int localPort;
    private final WebSocketSession wsSession;
    private final Instant connectedAt;
    private final ReentrantLock sendLock = new ReentrantLock();
    private final ConcurrentHashMap<UUID, PendingResponse> pendingRequests = new ConcurrentHashMap<>();

    public TunnelSession(
            UUID sessionId,
            UUID apiKeyId,
            Integer rateLimitRpm,
            String subdomain,
            int localPort,
            WebSocketSession wsSession
    ) {
        this.sessionId = sessionId;
        this.apiKeyId = apiKeyId;
        this.rateLimitRpm = rateLimitRpm;
        this.subdomain = subdomain;
        this.localPort = localPort;
        this.wsSession = wsSession;
        this.connectedAt = Instant.now();
    }

    public UUID sessionId() {
        return sessionId;
    }

    public UUID apiKeyId() {
        return apiKeyId;
    }

    public Integer rateLimitRpm() {
        return rateLimitRpm;
    }

    public String subdomain() {
        return subdomain;
    }

    public int localPort() {
        return localPort;
    }

    public WebSocketSession wsSession() {
        return wsSession;
    }

    public Instant connectedAt() {
        return connectedAt;
    }

    public boolean isOpen() {
        return wsSession.isOpen();
    }

    public void sendFrame(TunnelFrame frame) throws IOException {
        byte[] encoded = FrameCodec.encode(frame);
        sendLock.lock();
        try {
            if (!wsSession.isOpen()) {
                throw new IOException("Tunnel WebSocket session is closed for subdomain " + subdomain);
            }
            wsSession.sendMessage(new BinaryMessage(encoded));
        } finally {
            sendLock.unlock();
        }
    }

    public void sendPing() throws IOException {
        sendLock.lock();
        try {
            if (wsSession.isOpen()) {
                wsSession.sendMessage(new PingMessage());
            }
        } finally {
            sendLock.unlock();
        }
    }

    public PendingResponse registerPending(UUID requestId) {
        PendingResponse pending = new PendingResponse();
        pendingRequests.put(requestId, pending);
        return pending;
    }

    public PendingResponse getPending(UUID requestId) {
        return pendingRequests.get(requestId);
    }

    public void removePending(UUID requestId) {
        pendingRequests.remove(requestId);
    }

    public void failAllPending(int statusCode, String reason) {
        pendingRequests.forEach((id, pending) -> pending.fail(statusCode, reason));
        pendingRequests.clear();
    }
}
