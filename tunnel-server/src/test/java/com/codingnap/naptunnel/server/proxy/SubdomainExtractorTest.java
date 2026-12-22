package com.codingnap.naptunnel.server.proxy;

import com.codingnap.naptunnel.server.config.TunnelProperties;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SubdomainExtractorTest {

    private final SubdomainExtractor extractor = new SubdomainExtractor(
            new TunnelProperties("tunnel.codingnap.com", "https", 443, 30000, 26214400, 20000, "admin", true, "secret", "*", 10, 7, TunnelProperties.RateLimit.defaults())
    );

    @Test
    void extractsSubdomainWithAndWithoutPort() {
        assertEquals(Optional.of("abc123"), extractor.extract("abc123.tunnel.codingnap.com"));
        assertEquals(Optional.of("my-app"), extractor.extract("My-App.tunnel.codingnap.com:443"));
    }

    @Test
    void returnsEmptyForBareControlPlaneDomain() {
        assertTrue(extractor.extract("tunnel.codingnap.com").isEmpty());
        assertTrue(extractor.extract("localhost:8080").isEmpty());
        assertTrue(extractor.extract("a.b.tunnel.codingnap.com").isEmpty());
    }
}
