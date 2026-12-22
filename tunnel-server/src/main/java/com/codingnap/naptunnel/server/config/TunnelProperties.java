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
        String corsAllowedOrigins,
        Integer defaultMaxSubdomains,
        Integer logRetentionDays,
        RateLimit rateLimit
) {
    public record RateLimit(
            boolean enabled,
            String store,
            boolean failOpen,
            int proxyIpRpm,
            int proxyIpBurst,
            int proxyKeyRpm,
            int proxyKeyBurst,
            int wsHandshakeRpm,
            int wsHandshakeBurst,
            int userApiRpm,
            int userApiBurst,
            int adminApiRpm,
            int adminApiBurst
    ) {
        public static RateLimit defaults() {
            return new RateLimit(
                    true, "redis", true,
                    5000, 500,
                    5000, 500,
                    20, 10,
                    60, 20,
                    30, 10
            );
        }
    }

    public int effectiveDefaultMaxSubdomains() {
        return (defaultMaxSubdomains != null && defaultMaxSubdomains > 0) ? defaultMaxSubdomains : 10;
    }

    public int effectiveLogRetentionDays() {
        return (logRetentionDays != null && logRetentionDays > 0) ? logRetentionDays : 7;
    }

    public RateLimit effectiveRateLimit() {
        return rateLimit != null ? rateLimit : RateLimit.defaults();
    }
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
