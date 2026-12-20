package com.codingnap.naptunnel.common.protocol;

import java.util.Arrays;
import java.util.Objects;
import java.util.UUID;

public record TunnelFrame(
        FrameType type,
        UUID requestId,
        String metadataJson,
        byte[] payload
) {
    public static final byte[] EMPTY_BYTES = new byte[0];

    public TunnelFrame {
        Objects.requireNonNull(type, "type must not be null");
        requestId = requestId != null ? requestId : ProtocolConstants.CONTROL_REQUEST_ID;
        metadataJson = metadataJson != null ? metadataJson : "";
        payload = payload != null ? payload : EMPTY_BYTES;
    }

    public static TunnelFrame control(FrameType type, String metadataJson) {
        return new TunnelFrame(type, ProtocolConstants.CONTROL_REQUEST_ID, metadataJson, EMPTY_BYTES);
    }

    public static TunnelFrame dataMeta(FrameType type, UUID requestId, String metadataJson) {
        return new TunnelFrame(type, requestId, metadataJson, EMPTY_BYTES);
    }

    public static TunnelFrame dataChunk(FrameType type, UUID requestId, byte[] chunk) {
        return new TunnelFrame(type, requestId, "", chunk);
    }

    public static TunnelFrame dataEnd(FrameType type, UUID requestId) {
        return new TunnelFrame(type, requestId, "", EMPTY_BYTES);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof TunnelFrame that)) return false;
        return type == that.type
                && Objects.equals(requestId, that.requestId)
                && Objects.equals(metadataJson, that.metadataJson)
                && Arrays.equals(payload, that.payload);
    }

    @Override
    public int hashCode() {
        int result = Objects.hash(type, requestId, metadataJson);
        result = 31 * result + Arrays.hashCode(payload);
        return result;
    }
}
