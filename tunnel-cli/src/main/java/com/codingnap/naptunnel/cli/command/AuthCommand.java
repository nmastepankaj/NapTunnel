package com.codingnap.naptunnel.cli.command;

import com.codingnap.naptunnel.cli.config.CliConfigStore;
import com.codingnap.naptunnel.cli.ui.ConsolePrinter;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;

import java.util.concurrent.Callable;

@Command(
        name = "auth",
        mixinStandardHelpOptions = true,
        description = "Save your NapTunnel API token (and optional default server URL) locally."
)
public class AuthCommand implements Callable<Integer> {

    @Parameters(index = "0", description = "API token issued by NapTunnel server (e.g. nt_live_...).")
    private String token;

    @Option(names = {"--server"}, description = "Optional default NapTunnel server WebSocket URL (e.g. wss://tunnel.codingnap.com).")
    private String serverUrl;

    @Override
    public Integer call() {
        if (token == null || token.isBlank()) {
            ConsolePrinter.printError("API token must not be empty.");
            return 1;
        }
        try {
            CliConfigStore store = new CliConfigStore();
            store.saveAuth(token, serverUrl);
            ConsolePrinter.printInfo("Saved NapTunnel credentials to " + store.configFile());
            if (serverUrl != null && !serverUrl.isBlank()) {
                ConsolePrinter.printInfo("Default server URL set to " + serverUrl.trim());
            }
            return 0;
        } catch (Exception e) {
            ConsolePrinter.printError("Failed to save credentials: " + e.getMessage());
            return 1;
        }
    }
}
