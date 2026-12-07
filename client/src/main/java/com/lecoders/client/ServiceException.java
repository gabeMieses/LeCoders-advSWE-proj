package com.lecoders.client;

/**
 * A call to the poll service that did not succeed: either the service answered with an error
 * status, or it could not be reached at all.
 *
 * <p>AI-generated with Claude Code (Opus 5.5); reviewed and tested by Jason Dixon.
 */
public class ServiceException extends Exception {

    /** Status used when no HTTP response was received (connection refused, timeout). */
    public static final int NO_RESPONSE = -1;

    private static final long serialVersionUID = 1L;

    private final int status;

    /**
     * Creates the exception.
     *
     * @param status the HTTP status the service returned, or {@link #NO_RESPONSE}
     * @param message the service's {@code message} field, or a description of the failure
     */
    public ServiceException(int status, String message) {
        super(message);
        this.status = status;
    }

    /**
     * Creates the exception for a failure that has an underlying cause.
     *
     * @param status the HTTP status the service returned, or {@link #NO_RESPONSE}
     * @param message a description of the failure
     * @param cause the exception that caused it
     */
    public ServiceException(int status, String message, Throwable cause) {
        super(message, cause);
        this.status = status;
    }

    /**
     * Returns the HTTP status of the failed call.
     *
     * @return the status code, or {@link #NO_RESPONSE} if the service was not reached
     */
    public int status() {
        return status;
    }

    /**
     * Describes the failure for a person reading the terminal, for example
     * {@code "401: only the client program that created the poll may delete it"}.
     *
     * @return the status and message on one line
     */
    public String describe() {
        return status == NO_RESPONSE ? getMessage() : status + ": " + getMessage();
    }
}
