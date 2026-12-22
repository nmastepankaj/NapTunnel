package com.codingnap.naptunnel.server.ratelimit;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Rate-limits control-plane REST APIs ({@code /_tunnel/api/**} and {@code /_tunnel/admin/**}).
 * Registered as a Spring MVC {@link HandlerInterceptor} so CORS preflight ({@code OPTIONS})
 * and {@code Access-Control-Allow-Origin} headers are handled cleanly before rejection.
 */
@Component
public class ControlPlaneRateLimitInterceptor implements HandlerInterceptor {

    private static final Logger log = LoggerFactory.getLogger(ControlPlaneRateLimitInterceptor.class);

    private final RateLimitService rateLimitService;

    public ControlPlaneRateLimitInterceptor(RateLimitService rateLimitService) {
        this.rateLimitService = rateLimitService;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws IOException {
        if (HttpMethod.OPTIONS.matches(request.getMethod())) {
            return true;
        }

        String path = request.getRequestURI();
        String clientIp = ClientIpResolver.resolve(request);

        RateLimitDecision decision;
        if (path != null && path.startsWith("/_tunnel/admin")) {
            decision = rateLimitService.checkAdminApi(clientIp);
        } else {
            decision = rateLimitService.checkUserApi(clientIp);
        }

        decision.applyHeaders(response);
        if (!decision.allowed()) {
            log.warn("Rate limit exceeded on {} for clientIp={} (retryAfter={}s)",
                    path, clientIp, decision.retryAfterSeconds());
            response.setStatus(429);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            String body = "{\"error\":\"rate_limit_exceeded\","
                    + "\"message\":\"Too many requests. Please slow down.\","
                    + "\"retryAfterSeconds\":" + decision.retryAfterSeconds() + "}";
            response.getOutputStream().write(body.getBytes(StandardCharsets.UTF_8));
            return false;
        }

        return true;
    }
}
