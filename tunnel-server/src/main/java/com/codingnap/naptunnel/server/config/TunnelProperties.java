package com.codingnap.naptunnel.server.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.Arrays;
import java.util.List;

@ConfigurationProperties(prefix = "naptunnel")
public record TunnelProperties(
        String baseDomain,
        String publicScheme,
        int publicPort,
        long requestTimeoutMs,
        long maxBodyBytes,
        long heartbeatIntervalMs,
        String adminKey,
        boolean authEnabled,
        String jwtSecret,
        String corsAllowedOrigins
) {
    public String formatPublicUrl(String subdomain) {
        boolean defaultPort = ("http".equalsIgnoreCase(publicScheme) && publicPort == 80)
                || ("https".equalsIgnoreCase(publicScheme) && publicPort == 443);
        if (defaultPort) {
            return publicScheme + "://" + subdomain + "." + baseDomain;
        }
        return publicScheme + "://" + subdomain + "." + baseDomain + ":" + publicPort;
    }

    public List<String> corsOriginPatterns() {
        if (corsAllowedOrigins == null || corsAllowedOrigins.isBlank()) {
            return List.of("http://localhost:3000", "https://naptunnel.codingnap.com");
        }
        return Arrays.stream(corsAllowedOrigins.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
    }
}
