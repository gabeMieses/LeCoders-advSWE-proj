package com.lecoders.poll.results;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.lecoders.poll.Ballot;
import com.lecoders.poll.BallotRepository;
import com.lecoders.poll.Poll;
import com.lecoders.poll.PollRepository;
import com.lecoders.poll.support.MutableClock;
import com.lecoders.poll.support.RepositoryTest;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.web.server.ResponseStatusException;

// Test level: Class test of ResultsService with real repositories: repeated results calls while
// ballots change. Label AI-generated with Claude Code (Opus 5.5); reviewed and tested by Gabriel
// Mieses.
/**
 * Class test of {@link ResultsService} with real objects: calls {@link ResultsService#results}
 * repeatedly while ballots are added and removed, and checks each answer against the stored
 * data at that moment. Built by hand around the real {@link PollRepository},
 * {@link BallotRepository} and {@link RepositoryRankedBallotStore} on an in-memory database
 * and a {@link MutableClock}. {@code ResultsServiceTest} covers the same class with mocked
 * storage, for the error paths that real storage cannot produce.
 *
 * <p>Test level: class test.
 *
 * <p>AI-generated with Claude Code (Opus 5.5); reviewed and tested by Gabriel Mieses.
 */
@RepositoryTest
@Import({PollRepository.class, BallotRepository.class})
// A fresh database for the next test class, which may expect poll 1 to have no ballots.
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class ResultsServiceClassTest {

    @Autowired
    private PollRepository polls;

    @Autowired
    private BallotRepository ballots;

    private MutableClock clock;
    private ResultsService service;

    @BeforeEach
    void buildService() {
        clock = new MutableClock();
        service = new ResultsService(polls, new RepositoryRankedBallotStore(ballots), clock);
    }

    private long poll() {
        return polls.save(new Poll(null, "Lunch?", List.of("Tacos", "Pizza", "Sushi"), "key",
                "plurality", MutableClock.START.plusSeconds(60))).id();
    }

    private void vote(long pollId, String voter, Integer... ranking) {
        ballots.saveIfFirstVote(new Ballot(null, pollId, voter, List.of(ranking)));
    }

    @Test
    void resultsFollowEachNewBallotAndEarlierAnswersStayUnchanged() {
        long pollId = poll();
        final ResultsService.ResultResponse empty = service.results(pollId, "plurality");

        vote(pollId, "ana", 0);
        final ResultsService.ResultResponse one = service.results(pollId, "plurality");

        vote(pollId, "bo", 1);
        final ResultsService.ResultResponse tied = service.results(pollId, "plurality");

        vote(pollId, "cy", 1, 0);
        ResultsService.ResultResponse decided = service.results(pollId, "plurality");

        assertThat(empty.totalBallots()).isZero();
        assertThat(empty.winningOptionId()).isNull();
        assertThat(one.winningOptionId()).isZero();
        assertThat(tied.winningOptionId()).isNull();
        assertThat(tied.tiedOptionIds()).containsExactly(0L, 1L);
        assertThat(decided.winningOptionId()).isEqualTo(1L);
        assertThat(decided.tiedOptionIds()).isEmpty();
        // Earlier answers are snapshots: later ballots did not change them.
        assertThat(one.totalBallots()).isEqualTo(1);
        assertThat(tied.counts()).containsEntry(0L, 1L).containsEntry(1L, 1L);
    }

    @Test
    void countingOneWayDoesNotChangeTheBallotsAnotherCountSees() {
        long pollId = poll();
        vote(pollId, "v1", 0, 1);
        vote(pollId, "v2", 0, 1);
        vote(pollId, "v3", 1, 0);
        vote(pollId, "v4", 1, 2);
        vote(pollId, "v5", 2, 1);

        ResultsService.ResultResponse plurality = service.results(pollId, "plurality");
        ResultsService.ResultResponse ranked = service.results(pollId, "ranked_choice");
        ResultsService.ResultResponse borda = service.results(pollId, "borda");

        // Plurality: 0 and 1 tie on 2 first choices. Ranked choice: 2 goes, its ballot moves
        // to 1, which wins 3 of 5. Borda: 0 = 5, 1 = 7, 2 = 3.
        assertThat(plurality.tiedOptionIds()).containsExactly(0L, 1L);
        assertThat(ranked.winningOptionId()).isEqualTo(1L);
        assertThat(ranked.rounds()).hasSize(2);
        assertThat(borda.counts()).containsEntry(0L, 5L).containsEntry(1L, 7L)
                .containsEntry(2L, 3L);
        assertThat(service.results(pollId, "plurality")).isEqualTo(plurality);
        assertThat(ballots.findByPollId(pollId)).hasSize(5);
    }

    @Test
    void closedFlagFollowsTheClockBetweenCalls() {
        long pollId = poll();
        assertThat(service.results(pollId, "borda").closed()).isFalse();
        clock.advance(Duration.ofSeconds(59));
        assertThat(service.results(pollId, "borda").closed()).isFalse();
        clock.advance(Duration.ofSeconds(1));
        assertThat(service.results(pollId, "borda").closed()).isTrue();
        assertThat(service.results(pollId, "borda").closingTime())
                .isEqualTo("2026-12-10T12:01:00Z");
    }

    @Test
    void removingBallotsThenThePollIsSeenByTheNextCall() {
        long pollId = poll();
        long other = poll();
        vote(pollId, "ana", 2);
        vote(other, "ana", 0);

        ballots.deleteByPollId(pollId);
        assertThat(service.results(pollId, "plurality").totalBallots()).isZero();

        polls.deleteById(pollId);
        assertThatThrownBy(() -> service.results(pollId, "plurality"))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode().value()).isEqualTo(404));
        assertThat(service.results(other, "plurality").winningOptionId()).isZero();
    }
}
