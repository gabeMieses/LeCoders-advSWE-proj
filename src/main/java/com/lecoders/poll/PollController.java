package com.lecoders.poll;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * REST endpoints for creating polls, casting ballots and deleting polls, using shared key
 * validation and returning zero-based option IDs.
 *
 * <p>Shared API-key wiring, option-ID response adaptation and validation integration
 * changes AI-generated with OpenAI Codex; integration tested by Haoran (@lek1ma).
 * Original create, cast and delete implementations remain team contributions.
 */
@RestController
public class PollController {

    record CreatePollRequest(
            String question,
            List<String> options,
            @JsonProperty("counting_method") String countingMethod,
            // AI-generated with Claude Code (Opus 5.5); reviewed and tested by Gabriel Mieses.
            @JsonProperty("closing_time") String closingTime) {
    }

    private static final Set<String> COUNTING_METHODS =
            Set.of("plurality", "ranked_choice", "borda");

    private final PollRepository polls;
    private final BallotRepository ballots;
    private final ApiKeyValidator apiKeys;
    private final Clock clock;

    /**
     * Creates the controller.
     *
     * <p>Clock parameter AI-generated with Claude Code (Opus 5.5); reviewed and tested by
     * Gabriel Mieses.
     *
     * @param polls repository used to store and look up polls
     * @param ballots repository used to store ballots
     * @param apiKeys validator for the configured client API keys
     * @param clock the current time, used to check and enforce closing times
     */
    public PollController(PollRepository polls, BallotRepository ballots,
            ApiKeyValidator apiKeys, Clock clock) {
        this.polls = polls;
        this.ballots = ballots;
        this.apiKeys = apiKeys;
        this.clock = clock;
    }

