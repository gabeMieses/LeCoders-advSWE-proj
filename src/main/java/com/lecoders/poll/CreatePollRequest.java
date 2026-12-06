package com.lecoders.poll;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * A validated create-poll request body.
 *
 * <p>The body is read as raw JSON and checked field by field, instead of being bound by
 * Jackson, so that wrongly named fields, values of the wrong type (a number where a string is
 * expected) and options that differ only by surrounding spaces or letter case are rejected
 * with a 400 that names the problem, rather than silently coerced or accepted. The same
 * approach is used by {@link CastBallotRequest} and {@link RegisterClientRequest}.
 *
 * <p>Only the shape of {@code closing_time} is checked here. Parsing it and checking that it
 * is in the future needs the service clock, so {@link PollController} does that.
 *
 * <p>AI-generated with Claude Code (Opus 5.5); reviewed and tested by JB Diei.
 *
 * @param question the question, with leading and trailing whitespace removed
 * @param options the option labels in order, each with surrounding whitespace removed
 * @param countingMethod one of {@link #COUNTING_METHODS}
 * @param closingTime the raw {@code closing_time} text, or null if the poll never closes
 */
public record CreatePollRequest(String question, List<String> options, String countingMethod,
        String closingTime) {

    /** JSON field holding the question. */
    public static final String QUESTION = "question";

    /** JSON field holding the option labels. */
    public static final String OPTIONS = "options";

    /** JSON field holding the counting method. */
    public static final String COUNTING_METHOD = "counting_method";

    /** JSON field holding the optional closing time. */
    public static final String CLOSING_TIME = "closing_time";

    /** Supported counting methods, matched exactly (lower case, no surrounding spaces). */
    public static final List<String> COUNTING_METHODS =
            List.of("plurality", "ranked_choice", "borda");

    /** Longest question accepted, counted after trimming. */
    public static final int MAX_QUESTION_LENGTH = 500;

    /** Fewest options a poll can have. */
    public static final int MIN_OPTIONS = 2;

    /** Most options a poll can have. */
    public static final int MAX_OPTIONS = 50;

    /** Longest option label accepted, counted after trimming. */
    public static final int MAX_OPTION_LENGTH = 100;

    /** Message for a closing_time of the wrong shape, shared with {@link PollController}. */
    public static final String CLOSING_TIME_FORMAT_MESSAGE = CLOSING_TIME + " must be an "
            + "ISO-8601 timestamp with a time zone, such as 2026-12-10T18:00:00Z";

    private static final Set<String> FIELDS =
            Set.of(QUESTION, OPTIONS, COUNTING_METHOD, CLOSING_TIME);

    /**
     * Stores an unmodifiable copy of the options, so neither the caller's list nor the one
     * returned by {@link #options()} can change this request.
     */
    public CreatePollRequest {
        options = List.copyOf(options);
    }

    /**
     * Validates a create-poll body.
     *
     * @param body the parsed request body; may be null or any JSON value
     * @return the validated request
     * @throws ResponseStatusException with status 400 if the body is invalid
     */
    public static CreatePollRequest parse(JsonNode body) {
        if (body == null || !body.isObject()) {
            throw badRequest("request body must be a JSON object with " + QUESTION + ", "
                    + OPTIONS + " and " + COUNTING_METHOD);
        }
        Iterator<String> names = body.fieldNames();
        while (names.hasNext()) {
            String name = names.next();
            if (!FIELDS.contains(name)) {
                throw badRequest("unknown field '" + name + "'; expected only " + QUESTION
                        + ", " + OPTIONS + ", " + COUNTING_METHOD + " and " + CLOSING_TIME);
            }
        }
        return new CreatePollRequest(parseQuestion(body.get(QUESTION)),
                parseOptions(body.get(OPTIONS)),
                parseCountingMethod(body.get(COUNTING_METHOD)),
                parseClosingTime(body.get(CLOSING_TIME)));
    }

    private static String parseQuestion(JsonNode node) {
        if (node == null || node.isNull()) {
            throw badRequest(QUESTION + " is required");
        }
        if (!node.isTextual()) {
            throw badRequest(QUESTION + " must be a string");
        }
        String question = node.asText().strip();
        if (question.isEmpty()) {
            throw badRequest(QUESTION + " is required");
        }
        if (question.length() > MAX_QUESTION_LENGTH) {
            throw badRequest(QUESTION + " must be at most " + MAX_QUESTION_LENGTH
                    + " characters");
        }
        return question;
    }

    private static List<String> parseOptions(JsonNode node) {
        if (node == null || node.isNull()) {
            throw badRequest(OPTIONS + " is required");
        }
        if (!node.isArray()) {
            throw badRequest(OPTIONS + " must be an array of strings");
        }
        if (node.size() < MIN_OPTIONS || node.size() > MAX_OPTIONS) {
            throw badRequest(OPTIONS + " must contain between " + MIN_OPTIONS + " and "
                    + MAX_OPTIONS + " entries, got " + node.size());
        }
        List<String> options = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (JsonNode entry : node) {
            String option = parseOption(entry, options.size());
            // Options are labels people read, so "Pizza" and "pizza " are the same option.
            if (!seen.add(option.toLowerCase(Locale.ROOT))) {
                throw badRequest("option '" + option + "' is listed more than once");
            }
            options.add(option);
        }
        return options;
    }

    private static String parseOption(JsonNode entry, int position) {
        if (!entry.isTextual()) {
            throw badRequest("option at position " + position + " must be a string");
        }
        String option = entry.asText().strip();
        if (option.isEmpty()) {
            throw badRequest("option at position " + position + " must not be blank");
        }
        if (option.length() > MAX_OPTION_LENGTH) {
            throw badRequest("option at position " + position + " must be at most "
                    + MAX_OPTION_LENGTH + " characters");
        }
        return option;
    }

    private static String parseCountingMethod(JsonNode node) {
        if (node == null || node.isNull()) {
            throw badRequest(COUNTING_METHOD + " is required");
        }
        if (!node.isTextual() || !COUNTING_METHODS.contains(node.asText())) {
            throw badRequest(COUNTING_METHOD + " must be one of " + COUNTING_METHODS);
        }
        return node.asText();
    }

    private static String parseClosingTime(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        if (!node.isTextual()) {
            throw badRequest(CLOSING_TIME_FORMAT_MESSAGE);
        }
        return node.asText();
    }

    private static ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
