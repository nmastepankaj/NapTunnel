package com.codingnap.naptunnel.server.proxy;

import com.codingnap.naptunnel.common.dto.HttpRequestMeta;
import com.codingnap.naptunnel.common.dto.HttpResponseMeta;
import com.codingnap.naptunnel.common.protocol.FrameCodec;
import com.codingnap.naptunnel.common.protocol.FrameType;
import com.codingnap.naptunnel.common.protocol.ProtocolConstants;
import com.codingnap.naptunnel.common.protocol.TunnelFrame;
import com.codingnap.naptunnel.common.util.HeaderFilter;
import com.codingnap.naptunnel.server.config.TunnelProperties;
import com.codingnap.naptunnel.server.control.PendingResponse;
import com.codingnap.naptunnel.server.control.TunnelRegistry;
import com.codingnap.naptunnel.server.control.TunnelSession;
import com.codingnap.naptunnel.server.persistence.service.SessionAuditService;
import com.codingnap.naptunnel.server.ratelimit.ClientIpResolver;
import com.codingnap.naptunnel.server.ratelimit.RateLimitDecision;
import com.codingnap.naptunnel.server.ratelimit.RateLimitService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeoutException;

/**
 * Intercepts all HTTP traffic addressed to {@code <subdomain>.<baseDomain>} and proxies it
 * over the active WebSocket tunnel to the developer's CLI.
 * Requests to the bare control-plane domain pass through to Spring MVC & WebSocket handlers.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class TunnelProxyFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(TunnelProxyFilter.class);

    private final SubdomainExtractor subdomainExtractor;
    private final TunnelRegistry registry;
    private final TunnelProperties properties;
    private final SessionAuditService sessionAuditService;
    private final RateLimitService rateLimitService;

    public TunnelProxyFilter(
            SubdomainExtractor subdomainExtractor,
            TunnelRegistry registry,
            TunnelProperties properties,
            SessionAuditService sessionAuditService,
            RateLimitService rateLimitService
    ) {
        this.subdomainExtractor = subdomainExtractor;
        this.registry = registry;
        this.properties = properties;
        this.sessionAuditService = sessionAuditService;
        this.rateLimitService = rateLimitService;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        Optional<String> subdomainOpt = subdomainExtractor.extract(request.getHeader("Host"));
        if (subdomainOpt.isEmpty()) {
            filterChain.doFilter(request, response);
            return;
        }

        String subdomain = subdomainOpt.get();
        Optional<TunnelSession> tunnelOpt = registry.findBySubdomain(subdomain);
        if (tunnelOpt.isEmpty() || !tunnelOpt.get().isOpen()) {
            writePlainError(response, HttpServletResponse.SC_NOT_FOUND,
                    "NapTunnel: Tunnel '" + subdomain + "' not found or offline.\n");
            return;
        }

        TunnelSession tunnel = tunnelOpt.get();
        String clientIp = ClientIpResolver.resolve(request);

        RateLimitDecision visitorDecision = rateLimitService.checkProxyVisitor(subdomain, clientIp);
        if (!visitorDecision.allowed()) {
            visitorDecision.applyHeaders(response);
            log.warn("Proxy visitor rate limit exceeded for subdomain='{}' ip={} (retryAfter={}s)",
                    subdomain, clientIp, visitorDecision.retryAfterSeconds());
            sessionAuditService.logRequestAsync(
                    tunnel.sessionId(), UUID.randomUUID(), request.getMethod(), request.getRequestURI(),
                    429, 0L, 0L, 0, clientIp);
            writePlainError(response, 429,
                    "NapTunnel: Too many requests from your IP. Retry after "
                            + visitorDecision.retryAfterSeconds() + "s.\n");
            return;
        }

        RateLimitDecision tunnelDecision = rateLimitService.checkProxyTunnel(
                tunnel.apiKeyId(), subdomain, tunnel.rateLimitRpm());
        if (!tunnelDecision.allowed()) {
            tunnelDecision.applyHeaders(response);
            log.warn("Proxy tunnel rate limit exceeded for subdomain='{}' apiKeyId={} (retryAfter={}s)",
                    subdomain, tunnel.apiKeyId(), tunnelDecision.retryAfterSeconds());
            sessionAuditService.logRequestAsync(
                    tunnel.sessionId(), UUID.randomUUID(), request.getMethod(), request.getRequestURI(),
                    429, 0L, 0L, 0, clientIp);
            writePlainError(response, 429,
                    "NapTunnel: Tunnel rate limit exceeded. Retry after "
                            + tunnelDecision.retryAfterSeconds() + "s.\n");
            return;
        }

        // Expose the tighter remaining quota headers on successful pass-through
        RateLimitDecision headerDecision = visitorDecision.remaining() <= tunnelDecision.remaining()
                ? visitorDecision
                : tunnelDecision;
        headerDecision.applyHeaders(response);

        proxyRequest(tunnel, request, response, clientIp);
    }

    private void proxyRequest(TunnelSession tunnel, HttpServletRequest request, HttpServletResponse response, String clientIp)
            throws IOException {
        UUID requestId = UUID.randomUUID();
        PendingResponse pending = tunnel.registerPending(requestId);
        long startNanos = System.nanoTime();
        long totalReqBytes = 0;
        long totalResBytes = 0;
        int finalStatus = HttpServletResponse.SC_INTERNAL_SERVER_ERROR;

        try {
            // 1. Send HTTP_REQ_START
            Map<String, List<String>> headers = extractHeaders(request);
            headers.put("X-Forwarded-Host", List.of(request.getHeader("Host")));
            headers.put("X-Forwarded-Proto", List.of(
                    request.getHeader("X-Forwarded-Proto") != null
                            ? request.getHeader("X-Forwarded-Proto")
                            : request.getScheme()
            ));

            HttpRequestMeta reqMeta = new HttpRequestMeta(
                    request.getMethod(),
                    request.getRequestURI(),
                    request.getQueryString(),
                    HeaderFilter.filterHopByHop(headers)
            );
            tunnel.sendFrame(TunnelFrame.dataMeta(FrameType.HTTP_REQ_START, requestId, FrameCodec.toJson(reqMeta)));

            // 2. Stream request body in 64 KB chunks
            byte[] buffer = new byte[ProtocolConstants.CHUNK_SIZE];
            InputStream reqBody = request.getInputStream();
            int read;
            while ((read = reqBody.read(buffer)) != -1) {
                totalReqBytes += read;
                if (totalReqBytes > properties.maxBodyBytes()) {
                    finalStatus = 413;
                    writePlainError(response, finalStatus, "NapTunnel: Request payload exceeds limit.\n");
                    return;
                }
                byte[] chunk = Arrays.copyOf(buffer, read);
                tunnel.sendFrame(TunnelFrame.dataChunk(FrameType.HTTP_REQ_CHUNK, requestId, chunk));
            }

            // 3. Send HTTP_REQ_END
            tunnel.sendFrame(TunnelFrame.dataEnd(FrameType.HTTP_REQ_END, requestId));

            // 4. Wait for HTTP_RES_START
            HttpResponseMeta resMeta = pending.awaitHeaders(properties.requestTimeoutMs());
            finalStatus = resMeta.statusCode();
            response.setStatus(finalStatus);

            Map<String, List<String>> safeResHeaders = HeaderFilter.filterHopByHop(resMeta.headers());
            for (Map.Entry<String, List<String>> entry : safeResHeaders.entrySet()) {
                for (String val : entry.getValue()) {
                    response.addHeader(entry.getKey(), val);
                }
            }

            // 5. Stream response body chunks back to public caller
            OutputStream out = response.getOutputStream();
            long deadline = System.currentTimeMillis() + properties.requestTimeoutMs();
            while (true) {
                long remaining = deadline - System.currentTimeMillis();
                if (remaining <= 0) {
                    log.warn("Response body stream timed out for subdomain='{}' requestId={}",
                            tunnel.subdomain(), requestId);
                    break;
                }
                PendingResponse.StreamItem item = pending.pollChunk(remaining);
                if (item == null) {
                    log.warn("Response body chunk timed out for subdomain='{}' requestId={}",
                            tunnel.subdomain(), requestId);
                    break;
                }
                if (item.isEof()) {
                    break;
                }
                if (item.isError()) {
                    log.warn("Tunnel stream error for subdomain='{}' requestId={}: {}",
                            tunnel.subdomain(), requestId, item.errorMessage());
                    break;
                }
                out.write(item.chunk());
                out.flush();
                totalResBytes += item.chunk().length;
            }

            long durationMs = (System.nanoTime() - startNanos) / 1_000_000L;
            log.info("[{}] {} {} -> {} ({}ms)",
                    tunnel.subdomain(), request.getMethod(), request.getRequestURI(), finalStatus, durationMs);

        } catch (TimeoutException e) {
            finalStatus = HttpServletResponse.SC_GATEWAY_TIMEOUT;
            writePlainError(response, finalStatus, "NapTunnel: Timed out waiting for local service.\n");
        } catch (ExecutionException e) {
            Throwable cause = e.getCause();
            if (cause instanceof PendingResponse.TunnelProxyException proxyEx) {
                finalStatus = proxyEx.statusCode();
                writePlainError(response, finalStatus, "NapTunnel: " + proxyEx.getMessage() + "\n");
            } else {
                finalStatus = HttpServletResponse.SC_BAD_GATEWAY;
                writePlainError(response, finalStatus, "NapTunnel: Upstream tunnel error.\n");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            finalStatus = HttpServletResponse.SC_SERVICE_UNAVAILABLE;
            writePlainError(response, finalStatus, "NapTunnel: Request interrupted.\n");
        } catch (IOException e) {
            log.warn("IO error proxying request for subdomain='{}': {}", tunnel.subdomain(), e.getMessage());
            finalStatus = HttpServletResponse.SC_BAD_GATEWAY;
            if (!response.isCommitted()) {
                writePlainError(response, finalStatus, "NapTunnel: Failed to reach tunnel client.\n");
            }
        } finally {
            tunnel.removePending(requestId);
            int durationMs = (int) Math.min(Integer.MAX_VALUE, (System.nanoTime() - startNanos) / 1_000_000L);
            sessionAuditService.logRequestAsync(
                    tunnel.sessionId(),
                    requestId,
                    request.getMethod(),
                    request.getRequestURI(),
                    finalStatus,
                    totalReqBytes,
                    totalResBytes,
                    durationMs,
                    clientIp
            );
        }
    }

    private Map<String, List<String>> extractHeaders(HttpServletRequest request) {
        Map<String, List<String>> headers = new LinkedHashMap<>();
        Enumeration<String> names = request.getHeaderNames();
        while (names != null && names.hasMoreElements()) {
            String name = names.nextElement();
            List<String> values = new ArrayList<>();
            Enumeration<String> headerValues = request.getHeaders(name);
            while (headerValues.hasMoreElements()) {
                values.add(headerValues.nextElement());
            }
            headers.put(name, values);
        }
        return headers;
    }

    private void writePlainError(HttpServletResponse response, int status, String message) throws IOException {
        if (response.isCommitted()) {
            return;
        }
        response.setStatus(status);
        response.setContentType("text/plain; charset=utf-8");
        response.getOutputStream().write(message.getBytes(StandardCharsets.UTF_8));
    }
}
