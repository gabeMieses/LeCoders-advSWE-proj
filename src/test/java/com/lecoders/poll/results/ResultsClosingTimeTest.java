package com.lecoders.poll.results;

import static org.assertj.core.api.Assertions.assertThat;

import com.lecoders.poll.Ballot;
import com.lecoders.poll.BallotRepository;
import com.lecoders.poll.Poll;
import com.lecoders.poll.PollRepository;
import com.lecoders.poll.support.MutableClock;
import com.lecoders.poll.support.RepositoryTest;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;

/**
 * Internal integration test of {@link ResultsService} with the real {@link PollRepository},
 * {@link BallotRepository} and {@link RepositoryRankedBallotStore}, checking the
 * {@code closing_time} and {@code closed} fields of the results response as time passes.
 *
 * <p>AI-generated with Claude Code (Opus 5.5); reviewed and tested by Gabriel Mieses.
 */
// Runs against a real (in-memory H2) database since iteration 2 persistent storage;
// converted by Claude (Anthropic), reviewed by Aliasgar Sakarwala (as8199).
// Test level: Class test of ResultsService with the real repositories, for closing_time and
// closed. Label AI-generated with Claude Code (Opus 5.5); reviewed and tested by Gabriel Mieses.
@RepositoryTest
@Import({PollRepository.class, BallotRepository.class})
class ResultsClosingTimeTest {

    private static final Instant CLOSE = MutableClock.START.plusSeconds(60);

    private MutableClock clock;
    @Autowired
    private PollRepository polls;
    @Autowired
    private BallotRepository ballots;
    private ResultsService service;

    /** Builds the service from real repositories and a clock set to the shared start time. */
    @BeforeEach
    void setUp() {
        clock = new MutableClock();
        service = new ResultsService(polls, new RepositoryRankedBallotStore(ballots), clock);
    }

    private long savePoll(Instant closingTime) {
        return polls.save(new Poll(null, "Q?", List.of("A", "B"), "key", "plurality",
                closingTime)).id();
    }

    @Test
    void openPollReportsItsClosingTimeAndIsNotClosed() {
        long pollId = savePoll(CLOSE);
        clock.set(CLOSE.minusMillis(1));
        ResultsService.ResultResponse result = service.results(pollId, "plurality");
        assertThat(result.closingTime()).isEqualTo("2026-12-10T12:01:00Z");
        assertThat(result.closed()).isFalse();
    }

    @Test
    void pollIsClosedFromItsClosingTime() {
        long pollId = savePoll(CLOSE);
        clock.set(CLOSE);
        assertThat(service.results(pollId, "borda").closed()).isTrue();
        clock.set(CLOSE.plusSeconds(3600));
        assertThat(service.results(pollId, "ranked_choice").closed()).isTrue();
    }

    @Test
    void pollWithoutClosingTimeIsNeverClosed() {
        long pollId = savePoll(null);
        clock.set(Instant.parse("2099-01-01T00:00:00Z"));
        ResultsService.ResultResponse result = service.results(pollId, "plurality");
        assertThat(result.closingTime()).isNull();
        assertThat(result.closed()).isFalse();
    }

    @Test
    void closedPollStillCountsTheBallotsCastBeforeClosing() {
        long pollId = savePoll(CLOSE);
        ballots.saveIfFirstVote(new Ballot(null, pollId, "v1", List.of(1)));
        ballots.saveIfFirstVote(new Ballot(null, pollId, "v2", List.of(1, 0)));
        clock.set(CLOSE.plusSeconds(1));
        ResultsService.ResultResponse result = service.results(pollId, "plurality");
        assertThat(result.closed()).isTrue();
        assertThat(result.totalBallots()).isEqualTo(2);
        assertThat(result.winningOptionId()).isEqualTo(1L);
    }

    @Test
    void twoArgumentConstructorUsesTheSystemClock() {
        ResultsService systemClock =
                new ResultsService(polls, new RepositoryRankedBallotStore(ballots));
        long pastClose = savePoll(Instant.parse("2000-01-01T00:00:00Z"));
        long farFuture = savePoll(Instant.parse("2999-01-01T00:00:00Z"));
        assertThat(systemClock.results(pastClose, "plurality").closed()).isTrue();
        assertThat(systemClock.results(farFuture, "plurality").closed()).isFalse();
    }
}
