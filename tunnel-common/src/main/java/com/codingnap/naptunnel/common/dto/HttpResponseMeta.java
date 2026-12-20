package com.codingnap.naptunnel.common.dto;

import java.util.List;
import java.util.Map;

public record HttpResponseMeta(
        int statusCode,
        Map<String, List<String>> headers
) {
}
