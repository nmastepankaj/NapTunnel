package com.codingnap.naptunnel.common.dto;

import java.util.List;
import java.util.Map;

public record HttpRequestMeta(
        String method,
        String path,
        String query,
        Map<String, List<String>> headers
) {
}
