package com.codingnap.naptunnel.common.protocol;

import java.util.UUID;

public final class ProtocolConstants {

    public static final int CHUNK_SIZE = 64 * 1024; // 64 KB
    public static final UUID CONTROL_REQUEST_ID = new UUID(0L, 0L);
    public static final String WS_CONNECT_PATH = "/_tunnel/connect";
    public static final String CLI_VERSION = "0.1.0-SNAPSHOT";

    private ProtocolConstants() {
    }
}
