package com.codingnap.naptunnel.cli;

import com.codingnap.naptunnel.cli.command.AuthCommand;
import com.codingnap.naptunnel.cli.command.HttpCommand;
import com.codingnap.naptunnel.common.protocol.ProtocolConstants;
import picocli.CommandLine;
import picocli.CommandLine.Command;

@Command(
        name = "naptunnel",
        mixinStandardHelpOptions = true,
        version = "NapTunnel " + ProtocolConstants.CLI_VERSION,
        description = "Expose local HTTP services to the internet via a reverse-proxy tunnel.",
        subcommands = {
                AuthCommand.class,
                HttpCommand.class
        }
)
public class NapTunnelCli implements Runnable {

    @Override
    public void run() {
        CommandLine.usage(this, System.out);
    }

    public static void main(String[] args) {
        int exitCode = new CommandLine(new NapTunnelCli()).execute(args);
        System.exit(exitCode);
    }
}
