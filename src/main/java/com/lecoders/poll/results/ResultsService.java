package com.lecoders.poll.results;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.lecoders.poll.Poll;
import com.lecoders.poll.PollRepository;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/**
 * Loads existing poll data and counts a ballot snapshot.
 *
 * <p>AI-generated with OpenAI Codex; integration tested by Haoran (@lek1ma).
 */
@Service
public class ResultsService {
    private final PollRepository polls;
    private final RankedBallotStore ballots;
    private final Clock clock;

    /** Uses the shared poll repository and replaceable ballot read boundary. */
    public ResultsService(PollRepository polls, RankedBallotStore ballots) {
        this(polls, ballots, Clock.systemUTC());
    }

    /**
     * Also takes the clock used to report whether a poll has closed.
     *
     * <p>AI-generated with Claude Code (Opus 5.5); reviewed and tested by Gabriel Mieses.
     *
     * @param polls the shared poll repository
     * @param ballots the ballot read boundary
     * @param clock the current time
     */
    @Autowired
    public ResultsService(PollRepository polls, RankedBallotStore ballots, Clock clock) {
        this.polls = polls;
        this.ballots = ballots;
        this.clock = clock;
    }

    /** Validates the explicit method first, then returns 404 for an unknown poll. */
    public ResultResponse results(long pollId, String methodName) {
        CountingMethod method;
        try {
            method = CountingMethod.parse(methodName);
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, exception.getMessage(), exception);
        }
        Poll poll = polls.findById(pollId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown poll_id"));
        CountResult count;
        try {
            count = CountingAlgorithms.count(
                    poll.optionIds(), ballots.findRankings(pollId), method);
        } catch (IllegalArgumentException exception) {
            // Corrupt persisted data is a server problem, not an invalid GET request.
            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR, "Invalid stored ballot data", exception);
        }
        // Closing-time fields AI-generated with Claude Code (Opus 5.5); reviewed and tested by
        // Gabriel Mieses.
        return new ResultResponse(pollId, method.wireName(), count.winningOptionId(),
                count.tiedOptionIds(), count.counts(), count.totalBallots(), count.rounds(),
                poll.closingTime() == null ? null : poll.closingTime().toString(),
                poll.isClosedAt(clock.instant()));
    }

    /**
     * JSON response fields are shared across all three counting methods.
     * {@code winning_option_id} is null when there are no ballots or the top options are
     * tied, and {@code tied_option_ids} then lists the tied options (empty otherwise).
     * {@code closing_time} is null for a poll that never closes; {@code closed} tells clients
     * whether the result is final.
     */
    public record ResultResponse(
            @JsonProperty("poll_id") long pollId,
            @JsonProperty("counting_method") String countingMethod,
            @JsonProperty("winning_option_id") Long winningOptionId,
            // Tie field AI-generated with Claude Code (Opus 5.5); reviewed and tested by
            // Gabriel Mieses.
            @JsonProperty("tied_option_ids") List<Long> tiedOptionIds,
            Map<Long, Long> counts,
            @JsonProperty("total_ballots") long totalBallots,
            List<CountResult.Round> rounds,
            @JsonProperty("closing_time") String closingTime,
            boolean closed) {

        /**
         * Takes immutable copies of the counts and rounds, so neither the code that builds a
         * response nor the code that reads it can change the reported results afterwards.
         *
         * <p>Fix for SpotBugs EI_EXPOSE_REP / EI_EXPOSE_REP2. AI-generated with Claude
         * (Anthropic); reviewed by Aliasgar Sakarwala (as8199).
         */
        public ResultResponse {
            tiedOptionIds = List.copyOf(tiedOptionIds);
            counts = Map.copyOf(counts);
            rounds = List.copyOf(rounds);
        }
    }
}
