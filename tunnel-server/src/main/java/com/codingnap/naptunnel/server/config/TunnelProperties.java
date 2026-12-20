package com.codingnap.naptunnel.server.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "naptunnel")
public record TunnelProperties(
        String baseDomain,
        String publicScheme,
        int publicPort,
        long requestTimeoutMs,
        long maxBodyBytes,
        long heartbeatIntervalMs,
        String adminKey,
        boolean authEnabled
) {
    public String formatPublicUrl(String subdomain) {
        boolean defaultPort = ("http".equalsIgnoreCase(publicScheme) && publicPort == 80)
                || ("https".equalsIgnoreCase(publicScheme) && publicPort == 443);
        if (defaultPort) {
            return publicScheme + "://" + subdomain + "." + baseDomain;
        }
        return publicScheme + "://" + subdomain + "." + baseDomain + ":" + publicPort;
    }
}
