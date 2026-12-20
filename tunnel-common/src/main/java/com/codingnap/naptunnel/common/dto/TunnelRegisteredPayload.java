package com.codingnap.naptunnel.common.dto;

public record TunnelRegisteredPayload(
        String subdomain,
        String publicUrl,
        String sessionId
) {
}
