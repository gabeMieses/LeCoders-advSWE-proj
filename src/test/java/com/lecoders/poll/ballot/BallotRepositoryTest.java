package com.lecoders.poll.ballot;

import static org.assertj.core.api.Assertions.assertThat;

import com.lecoders.poll.Ballot;
import com.lecoders.poll.BallotRepository;
import com.lecoders.poll.support.RepositoryTest;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.test.annotation.DirtiesContext;

// AI-generated with Claude Code (Opus 5.5); reviewed and tested by JB Diei.
// Runs against a real (in-memory H2) database since iteration 2 persistent storage;
// converted by Claude (Anthropic), reviewed by Aliasgar Sakarwala (as8199).
// Test level: Class test of BallotRepository on an in-memory database: sequences of
// saveIfFirstVote, findByPollId and deleteByPollId on shared stored ballots. Label AI-generated
// with Claude Code (Opus 5.5); reviewed and tested by Gabriel Mieses.
@RepositoryTest
@Import(BallotRepository.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class BallotRepositoryTest {

    @Autowired
    private BallotRepository ballots;

    @Test
    void saveIfFirstVote_firstVote_assignsIdAndKeepsFields() {
        Optional<Ballot> saved = ballots.saveIfFirstVote(new Ballot(null, 1, "v1", List.of(2, 0)));

        assertThat(saved).isPresent();
        assertThat(saved.get().id()).isEqualTo(1L);
        assertThat(saved.get().pollId()).isEqualTo(1L);
        assertThat(saved.get().voterId()).isEqualTo("v1");
        assertThat(saved.get().rankedOptionIds()).containsExactly(2, 0);
    }

    @Test
    void saveIfFirstVote_assignsIncreasingIds() {
        Ballot first = ballots.saveIfFirstVote(new Ballot(null, 1, "v1", List.of(0)))
                .orElseThrow();
        Ballot second = ballots.saveIfFirstVote(new Ballot(null, 1, "v2", List.of(1)))
                .orElseThrow();

        assertThat(second.id()).isGreaterThan(first.id());
    }

    @Test
    void saveIfFirstVote_sameVoterSamePoll_returnsEmpty() {
        ballots.saveIfFirstVote(new Ballot(null, 1, "v1", List.of(0)));

        assertThat(ballots.saveIfFirstVote(new Ballot(null, 1, "v1", List.of(1)))).isEmpty();
    }

    @Test
    void saveIfFirstVote_sameVoterDifferentPoll_isSaved() {
        ballots.saveIfFirstVote(new Ballot(null, 1, "v1", List.of(0)));

        assertThat(ballots.saveIfFirstVote(new Ballot(null, 2, "v1", List.of(0)))).isPresent();
    }

    @Test
    void saveIfFirstVote_ignoresIdOnInput() {
        Ballot saved = ballots.saveIfFirstVote(new Ballot(42L, 1, "v1", List.of(0))).orElseThrow();

        assertThat(saved.id()).isEqualTo(1L);
    }

    // AI-generated with Claude Code (Opus 5.5); reviewed and tested by Jason Dixon.
    @Test
    void deleteByPollId_removesOnlyThatPollsBallots() {
        ballots.saveIfFirstVote(new Ballot(null, 1, "v1", List.of(0)));
        ballots.saveIfFirstVote(new Ballot(null, 1, "v2", List.of(1)));
        ballots.saveIfFirstVote(new Ballot(null, 2, "v1", List.of(0)));

        assertThat(ballots.deleteByPollId(1)).isEqualTo(2);
        // Poll 2's ballot is still recorded, so v1 still cannot vote on it again.
        assertThat(ballots.saveIfFirstVote(new Ballot(null, 2, "v1", List.of(1)))).isEmpty();
    }

    @Test
    void deleteByPollId_forgetsVotersOfThatPoll() {
        ballots.saveIfFirstVote(new Ballot(null, 1, "v1", List.of(0)));

        ballots.deleteByPollId(1);

        assertThat(ballots.saveIfFirstVote(new Ballot(null, 1, "v1", List.of(0)))).isPresent();
    }

    @Test
    void deleteByPollId_pollWithNoBallots_returnsZero() {
        assertThat(ballots.deleteByPollId(7)).isZero();
    }

    // AI-generated with Claude (Anthropic); reviewed by Aliasgar Sakarwala (as8199).
    @Test
    void saveIfFirstVote_sameVoterConcurrently_onlyOneIsSaved() {
        List<Optional<Ballot>> results = IntStream.range(0, 20).parallel()
                .mapToObj(i -> ballots.saveIfFirstVote(new Ballot(null, 1, "racer", List.of(0))))
                .toList();

        assertThat(results).filteredOn(Optional::isPresent).hasSize(1);
        assertThat(ballots.findByPollId(1)).hasSize(1);
    }

    // AI-generated with Claude (Anthropic); reviewed by Aliasgar Sakarwala (as8199).
    @Test
    void savedBallot_keepsRankingOrderAndSubmittingKey() {
        ballots.saveIfFirstVote(new Ballot(null, 3, "v1", List.of(4, 0, 2, 1, 3), "client-key"));

        Ballot stored = ballots.findByPollId(3).get(0);
        assertThat(stored.rankedOptionIds()).containsExactly(4, 0, 2, 1, 3);
        assertThat(stored.apiKey()).isEqualTo("client-key");
    }
}
