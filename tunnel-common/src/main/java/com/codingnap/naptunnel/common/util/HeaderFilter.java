package com.codingnap.naptunnel.common.util;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Filters RFC 7230 hop-by-hop headers and Java HttpClient restricted headers.
 */
public final class HeaderFilter {

    private static final Set<String> HOP_BY_HOP_HEADERS = Set.of(
            "connection",
            "keep-alive",
            "proxy-authenticate",
            "proxy-authorization",
            "te",
            "trailers",
            "transfer-encoding",
            "upgrade"
    );

    /**
     * Headers that java.net.http.HttpRequest.Builder forbids setting explicitly.
     */
    private static final Set<String> JAVA_CLIENT_RESTRICTED_HEADERS = Set.of(
            "connection",
            "content-length",
            "expect",
            "host",
            "upgrade"
    );

    private HeaderFilter() {
    }

    public static Map<String, List<String>> filterHopByHop(Map<String, List<String>> headers) {
        if (headers == null || headers.isEmpty()) {
            return Map.of();
        }
        Set<String> extraDrop = extractConnectionHeaderNames(headers);
        Map<String, List<String>> filtered = new LinkedHashMap<>();
        for (Map.Entry<String, List<String>> entry : headers.entrySet()) {
            String key = entry.getKey();
            if (key == null || key.startsWith(":")) {
                continue; // skip HTTP/2 pseudo-headers like :status
            }
            String lower = key.toLowerCase(Locale.ROOT);
            if (HOP_BY_HOP_HEADERS.contains(lower) || extraDrop.contains(lower)) {
                continue;
            }
            filtered.put(key, new ArrayList<>(entry.getValue()));
        }
        return filtered;
    }

    public static boolean isRestrictedForJavaHttpClient(String headerName) {
        if (headerName == null || headerName.isBlank() || headerName.startsWith(":")) {
            return true;
        }
        String lower = headerName.toLowerCase(Locale.ROOT);
        return HOP_BY_HOP_HEADERS.contains(lower) || JAVA_CLIENT_RESTRICTED_HEADERS.contains(lower);
    }

    private static Set<String> extractConnectionHeaderNames(Map<String, List<String>> headers) {
        Set<String> extra = new HashSet<>();
        for (Map.Entry<String, List<String>> entry : headers.entrySet()) {
            if ("connection".equalsIgnoreCase(entry.getKey()) && entry.getValue() != null) {
                for (String value : entry.getValue()) {
                    for (String token : value.split(",")) {
                        String trimmed = token.trim().toLowerCase(Locale.ROOT);
                        if (!trimmed.isEmpty()) {
                            extra.add(trimmed);
                        }
                    }
                }
            }
        }
        return extra;
    }
}
