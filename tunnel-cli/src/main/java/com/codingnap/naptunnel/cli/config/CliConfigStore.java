package com.codingnap.naptunnel.cli.config;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.Properties;

/**
 * Persists NapTunnel CLI settings (API token & default server URL) in ~/.naptunnel/config.properties.
 */
public final class CliConfigStore {

    private static final String KEY_AUTH_TOKEN = "auth.token";
    private static final String KEY_SERVER_URL = "server.url";

    private final Path configFile;

    public CliConfigStore() {
        this(Path.of(System.getProperty("user.home"), ".naptunnel", "config.properties"));
    }

    public CliConfigStore(Path configFile) {
        this.configFile = configFile;
    }

    public Path configFile() {
        return configFile;
    }

    public void saveAuth(String token, String serverUrl) throws IOException {
        Properties props = loadProperties();
        if (token != null && !token.isBlank()) {
            props.setProperty(KEY_AUTH_TOKEN, token.trim());
        }
        if (serverUrl != null && !serverUrl.isBlank()) {
            props.setProperty(KEY_SERVER_URL, serverUrl.trim());
        }

        Path parent = configFile.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        try (OutputStream out = Files.newOutputStream(configFile)) {
            props.store(out, "NapTunnel CLI configuration");
        }
    }

    public Optional<String> getAuthToken() {
        String val = loadProperties().getProperty(KEY_AUTH_TOKEN);
        return (val != null && !val.isBlank()) ? Optional.of(val.trim()) : Optional.empty();
    }

    public Optional<String> getServerUrl() {
        String val = loadProperties().getProperty(KEY_SERVER_URL);
        return (val != null && !val.isBlank()) ? Optional.of(val.trim()) : Optional.empty();
    }

    private Properties loadProperties() {
        Properties props = new Properties();
        if (Files.exists(configFile)) {
            try (InputStream in = Files.newInputStream(configFile)) {
                props.load(in);
            } catch (IOException ignored) {
            }
        }
        return props;
    }
}
