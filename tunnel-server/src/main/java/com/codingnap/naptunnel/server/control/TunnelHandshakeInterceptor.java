package com.codingnap.naptunnel.server.control;

import com.codingnap.naptunnel.server.config.TunnelProperties;
import com.codingnap.naptunnel.server.persistence.entity.ApiKeyEntity;
import com.codingnap.naptunnel.server.persistence.service.ApiKeyService;
import com.codingnap.naptunnel.server.ratelimit.ClientIpResolver;
import com.codingnap.naptunnel.server.ratelimit.RateLimitDecision;
import com.codingnap.naptunnel.server.ratelimit.RateLimitService;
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
    public static final String ATTR_RATE_LIMIT_RPM = "naptunnel.rateLimitRpm";
    public static final String ATTR_CLIENT_IP = "naptunnel.clientIp";

    private static final Logger log = LoggerFactory.getLogger(TunnelHandshakeInterceptor.class);

    private final ApiKeyService apiKeyService;
    private final TunnelProperties properties;
    private final RateLimitService rateLimitService;

    public TunnelHandshakeInterceptor(
            ApiKeyService apiKeyService,
            TunnelProperties properties,
            RateLimitService rateLimitService
    ) {
        this.apiKeyService = apiKeyService;
        this.properties = properties;
        this.rateLimitService = rateLimitService;
    }

    @Override
    public boolean beforeHandshake(
            ServerHttpRequest request,
            ServerHttpResponse response,
            WebSocketHandler wsHandler,
            Map<String, Object> attributes
    ) {
        String clientIp = ClientIpResolver.resolve(request);
        attributes.put(ATTR_CLIENT_IP, clientIp);

        RateLimitDecision decision = rateLimitService.checkWebSocketHandshake(clientIp);
        decision.applyHeaders(response.getHeaders());
        if (!decision.allowed()) {
            log.warn("Rate-limited WebSocket handshake from {} (retryAfter={}s)",
                    clientIp, decision.retryAfterSeconds());
            response.setStatusCode(HttpStatus.TOO_MANY_REQUESTS);
            return false;
        }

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
        if (apiKey.getRateLimitRpm() != null) {
            attributes.put(ATTR_RATE_LIMIT_RPM, apiKey.getRateLimitRpm());
        }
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
}
