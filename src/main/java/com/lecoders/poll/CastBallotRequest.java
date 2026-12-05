package com.lecoders.poll;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * A validated cast-ballot request body.
 *
 * <p>The body is read as raw JSON and checked field by field, instead of being bound by
 * Jackson, so that wrongly named fields (for example {@code voterId}), wrong types (a number
 * where a string is expected, a string or a fraction where an option id is expected) and
 * out-of-range numbers are all rejected with a clear 400 rather than silently coerced.
 *
 * <p>AI-generated with Claude Code (Opus 5.5); reviewed and tested by JB Diei.
 *
 * @param voterId the voter id with leading and trailing whitespace removed
 * @param rankedOptionIds option ids ordered from most to least preferred
 */
public record CastBallotRequest(String voterId, List<Integer> rankedOptionIds) {

    /** JSON field holding the voter id. */
    public static final String VOTER_ID = "voter_id";

    /** JSON field holding the ranked option ids. */
    public static final String RANKED_OPTION_IDS = "ranked_option_ids";

    /** Longest voter id accepted, counted after trimming. */
    public static final int MAX_VOTER_ID_LENGTH = 100;

    private static final Set<String> FIELDS = Set.of(VOTER_ID, RANKED_OPTION_IDS);

    /**
     * Stores an unmodifiable copy of the ranking, so neither the caller's list nor the one
     * returned by {@link #rankedOptionIds()} can change this request (SpotBugs
     * EI_EXPOSE_REP and EI_EXPOSE_REP2).
     *
     * <p>AI-generated with Claude Code (Opus 5.5); reviewed and tested by JB Diei.
     */
    public CastBallotRequest {
        rankedOptionIds = List.copyOf(rankedOptionIds);
    }

    /**
     * Validates a cast-ballot body against a poll with the given number of options.
     *
     * @param body the parsed request body; may be null or any JSON value
     * @param optionCount number of options on the poll being voted on
     * @return the validated request
     * @throws ResponseStatusException with status 400 if the body is invalid
     */
    public static CastBallotRequest parse(JsonNode body, int optionCount) {
        if (body == null || !body.isObject()) {
            throw badRequest("request body must be a JSON object with " + VOTER_ID
                    + " and " + RANKED_OPTION_IDS);
        }
        Iterator<String> names = body.fieldNames();
        while (names.hasNext()) {
            String name = names.next();
            if (!FIELDS.contains(name)) {
                throw badRequest("unknown field '" + name + "'; expected only " + VOTER_ID
                        + " and " + RANKED_OPTION_IDS);
            }
        }
        return new CastBallotRequest(parseVoterId(body.get(VOTER_ID)),
                parseRanking(body.get(RANKED_OPTION_IDS), optionCount));
    }

    private static String parseVoterId(JsonNode node) {
        if (node == null || node.isNull()) {
            throw badRequest(VOTER_ID + " is required");
        }
        if (!node.isTextual()) {
            throw badRequest(VOTER_ID + " must be a string");
        }
        String voterId = node.asText().strip();
        if (voterId.isEmpty()) {
            throw badRequest(VOTER_ID + " is required");
        }
        if (voterId.length() > MAX_VOTER_ID_LENGTH) {
            throw badRequest(VOTER_ID + " must be at most " + MAX_VOTER_ID_LENGTH
                    + " characters");
        }
        return voterId;
    }

    private static List<Integer> parseRanking(JsonNode node, int optionCount) {
        if (node == null || node.isNull()) {
            throw badRequest(RANKED_OPTION_IDS + " must contain at least one option");
        }
        if (!node.isArray()) {
            throw badRequest(RANKED_OPTION_IDS + " must be an array of option ids");
        }
        if (node.isEmpty()) {
            throw badRequest(RANKED_OPTION_IDS + " must contain at least one option");
        }
        List<Integer> ranking = new ArrayList<>();
        Set<Integer> seen = new HashSet<>();
        for (JsonNode entry : node) {
            int optionId = parseOptionId(entry, optionCount);
            if (!seen.add(optionId)) {
                throw badRequest("option id " + optionId + " is ranked more than once");
            }
            ranking.add(optionId);
        }
        return ranking;
    }

    private static int parseOptionId(JsonNode entry, int optionCount) {
        if (entry.isIntegralNumber()) {
            // Whole numbers too large for an int cannot name an option either.
            if (!entry.canConvertToInt() || entry.intValue() < 0
                    || entry.intValue() >= optionCount) {
                throw badRequest("unknown option id " + entry);
            }
            return entry.intValue();
        }
        if (entry.isNull()) {
            throw badRequest("unknown option id null");
        }
        throw badRequest("option id " + entry + " must be a whole number");
    }

    private static ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
