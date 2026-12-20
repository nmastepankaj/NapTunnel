package com.codingnap.naptunnel.server.proxy;

import com.codingnap.naptunnel.server.config.TunnelProperties;
import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.Optional;

/**
 * Extracts the tunnel subdomain from an HTTP Host header.
 * Example: "abc123.lvh.me:8080" with baseDomain "lvh.me" -> Optional.of("abc123").
 */
@Component
public class SubdomainExtractor {

    private final String baseDomainSuffix;

    public SubdomainExtractor(TunnelProperties properties) {
        this.baseDomainSuffix = "." + properties.baseDomain().toLowerCase(Locale.ROOT);
    }

    public Optional<String> extract(String hostHeader) {
        if (hostHeader == null || hostHeader.isBlank()) {
            return Optional.empty();
        }
        String host = hostHeader.trim().toLowerCase(Locale.ROOT);
        int colonIdx = host.indexOf(':');
        if (colonIdx > 0) {
            host = host.substring(0, colonIdx);
        }
        if (!host.endsWith(baseDomainSuffix)) {
            return Optional.empty();
        }
        String prefix = host.substring(0, host.length() - baseDomainSuffix.length());
        if (prefix.isEmpty() || prefix.contains(".")) {
            return Optional.empty();
        }
        return Optional.of(prefix);
    }
}