    /**
     * Creates a new poll owned by the calling client program.
     *
     * <p>AI-generated with Claude Code (Opus 5.5); reviewed and tested by Gabriel Mieses.
     *
     * <p>Optional {@code closing_time} AI-generated with Claude Code (Opus 5.5); reviewed and
     * tested by Gabriel Mieses.
     *
     * @param apiKey API key of the client program
     * @param request the poll's question, options, counting method and optional closing time
     * @return the new poll's id, zero-based option ids and closing time (null if none)
     */
    @PostMapping("/polls")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> createPoll(
            @RequestHeader(value = "X-API-Key", required = false) String apiKey,
            @RequestBody CreatePollRequest request) {
        apiKeys.requireValid(apiKey);
        if (isBlank(request.question())
                || request.options() == null || request.options().size() < 2
                || isBlank(request.countingMethod())
                || !COUNTING_METHODS.contains(request.countingMethod())
                || new HashSet<>(request.options()).size() != request.options().size()
                || request.options().stream().anyMatch(PollController::isBlank)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "question, at least 2 distinct non-blank options, and a counting_method of "
                            + COUNTING_METHODS + " are required");
        }
        Instant closingTime = parseClosingTime(request.closingTime());
        Poll poll = polls.save(new Poll(null, request.question(), request.options(), apiKey,
                request.countingMethod(), closingTime));
        // A LinkedHashMap, because Map.of cannot hold the null closing_time of an open poll.
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("poll_id", poll.id());
        response.put("option_ids", poll.optionIds());
        response.put("closing_time", closingTime == null ? null : closingTime.toString());
        return response;
    }

    /**
     * Returns a poll's question, labelled options and status, so a client instance that only
     * knows the poll id (for example one that joined a poll another instance created) can show
     * voters what they are voting on. Any valid API key may read any poll; reading changes
     * nothing.
     *
     * <p>AI-generated with Claude (Anthropic); reviewed by Aliasgar Sakarwala (as8199).
     *
     * @param apiKey API key of the client program
     * @param pollId id of the poll to read
     * @return the poll's id, question, options, counting method, closing time, whether it has
     *     closed, and whether the caller created it
     */
    @GetMapping("/polls/{pollId}")
    public PollView readPoll(
            @RequestHeader(value = "X-API-Key", required = false) String apiKey,
            @PathVariable long pollId) {
        apiKeys.requireValid(apiKey);
        Poll poll = polls.findById(pollId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "unknown poll_id " + pollId));
        return PollView.of(poll, apiKey, clock.instant());
    }

    /**
     * Casts a ranked ballot on a poll. Option ids are the zero-based positions of the
     * options in the list the poll was created with.
     *
     * <p>AI-generated with Claude Code (Opus 5.5); reviewed and tested by JB Diei.
     *
     * <p>Strict body validation via {@link CastBallotRequest#parse} AI-generated with Claude
     * Code (Opus 5.5); reviewed and tested by JB Diei.
     *
     * <p>Closed-poll check AI-generated with Claude Code (Opus 5.5); reviewed and tested by
     * Gabriel Mieses.
     *
     * @param apiKey API key of the client program
     * @param pollId id of the poll being voted on
     * @param body raw JSON body with the voter's id and ranked list of option ids
     * @return the new ballot's id
     */
    @PostMapping("/polls/{pollId}/ballots")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> castBallot(
            @RequestHeader(value = "X-API-Key", required = false) String apiKey,
            @PathVariable long pollId,
            @RequestBody JsonNode body) {
        apiKeys.requireValid(apiKey);
        Poll poll = polls.findById(pollId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "unknown poll_id " + pollId));
        // Checked before the body, since a closed poll accepts no ballot at all.
        if (poll.isClosedAt(clock.instant())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "poll " + pollId
                    + " closed at " + poll.closingTime() + "; ballots are no longer accepted");
        }
        CastBallotRequest request = CastBallotRequest.parse(body, poll.options().size());
        Ballot ballot = ballots.saveIfFirstVote(
                        new Ballot(null, pollId, request.voterId(), request.rankedOptionIds(),
                                apiKey))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "voter " + request.voterId() + " has already voted on this poll"));
        return Map.of("ballot_id", ballot.id());
    }

    /**
     * Deletes a poll and every ballot cast on it. Only the client program that created the
     * poll may delete it. After deletion, casting a ballot on or deleting the same poll
     * returns 404.
     *
     * <p>AI-generated with Claude Code (Opus 5.5); reviewed and tested by Jason Dixon.
     *
     * @param apiKey API key of the client program; must match the poll's creator
     * @param pollId id of the poll to delete
     * @return the deleted poll's id and how many ballots were removed with it
     */
    @DeleteMapping("/polls/{pollId}")
    public Map<String, Object> deletePoll(
            @RequestHeader(value = "X-API-Key", required = false) String apiKey,
            @PathVariable long pollId) {
        apiKeys.requireValid(apiKey);
        Poll poll = polls.findById(pollId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "unknown poll_id " + pollId));
        if (!poll.apiKey().equals(apiKey)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                    "only the client program that created the poll may delete it");
        }
        // Remove the poll first so new ballots are rejected with 404 while its ballots
        // are being cleared.
        polls.deleteById(pollId);
        int ballotsDeleted = ballots.deleteByPollId(pollId);
        return Map.of("poll_id", pollId, "ballots_deleted", ballotsDeleted);
    }

    /**
     * Turns a missing, empty or unparseable request body into a 400 whose message does not
     * expose Jackson or Java class names. The error body keeps the usual Spring format.
     *
     * <p>AI-generated with Claude Code (Opus 5.5); reviewed and tested by JB Diei.
     *
     * @param response the response to send the error on
     * @throws IOException if the error cannot be written
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public void handleUnreadableBody(HttpServletResponse response) throws IOException {
        response.sendError(HttpStatus.BAD_REQUEST.value(),
                "request body is missing or is not valid JSON");
    }

    /**
     * Reads an optional closing time. It must be an ISO-8601 timestamp with a time zone or
     * offset, and strictly in the future.
     *
     * <p>AI-generated with Claude Code (Opus 5.5); reviewed and tested by Gabriel Mieses.
     *
     * @param value the {@code closing_time} field, or null when it was not sent
     * @return the closing time, or null for a poll that never closes
     */
    private Instant parseClosingTime(String value) {
        if (value == null) {
            return null;
        }
        Instant closingTime;
        try {
            closingTime = OffsetDateTime.parse(value).toInstant();
        } catch (DateTimeParseException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "closing_time must be an "
                    + "ISO-8601 timestamp with a time zone, such as 2026-12-10T18:00:00Z", e);
        }
        if (!closingTime.isAfter(clock.instant())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "closing_time must be in the future");
        }
        return closingTime;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
