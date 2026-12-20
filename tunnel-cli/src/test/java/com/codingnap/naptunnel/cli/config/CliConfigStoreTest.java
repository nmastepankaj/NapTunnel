package com.codingnap.naptunnel.cli.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CliConfigStoreTest {

    @Test
    void savesAndLoadsAuthTokenAndServerUrl(@TempDir Path tempDir) throws Exception {
        Path cfg = tempDir.resolve(".naptunnel").resolve("config.properties");
        CliConfigStore store = new CliConfigStore(cfg);

        assertTrue(store.getAuthToken().isEmpty());
        assertTrue(store.getServerUrl().isEmpty());

        store.saveAuth("nt_live_abc123", "wss://tunnel.codingnap.com");

        assertEquals(Optional.of("nt_live_abc123"), store.getAuthToken());
        assertEquals(Optional.of("wss://tunnel.codingnap.com"), store.getServerUrl());
    }
}
