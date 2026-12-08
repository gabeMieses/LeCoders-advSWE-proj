package com.lecoders.poll.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.lecoders.poll.Ballot;
import com.lecoders.poll.BallotRepository;
import com.lecoders.poll.Poll;
import com.lecoders.poll.PollRepository;
import com.lecoders.poll.results.CountingMethod;
import com.lecoders.poll.results.RepositoryRankedBallotStore;
import com.lecoders.poll.results.ResultsService;
import com.lecoders.poll.results.ResultsTestFixtures;
import com.lecoders.poll.support.RepositoryTest;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.web.server.ResponseStatusException;

/**
 * Results-side internal integration for Issue #48, using the real repositories and database.
 *
 * <p>AI-generated with OpenAI Codex; reviewed and tested by Haoran Guo.
 * Reuses the unit-test election oracle without test doubles.
 */
// Runs against a real (in-memory H2) database since iteration 2 persistent storage;
// converted by Claude (Anthropic), reviewed by Aliasgar Sakarwala (as8199).
// Test level: Internal integration: BallotRepository → RepositoryRankedBallotStore →
// ResultsService → CountingAlgorithms on a real database; reuses the unit tests' election oracle.
// Label AI-generated with Claude Code (Opus 5.5); reviewed and tested by Gabriel Mieses.
@RepositoryTest
@Import({PollRepository.class, BallotRepository.class})
// A fresh database for later classes (results/StorageAndAuthTest expects poll 1 to start
// empty); added when this class moved to integration/ and started running before it.
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class ResultsIntegrationTest {
    @Autowired
    private PollRepository polls;
    @Autowired
    private BallotRepository ballots;
    private ResultsService service;

    @BeforeEach
    void setUp() {
        service = new ResultsService(polls, new RepositoryRankedBallotStore(ballots));
    }

    private Poll createPoll() {
        return polls.save(new Poll(null, "Question", List.of("A", "B", "C"),
                "client", "plurality"));
    }

    private void cast(Poll poll, String voter, List<Long> ranking) {
        assertThat(ballots.saveIfFirstVote(new Ballot(null, poll.id(), voter,
                ranking.stream().map(Math::toIntExact).toList()))).isPresent();
    }

    @ParameterizedTest
    @MethodSource("com.lecoders.poll.results.ResultsTestFixtures#elections")
    void realRepositoriesMatchUnitTestElectionOracle(CountingMethod method,
            List<List<Long>> rankings, Map<Long, Long> expected) {
        Poll poll = createPoll();
        for (int index = 0; index < rankings.size(); index++) {
            cast(poll, "voter-" + index, rankings.get(index));
        }
        ResultsService.ResultResponse result = service.results(poll.id(), method.wireName());
        assertThat(result.pollId()).isEqualTo(poll.id());
        assertThat(result.countingMethod()).isEqualTo(method.wireName());
        assertThat(result.counts()).isEqualTo(expected);
        assertThat(result.winningOptionId()).isEqualTo(1L);
        assertThat(result.totalBallots()).isEqualTo(3);
        assertThat(service.results(poll.id(), method.wireName())).isEqualTo(result);
        assertThat(ballots.findByPollId(poll.id())).hasSize(3);
    }

    @Test
    void sequentialReadsTrackNewBallotsWithoutChangingEarlierResults() {
        Poll poll = createPoll();
        ResultsService.ResultResponse empty = service.results(poll.id(), "plurality");
        cast(poll, "first", List.of(1L));
        final ResultsService.ResultResponse single = service.results(poll.id(), "plurality");
        cast(poll, "second", List.of(0L, 1L));
        ResultsService.ResultResponse tied = service.results(poll.id(), "plurality");
        assertThat(empty.totalBallots()).isZero();
        assertThat(empty.winningOptionId()).isNull();
        assertThat(empty.counts()).isEqualTo(Map.of(0L, 0L, 1L, 0L, 2L, 0L));
        assertThat(single.totalBallots()).isEqualTo(1);
        assertThat(single.winningOptionId()).isEqualTo(1L);
        assertThat(single.counts()).isEqualTo(Map.of(0L, 0L, 1L, 1L, 2L, 0L));
        assertThat(tied.totalBallots()).isEqualTo(2);
        // A 1-1 tie has no winner.
        // AI-generated with Claude Code (Opus 5.5); reviewed and tested by Gabriel Mieses.
        assertThat(tied.winningOptionId()).isNull();
        assertThat(tied.tiedOptionIds()).containsExactly(0L, 1L);
        assertThat(tied.counts()).isEqualTo(Map.of(0L, 1L, 1L, 1L, 2L, 0L));
    }

    @Test
    void deletionAndPollIsolationUseRealStorage() {
        Poll removed = createPoll();
        Poll kept = createPoll();
        cast(removed, "same-voter", List.of(0L));
        cast(kept, "same-voter", List.of(1L));
        assertThat(polls.deleteById(removed.id())).isTrue();
        assertThat(ballots.deleteByPollId(removed.id())).isEqualTo(1);
        for (CountingMethod method : CountingMethod.values()) {
            assertThatThrownBy(() -> service.results(removed.id(), method.wireName()))
                    .isInstanceOfSatisfying(ResponseStatusException.class,
                            error -> assertThat(error.getStatusCode().value()).isEqualTo(404));
            ResultsService.ResultResponse result = service.results(kept.id(), method.wireName());
            assertThat(result.totalBallots()).isEqualTo(1);
            assertThat(result.winningOptionId()).isEqualTo(1L);
        }
        assertThat(ballots.findByPollId(removed.id())).isEmpty();
        assertThat(ballots.findByPollId(kept.id())).hasSize(1);
    }
}
