package com.codingnap.naptunnel.cli.command;

import com.codingnap.naptunnel.cli.client.TunnelWebSocketClient;
import com.codingnap.naptunnel.cli.config.CliConfigStore;
import com.codingnap.naptunnel.cli.ui.ConsolePrinter;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;

import java.util.concurrent.Callable;

@Command(
        name = "http",
        mixinStandardHelpOptions = true,
        description = "Start an HTTP tunnel forwarding public traffic to a local port."
)
public class HttpCommand implements Callable<Integer> {

    private static final String DEFAULT_SERVER_URL = "ws://localhost:8080";

    @Parameters(index = "0", description = "Local port to expose (e.g. 8080).")
    private int port;

    @Option(names = {"-s", "--subdomain"}, description = "Optional custom subdomain (e.g. myapp).")
    private String subdomain;

    @Option(names = {"--host"}, defaultValue = "localhost", description = "Local target host (default: ${DEFAULT-VALUE}).")
    private String localHost;

    @Option(names = {"--server"}, description = "NapTunnel server WebSocket URL (overrides ~/.naptunnel/config.properties).")
    private String serverUrl;

    @Option(names = {"-t", "--token"}, description = "API token for authentication (overrides ~/.naptunnel/config.properties).")
    private String token;

    @Option(names = {"--no-reconnect"}, description = "Disable automatic reconnection on network drops.")
    private boolean noReconnect;

    @Override
    public Integer call() {
        if (port < 1 || port > 65535) {
            ConsolePrinter.printError("Invalid port: " + port + ". Must be between 1 and 65535.");
            return 1;
        }

        CliConfigStore configStore = new CliConfigStore();
        String resolvedToken = (token != null && !token.isBlank())
                ? token.trim()
                : configStore.getAuthToken().orElse(null);

        String resolvedServer = (serverUrl != null && !serverUrl.isBlank())
                ? serverUrl.trim()
                : configStore.getServerUrl().orElse(DEFAULT_SERVER_URL);

        try {
            TunnelWebSocketClient client = new TunnelWebSocketClient(
                    resolvedServer,
                    resolvedToken,
                    subdomain,
                    localHost,
                    port,
                    !noReconnect
            );
            client.connectAndWait();
            return 0;
        } catch (Exception e) {
            String msg = e.getMessage() != null ? e.getMessage() : e.toString();
            ConsolePrinter.printError("Failed to start tunnel: " + msg);
            return 1;
        }
    }
}
