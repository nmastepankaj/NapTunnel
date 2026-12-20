package com.codingnap.naptunnel.common.protocol;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * Binary WebSocket frame codec:
 * [1B opcode][8B uuidMsb][8B uuidLsb][4B metaLen][metaBytes UTF-8][payloadBytes]
 */
public final class FrameCodec {

    private static final int HEADER_BYTES = 1 + 8 + 8 + 4; // 21 bytes
    private static final ObjectMapper MAPPER = new ObjectMapper()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    private FrameCodec() {
    }

    public static byte[] encode(TunnelFrame frame) {
        byte[] metaBytes = frame.metadataJson().isEmpty()
                ? TunnelFrame.EMPTY_BYTES
                : frame.metadataJson().getBytes(StandardCharsets.UTF_8);
        byte[] payload = frame.payload();

        ByteBuffer buffer = ByteBuffer.allocate(HEADER_BYTES + metaBytes.length + payload.length);
        buffer.put(frame.type().opcode());
        buffer.putLong(frame.requestId().getMostSignificantBits());
        buffer.putLong(frame.requestId().getLeastSignificantBits());
        buffer.putInt(metaBytes.length);
        if (metaBytes.length > 0) {
            buffer.put(metaBytes);
        }
        if (payload.length > 0) {
            buffer.put(payload);
        }
        return buffer.array();
    }

    public static TunnelFrame decode(byte[] data) {
        return decode(ByteBuffer.wrap(data));
    }

    public static TunnelFrame decode(ByteBuffer buffer) {
        if (buffer.remaining() < HEADER_BYTES) {
            throw new IllegalArgumentException("Frame too short: " + buffer.remaining() + " bytes");
        }
        FrameType type = FrameType.fromOpcode(buffer.get());
        long msb = buffer.getLong();
        long lsb = buffer.getLong();
        UUID requestId = new UUID(msb, lsb);

        int metaLen = buffer.getInt();
        if (metaLen < 0 || metaLen > buffer.remaining()) {
            throw new IllegalArgumentException("Invalid metadata length: " + metaLen);
        }

        String metadataJson = "";
        if (metaLen > 0) {
            byte[] metaBytes = new byte[metaLen];
            buffer.get(metaBytes);
            metadataJson = new String(metaBytes, StandardCharsets.UTF_8);
        }

        byte[] payload = TunnelFrame.EMPTY_BYTES;
        if (buffer.hasRemaining()) {
            payload = new byte[buffer.remaining()];
            buffer.get(payload);
        }

        return new TunnelFrame(type, requestId, metadataJson, payload);
    }

    public static String toJson(Object obj) {
        try {
            return MAPPER.writeValueAsString(obj);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize frame metadata", e);
        }
    }

    public static <T> T fromJson(String json, Class<T> clazz) {
        try {
            return MAPPER.readValue(json, clazz);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Failed to deserialize frame metadata into " + clazz.getSimpleName(), e);
        }
    }
}
