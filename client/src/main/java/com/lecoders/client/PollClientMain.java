package com.lecoders.client;

import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

/**
 * Entry point of the election simulator client: {@code java -jar poll-client.jar COMMAND ...}.
 *
 * <p>AI-generated with Claude Code (Opus 5.5); reviewed and tested by Jason Dixon.
 */
public final class PollClientMain {

    private PollClientMain() {
    }

    /**
     * Runs one command against the poll service and exits with its exit code.
     *
     * @param args the command line; run with {@code help} to list the commands
     */
    public static void main(String[] args) {
        Path home = Path.of(System.getProperty("user.home"), ".poll-client");
        int exitCode;
        try (PrintStream out = new PrintStream(System.out, true, StandardCharsets.UTF_8);
                PrintStream err = new PrintStream(System.err, true, StandardCharsets.UTF_8)) {
            exitCode = new PollClientCli(System.getenv(), home, out, err, PollServiceClient::new)
                    .run(args);
        }
        System.exit(exitCode);
    }
}
