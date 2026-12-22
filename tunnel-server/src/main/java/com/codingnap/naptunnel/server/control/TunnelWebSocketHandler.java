package com.codingnap.naptunnel.server.control;

import com.codingnap.naptunnel.common.dto.HttpErrorMeta;
import com.codingnap.naptunnel.common.dto.HttpResponseMeta;
import com.codingnap.naptunnel.common.dto.TunnelErrorPayload;
import com.codingnap.naptunnel.common.dto.TunnelInitPayload;
import com.codingnap.naptunnel.common.dto.TunnelRegisteredPayload;
import com.codingnap.naptunnel.common.protocol.FrameCodec;
import com.codingnap.naptunnel.common.protocol.FrameType;
import com.codingnap.naptunnel.common.protocol.TunnelFrame;
import com.codingnap.naptunnel.server.config.TunnelProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.BinaryMessage;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.BinaryWebSocketHandler;

import java.io.IOException;
import java.util.UUID;

@Component
public class TunnelWebSocketHandler extends BinaryWebSocketHandler {

    private static final Logger log = LoggerFactory.getLogger(TunnelWebSocketHandler.class);

    private final TunnelRegistry registry;
    private final TunnelProperties properties;

    public TunnelWebSocketHandler(TunnelRegistry registry, TunnelProperties properties) {
        this.registry = registry;
        this.properties = properties;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        log.debug("WebSocket connected: wsId={} remote={}", session.getId(), session.getRemoteAddress());
    }

    @Override
    protected void handleBinaryMessage(WebSocketSession wsSession, BinaryMessage message) throws Exception {
        TunnelFrame frame = FrameCodec.decode(message.getPayload());

        switch (frame.type()) {
            case TUNNEL_INIT -> handleTunnelInit(wsSession, frame);
            case HEARTBEAT_PING -> handleHeartbeatPing(wsSession);
            case HEARTBEAT_PONG -> log.trace("Received heartbeat pong from wsId={}", wsSession.getId());
            case HTTP_RES_START -> handleResponseStart(wsSession, frame);
            case HTTP_RES_CHUNK -> handleResponseChunk(wsSession, frame);
            case HTTP_RES_END -> handleResponseEnd(wsSession, frame);
            case HTTP_RES_ERROR -> handleResponseError(wsSession, frame);
            default -> log.warn("Unexpected frame type {} from wsId={}", frame.type(), wsSession.getId());
        }
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) {
        log.warn("WebSocket transport error wsId={}: {}", session.getId(), exception.getMessage());
        registry.unregisterByWsId(session.getId(), "Tunnel transport error");
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        registry.unregisterByWsId(session.getId(), "Tunnel disconnected (" + status + ")");
    }

    private void handleTunnelInit(WebSocketSession wsSession, TunnelFrame frame) throws IOException {
        try {
            TunnelInitPayload init = FrameCodec.fromJson(frame.metadataJson(), TunnelInitPayload.class);
            UUID apiKeyId = (UUID) wsSession.getAttributes().get(TunnelHandshakeInterceptor.ATTR_API_KEY_ID);
            Integer maxTunnels = (Integer) wsSession.getAttributes().get(TunnelHandshakeInterceptor.ATTR_MAX_TUNNELS);
            Integer rateLimitRpm = (Integer) wsSession.getAttributes().get(TunnelHandshakeInterceptor.ATTR_RATE_LIMIT_RPM);
            String clientIp = (String) wsSession.getAttributes().get(TunnelHandshakeInterceptor.ATTR_CLIENT_IP);

            TunnelSession tunnel = registry.register(
                    wsSession, apiKeyId, maxTunnels, rateLimitRpm, clientIp, init.requestedSubdomain(), init.localPort());

            String publicUrl = properties.formatPublicUrl(tunnel.subdomain());
            TunnelRegisteredPayload registered = new TunnelRegisteredPayload(
                    tunnel.subdomain(),
                    publicUrl,
                    tunnel.sessionId().toString()
            );
            tunnel.sendFrame(TunnelFrame.control(FrameType.TUNNEL_REGISTERED, FrameCodec.toJson(registered)));
        } catch (IllegalArgumentException | IllegalStateException e) {
            TunnelErrorPayload err = new TunnelErrorPayload("TUNNEL_INIT_REJECTED", e.getMessage());
            byte[] encoded = FrameCodec.encode(TunnelFrame.control(FrameType.TUNNEL_ERROR, FrameCodec.toJson(err)));
            wsSession.sendMessage(new BinaryMessage(encoded));
            wsSession.close(CloseStatus.POLICY_VIOLATION.withReason(e.getMessage()));
        }
    }

    private void handleHeartbeatPing(WebSocketSession wsSession) {
        registry.findByWsId(wsSession.getId()).ifPresent(tunnel -> {
            try {
                tunnel.sendFrame(TunnelFrame.control(FrameType.HEARTBEAT_PONG, ""));
            } catch (IOException e) {
                log.debug("Failed to send heartbeat pong: {}", e.getMessage());
            }
        });
    }

    private void handleResponseStart(WebSocketSession wsSession, TunnelFrame frame) {
        registry.findByWsId(wsSession.getId()).ifPresent(tunnel -> {
            PendingResponse pending = tunnel.getPending(frame.requestId());
            if (pending != null) {
                HttpResponseMeta meta = FrameCodec.fromJson(frame.metadataJson(), HttpResponseMeta.class);
                pending.onHeaders(meta);
            }
        });
    }

    private void handleResponseChunk(WebSocketSession wsSession, TunnelFrame frame) {
        registry.findByWsId(wsSession.getId()).ifPresent(tunnel -> {
            PendingResponse pending = tunnel.getPending(frame.requestId());
            if (pending != null) {
                pending.onChunk(frame.payload());
            }
        });
    }

    private void handleResponseEnd(WebSocketSession wsSession, TunnelFrame frame) {
        registry.findByWsId(wsSession.getId()).ifPresent(tunnel -> {
            PendingResponse pending = tunnel.getPending(frame.requestId());
            if (pending != null) {
                pending.onEnd();
            }
        });
    }

    private void handleResponseError(WebSocketSession wsSession, TunnelFrame frame) {
        registry.findByWsId(wsSession.getId()).ifPresent(tunnel -> {
            PendingResponse pending = tunnel.getPending(frame.requestId());
            if (pending != null) {
                HttpErrorMeta err = FrameCodec.fromJson(frame.metadataJson(), HttpErrorMeta.class);
                int status = err.statusCode() > 0 ? err.statusCode() : 502;
                pending.fail(status, err.message());
            }
        });
    }
}
