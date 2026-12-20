package com.codingnap.naptunnel.common.dto;

public record TunnelInitPayload(
        String requestedSubdomain,
        int localPort,
        String cliVersion
) {
}
