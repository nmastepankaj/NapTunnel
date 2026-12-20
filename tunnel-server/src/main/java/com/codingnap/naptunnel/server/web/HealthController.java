package com.codingnap.naptunnel.server.web;

import com.codingnap.naptunnel.server.control.TunnelRegistry;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
public class HealthController {

    private final TunnelRegistry registry;

    public HealthController(TunnelRegistry registry) {
        this.registry = registry;
    }

    @GetMapping("/_tunnel/health")
    public Map<String, Object> health() {
        return Map.of(
                "status", "UP",
                "service", "naptunnel-server",
                "activeTunnels", registry.activeCount()
        );
    }
}
