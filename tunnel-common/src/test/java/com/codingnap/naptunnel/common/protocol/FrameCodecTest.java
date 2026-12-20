package com.codingnap.naptunnel.common.protocol;

import com.codingnap.naptunnel.common.dto.HttpRequestMeta;
import com.codingnap.naptunnel.common.util.HeaderFilter;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FrameCodecTest {

    @Test
    void roundTripControlFrame() {
        String json = "{\"subdomain\":\"abc123\"}";
        TunnelFrame original = TunnelFrame.control(FrameType.TUNNEL_REGISTERED, json);

        byte[] encoded = FrameCodec.encode(original);
        TunnelFrame decoded = FrameCodec.decode(encoded);

        assertEquals(original, decoded);
        assertEquals(ProtocolConstants.CONTROL_REQUEST_ID, decoded.requestId());
        assertEquals(0, decoded.payload().length);
    }

    @Test
    void roundTripBinaryChunkPreservesAllByteValues() {
        UUID reqId = UUID.randomUUID();
        byte[] binary = new byte[256];
        for (int i = 0; i < 256; i++) {
            binary[i] = (byte) i;
        }
        TunnelFrame original = TunnelFrame.dataChunk(FrameType.HTTP_RES_CHUNK, reqId, binary);

        byte[] encoded = FrameCodec.encode(original);
        TunnelFrame decoded = FrameCodec.decode(encoded);

        assertEquals(FrameType.HTTP_RES_CHUNK, decoded.type());
        assertEquals(reqId, decoded.requestId());
        assertEquals("", decoded.metadataJson());
        assertArrayEquals(binary, decoded.payload());
    }

    @Test
    void roundTripHttpRequestMetaJson() {
        HttpRequestMeta meta = new HttpRequestMeta(
                "POST",
                "/api/v1/webhook",
                "foo=bar&baz=1",
                Map.of("Content-Type", List.of("application/json"))
        );
        String json = FrameCodec.toJson(meta);
        HttpRequestMeta parsed = FrameCodec.fromJson(json, HttpRequestMeta.class);
        assertEquals(meta, parsed);
    }

    @Test
    void rejectsTruncatedFrame() {
        assertThrows(IllegalArgumentException.class, () -> FrameCodec.decode(new byte[10]));
    }

    @Test
    void filtersHopByHopAndConnectionListedHeaders() {
        Map<String, List<String>> input = Map.of(
                "Content-Type", List.of("application/json"),
                "Connection", List.of("keep-alive, X-Custom-Hop"),
                "X-Custom-Hop", List.of("drop-me"),
                "Transfer-Encoding", List.of("chunked"),
                "X-Keep-Me", List.of("yes")
        );

        Map<String, List<String>> filtered = HeaderFilter.filterHopByHop(input);

        assertTrue(filtered.containsKey("Content-Type"));
        assertTrue(filtered.containsKey("X-Keep-Me"));
        assertFalse(filtered.containsKey("Connection"));
        assertFalse(filtered.containsKey("X-Custom-Hop"));
        assertFalse(filtered.containsKey("Transfer-Encoding"));
    }
}
