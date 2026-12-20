package com.codingnap.naptunnel.common.protocol;

public enum FrameType {
    // Control frames
    TUNNEL_INIT((byte) 0x01),
    TUNNEL_REGISTERED((byte) 0x02),
    TUNNEL_ERROR((byte) 0x03),
    HEARTBEAT_PING((byte) 0x04),
    HEARTBEAT_PONG((byte) 0x05),

    // Data plane: server -> CLI (request)
    HTTP_REQ_START((byte) 0x10),
    HTTP_REQ_CHUNK((byte) 0x11),
    HTTP_REQ_END((byte) 0x12),

    // Data plane: CLI -> server (response)
    HTTP_RES_START((byte) 0x20),
    HTTP_RES_CHUNK((byte) 0x21),
    HTTP_RES_END((byte) 0x22),
    HTTP_RES_ERROR((byte) 0x23);

    private final byte opcode;

    FrameType(byte opcode) {
        this.opcode = opcode;
    }

    public byte opcode() {
        return opcode;
    }

    public static FrameType fromOpcode(byte opcode) {
        for (FrameType type : values()) {
            if (type.opcode == opcode) {
                return type;
            }
        }
        throw new IllegalArgumentException("Unknown frame opcode: 0x" + Integer.toHexString(opcode & 0xFF));
    }
}
