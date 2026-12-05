package com.lecoders.poll;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Iterator;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * A validated {@code POST /clients} request body. The body is parsed strictly, in the same
 * style as {@link CastBallotRequest}: it must be a JSON object whose only field is
 * {@code client_name}, a string of 1 to {@value #MAX_NAME_LENGTH} characters after trimming.
 *
 * <p>AI-generated with Claude (Anthropic); reviewed by Aliasgar Sakarwala (as8199).
 *
 * @param clientName the client's name, trimmed
 */
public record RegisterClientRequest(String clientName) {

    /** Name of the only field allowed in the request body. */
    public static final String CLIENT_NAME = "client_name";

    /** Longest accepted client name, counted after leading and trailing spaces are removed. */
    public static final int MAX_NAME_LENGTH = 100;

    /**
     * Validates a request body and extracts the client name.
     *
     * @param body the parsed JSON body, may be null
     * @return the validated request
     * @throws ResponseStatusException with status 400 if the body is not valid
     */
    public static RegisterClientRequest parse(JsonNode body) {
        if (body == null || !body.isObject()) {
            throw badRequest("request body must be a JSON object with " + CLIENT_NAME);
        }
        Iterator<String> names = body.fieldNames();
        while (names.hasNext()) {
            String name = names.next();
            if (!CLIENT_NAME.equals(name)) {
                throw badRequest("unknown field '" + name + "'; expected only " + CLIENT_NAME);
            }
        }
        JsonNode node = body.get(CLIENT_NAME);
        if (node == null || node.isNull()) {
            throw badRequest(CLIENT_NAME + " is required");
        }
        if (!node.isTextual()) {
            throw badRequest(CLIENT_NAME + " must be a string");
        }
        String clientName = node.asText().strip();
        if (clientName.isEmpty()) {
            throw badRequest(CLIENT_NAME + " is required");
        }
        if (clientName.length() > MAX_NAME_LENGTH) {
            throw badRequest(CLIENT_NAME + " must be at most " + MAX_NAME_LENGTH
                    + " characters");
        }
        return new RegisterClientRequest(clientName);
    }

    private static ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
