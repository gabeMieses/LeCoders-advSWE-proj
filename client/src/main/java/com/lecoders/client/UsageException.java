package com.lecoders.client;

/**
 * The command line itself is wrong (unknown command, missing argument, a poll id that is not a
 * number), so nothing was sent to the service.
 *
 * <p>AI-generated with Claude Code (Opus 5.5); reviewed and tested by Jason Dixon.
 */
public class UsageException extends Exception {

    private static final long serialVersionUID = 1L;

    /**
     * Creates the exception.
     *
     * @param message what is wrong with the command line
     */
    public UsageException(String message) {
        super(message);
    }

    /**
     * Creates the exception for an argument that failed to parse.
     *
     * @param message what is wrong with the command line
     * @param cause the parsing error
     */
    public UsageException(String message, Throwable cause) {
        super(message, cause);
    }
}
