package com.codingnap.naptunnel.server.control;

import com.codingnap.naptunnel.server.config.TunnelProperties;
import com.codingnap.naptunnel.server.persistence.entity.ApiKeyEntity;
import com.codingnap.naptunnel.server.persistence.service.ApiKeyService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

import java.util.Map;
import java.util.Optional;

@Component
public class TunnelHandshakeInterceptor implements HandshakeInterceptor {

    public static final String ATTR_API_KEY_ID = "naptunnel.apiKeyId";
    public static final String ATTR_MAX_TUNNELS = "naptunnel.maxTunnels";
    public static final String ATTR_CLIENT_IP = "naptunnel.clientIp";

    private static final Logger log = LoggerFactory.getLogger(TunnelHandshakeInterceptor.class);

    private final ApiKeyService apiKeyService;
    private final TunnelProperties properties;

    public TunnelHandshakeInterceptor(ApiKeyService apiKeyService, TunnelProperties properties) {
        this.apiKeyService = apiKeyService;
        this.properties = properties;
    }

    @Override
    public boolean beforeHandshake(
            ServerHttpRequest request,
            ServerHttpResponse response,
            WebSocketHandler wsHandler,
            Map<String, Object> attributes
    ) {
        String clientIp = extractClientIp(request);
        attributes.put(ATTR_CLIENT_IP, clientIp);

        if (!properties.authEnabled()) {
            return true;
        }

        String authHeader = request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            log.warn("Rejected unauthenticated WebSocket handshake from {}", clientIp);
            response.setStatusCode(HttpStatus.UNAUTHORIZED);
            return false;
        }

        String token = authHeader.substring("Bearer ".length()).trim();
        Optional<ApiKeyEntity> apiKeyOpt = apiKeyService.authenticate(token);
        if (apiKeyOpt.isEmpty()) {
            log.warn("Rejected invalid/inactive API key during WebSocket handshake from {}", clientIp);
            response.setStatusCode(HttpStatus.UNAUTHORIZED);
            return false;
        }

        ApiKeyEntity apiKey = apiKeyOpt.get();
        attributes.put(ATTR_API_KEY_ID, apiKey.getId());
        attributes.put(ATTR_MAX_TUNNELS, apiKey.getMaxTunnels());
        return true;
    }

    @Override
    public void afterHandshake(
            ServerHttpRequest request,
            ServerHttpResponse response,
            WebSocketHandler wsHandler,
            Exception exception
    ) {
    }

    private String extractClientIp(ServerHttpRequest request) {
        String realIp = request.getHeaders().getFirst("X-Real-IP");
        if (realIp != null && !realIp.isBlank()) {
            return realIp.trim();
        }
        String forwarded = request.getHeaders().getFirst("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddress() != null
                ? request.getRemoteAddress().getAddress().getHostAddress()
                : "unknown";
    }
}
