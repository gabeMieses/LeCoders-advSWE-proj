package com.lecoders.poll.results;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;

// Test level: Class test of CountingAlgorithms (pure functions, no state): every counting method
// and its validation. Label AI-generated with Claude Code (Opus 5.5); reviewed and tested by
// Gabriel Mieses.
/**
 * Hand-calculated election examples and invalid-data tests for Issue #6.
 *
 * <p>AI-generated with OpenAI Codex; integration tested by Haoran (@lek1ma).
 */
class CountingAlgorithmsTest {
    private static final List<Long> OPTIONS = List.of(1L, 2L, 3L);

    // AI-generated with OpenAI Codex; reviewed and tested by Haoran Guo.
    @ParameterizedTest
    @MethodSource("com.lecoders.poll.results.ResultsTestFixtures#elections")
    void matchesSharedElectionOracle(CountingMethod method, List<List<Long>> ballots,
            Map<Long, Long> expected) {
        CountResult result = CountingAlgorithms.count(ResultsTestFixtures.OPTIONS, ballots, method);
        assertThat(result.counts()).isEqualTo(expected);
        assertThat(result.winningOptionId()).isEqualTo(1L);
        assertThat(result.totalBallots()).isEqualTo(3);
    }

    @ParameterizedTest
    @EnumSource(CountingMethod.class)
    void oneBallotSupportsMinimumAndPartialRankingLengths(CountingMethod method) {
        for (List<Long> ranking : List.of(List.of(2L), List.of(2L, 0L), List.of(2L, 0L, 1L))) {
            CountResult result = CountingAlgorithms.count(ResultsTestFixtures.OPTIONS,
                    List.of(ranking), method);
            long firstScore = method == CountingMethod.BORDA ? 2 : 1;
            long secondScore = method == CountingMethod.BORDA && ranking.size() > 1 ? 1 : 0;
            assertThat(result.counts()).isEqualTo(Map.of(0L, secondScore, 1L, 0L, 2L, firstScore));
            assertThat(result.winningOptionId()).isEqualTo(2L);
            assertThat(result.totalBallots()).isEqualTo(1);
        }
    }

    @ParameterizedTest
    @EnumSource(CountingMethod.class)
    void acceptsExactlyTwoOptionsAndDoesNotMutateInputs(CountingMethod method) {
        List<Long> options = new ArrayList<>(List.of(10L, 2L));
        List<Long> ranking = new ArrayList<>(List.of(10L, 2L));
        List<List<Long>> ballots = new ArrayList<>(List.of(ranking));
        CountResult result = CountingAlgorithms.count(options, ballots, method);
        assertThat(result.counts()).isEqualTo(Map.of(10L, 1L, 2L, 0L));
        assertThat(result.winningOptionId()).isEqualTo(10L);
        assertThat(options).containsExactly(10L, 2L);
        assertThat(ranking).containsExactly(10L, 2L);
        assertThat(ballots).containsExactly(ranking);
        ranking.clear();
        options.clear();
        ballots.clear();
        assertThat(result.counts()).isEqualTo(Map.of(10L, 1L, 2L, 0L));
        assertThatThrownBy(() -> result.counts().put(10L, 99L))
                .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> result.rounds().add(null))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    // Winner column and the 2-2-2 row (now a three-way tie) changed for tie handling;
    // AI-generated with Claude Code (Opus 5.5); reviewed and tested by Gabriel Mieses.
    @ParameterizedTest
    @CsvSource({"2, 2, 2, 1, -1, -1", "3, 2, 1, 2, 2, 0", "4, 1, 1, 1, -1, 0"})
    void rankedChoiceChecksBelowAtAndAboveHalf(int first, int second, int third,
            int rounds, long eliminated, long winner) {
        CountResult result = CountingAlgorithms.count(ResultsTestFixtures.OPTIONS,
                ResultsTestFixtures.firstChoices(first, second, third),
                CountingMethod.RANKED_CHOICE);
        assertThat(result.winningOptionId()).isEqualTo(winner < 0 ? null : winner);
        assertThat(result.totalBallots()).isEqualTo(6);
        assertThat(result.rounds()).hasSize(rounds);
        CountResult.Round initial = result.rounds().get(0);
        assertThat(initial.counts()).isEqualTo(Map.of(0L, (long) first,
                1L, (long) second, 2L, (long) third));
        assertThat(initial.activeBallots()).isEqualTo(6);
        assertThat(initial.exhaustedBallots()).isZero();
        assertThat(initial.eliminatedOptionId()).isEqualTo(eliminated < 0 ? null : eliminated);
        for (int index = 0; index < result.rounds().size(); index++) {
            CountResult.Round round = result.rounds().get(index);
            assertThat(round.round()).isEqualTo(index + 1);
            assertThat(round.activeBallots() + round.exhaustedBallots()).isEqualTo(6);
        }
    }

    // Rewritten for tie handling: a level last place with no earlier difference still falls
    // back to the highest id.
    // AI-generated with Claude Code (Opus 5.5); reviewed and tested by Gabriel Mieses.
    @Test
    void rankedChoiceEliminatesHighestIdWhenLastPlaceWasLevelInEveryRound() {
        CountResult result = CountingAlgorithms.count(List.of(3L, 2L, 1L, 0L),
                List.of(List.of(0L), List.of(0L), List.of(1L), List.of(2L), List.of(3L)),
                CountingMethod.RANKED_CHOICE);
        assertThat(result.rounds()).extracting(CountResult.Round::eliminatedOptionId)
                .containsExactly(3L, 2L, null);
        assertThat(result.counts()).isEqualTo(Map.of(0L, 2L, 1L, 1L));
        assertThat(result.rounds().get(2).exhaustedBallots()).isEqualTo(2);
        assertThat(result.winningOptionId()).isEqualTo(0L);
        assertThat(result.tiedOptionIds()).isEmpty();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("com.lecoders.poll.results.ResultsTestFixtures#invalidBallotSets")
    void rejectsEachInvalidRankingPartition(String partition, List<List<Long>> ballots) {
        for (CountingMethod method : CountingMethod.values()) {
            assertThatIllegalArgumentException().as(partition + ": " + method).isThrownBy(() ->
                    CountingAlgorithms.count(ResultsTestFixtures.OPTIONS, ballots, method));
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("com.lecoders.poll.results.ResultsTestFixtures#invalidOptions")
    void rejectsEachInvalidOptionPartition(String partition, List<Long> options) {
        for (CountingMethod method : CountingMethod.values()) {
            assertThatIllegalArgumentException().as(partition + ": " + method).isThrownBy(() ->
                    CountingAlgorithms.count(options, List.of(), method));
        }
    }

    @ParameterizedTest
    @EnumSource(CountingMethod.class)
    void emptyPollHasNoWinner(CountingMethod method) {
        CountResult result = CountingAlgorithms.count(OPTIONS, List.of(), method);
        assertThat(result.winningOptionId()).isNull();
        assertThat(result.counts()).containsEntry(1L, 0L).containsEntry(2L, 0L)
                .containsEntry(3L, 0L);
        assertThat(result.totalBallots()).isZero();
        assertThat(result.rounds()).isEmpty();
    }

    @Test
    void pluralityIgnoresLowerRanksAndRetainsZeroVoteOptions() {
        CountResult result = CountingAlgorithms.count(OPTIONS,
                List.of(List.of(2L, 1L), List.of(2L, 3L), List.of(1L)),
                CountingMethod.PLURALITY);
        assertThat(result.winningOptionId()).isEqualTo(2L);
        assertThat(result.counts()).containsEntry(1L, 1L).containsEntry(2L, 2L)
                .containsEntry(3L, 0L);
        assertThat(result.totalBallots()).isEqualTo(3);
        assertThat(result.rounds()).isEmpty();
    }

    // Rewritten for tie handling: a tie has no winner and lists the tied ids in ascending
    // order, whatever the option order.
    // AI-generated with Claude Code (Opus 5.5); reviewed and tested by Gabriel Mieses.
    @ParameterizedTest
    @EnumSource(CountingMethod.class)
    void tieHasNoWinnerAndListsTiedIdsRegardlessOfOptionOrder(CountingMethod method) {
        CountResult result = CountingAlgorithms.count(List.of(10L, 2L),
                List.of(List.of(10L, 2L), List.of(2L, 10L)), method);
        assertThat(result.winningOptionId()).isNull();
        assertThat(result.tiedOptionIds()).containsExactly(2L, 10L);
        if (method == CountingMethod.RANKED_CHOICE) {
            assertThat(result.rounds()).hasSize(1);
            assertThat(result.rounds().get(0).eliminatedOptionId()).isNull();
        }
    }

    @Test
    void bordaUsesPollOptionCountAndZeroForUnrankedOptions() {
        CountResult result = CountingAlgorithms.count(OPTIONS,
                List.of(List.of(1L, 2L, 3L), List.of(2L, 3L, 1L), List.of(3L)),
                CountingMethod.BORDA);
        assertThat(result.counts()).containsEntry(1L, 2L).containsEntry(2L, 3L)
                .containsEntry(3L, 3L);
        // Options 2 and 3 tie on 3 points.
        // AI-generated with Claude Code (Opus 5.5); reviewed and tested by Gabriel Mieses.
        assertThat(result.winningOptionId()).isNull();
        assertThat(result.tiedOptionIds()).containsExactly(2L, 3L);
    }

    @Test
    void rankedChoiceTransfersVotesAcrossMultipleRounds() {
        List<List<Long>> ballots = List.of(
                List.of(1L, 2L, 3L), List.of(1L, 2L, 3L),
                List.of(2L, 3L, 1L), List.of(2L, 3L, 1L), List.of(3L, 2L, 1L));
        CountResult result = CountingAlgorithms.count(
                OPTIONS, ballots, CountingMethod.RANKED_CHOICE);
        assertThat(result.winningOptionId()).isEqualTo(2L);
        assertThat(result.rounds()).hasSize(2);
        assertThat(result.rounds().get(0).counts())
                .containsEntry(1L, 2L).containsEntry(2L, 2L).containsEntry(3L, 1L);
        assertThat(result.rounds().get(0).eliminatedOptionId()).isEqualTo(3L);
        assertThat(result.rounds().get(1).eliminatedOptionId()).isNull();
        assertThat(result.counts()).containsEntry(1L, 2L).containsEntry(2L, 3L)
                .doesNotContainKey(3L);
        assertThat(ballots.get(4)).containsExactly(3L, 2L, 1L);
        assertThatThrownBy(() -> result.rounds().get(0).counts().put(1L, 9L))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    // Ballots changed for tie handling (the old 2-2 second round is now a tie): 3 of 6 is no
    // majority, but once the exhausted ballot leaves the denominator 3 of 5 is.
    // AI-generated with Claude Code (Opus 5.5); reviewed and tested by Gabriel Mieses.
    @Test
    void exhaustedVotesLeaveMajorityDenominatorAndTotalStaysFixed() {
        CountResult result = CountingAlgorithms.count(OPTIONS,
                List.of(List.of(1L), List.of(1L), List.of(1L), List.of(2L), List.of(2L),
                        List.of(3L)),
                CountingMethod.RANKED_CHOICE);
        assertThat(result.winningOptionId()).isEqualTo(1L);
        assertThat(result.rounds()).hasSize(2);
        assertThat(result.rounds().get(0).activeBallots()).isEqualTo(6);
        assertThat(result.rounds().get(0).eliminatedOptionId()).isEqualTo(3L);
        assertThat(result.rounds().get(1).exhaustedBallots()).isEqualTo(1);
        assertThat(result.rounds().get(1).activeBallots()).isEqualTo(5);
        assertThat(result.totalBallots()).isEqualTo(6);
    }

    @Test
    void immediateMajorityNeedsNoElimination() {
        CountResult result = CountingAlgorithms.count(OPTIONS,
                List.of(List.of(3L), List.of(3L), List.of(2L)), CountingMethod.RANKED_CHOICE);
        assertThat(result.winningOptionId()).isEqualTo(3L);
        assertThat(result.rounds()).hasSize(1);
        assertThat(result.rounds().get(0).eliminatedOptionId()).isNull();
    }

    @Test
    void invalidStoredBallotsFailInsteadOfSilentlyChangingElection() {
        List<List<List<Long>>> badSets = new ArrayList<>();
        badSets.add(List.of(List.of()));
        badSets.add(List.of(List.of(1L, 1L)));
        badSets.add(List.of(List.of(99L)));
        badSets.add(Arrays.asList((List<Long>) null));
        badSets.add(List.of(Arrays.asList(1L, null)));
        for (List<List<Long>> ballots : badSets) {
            assertThatIllegalArgumentException().isThrownBy(() ->
                    CountingAlgorithms.count(OPTIONS, ballots, CountingMethod.PLURALITY));
        }
        assertThatIllegalArgumentException().isThrownBy(() ->
                CountingAlgorithms.count(OPTIONS, null, CountingMethod.PLURALITY));
    }

    @Test
    void invalidOptionsAndMethodsAreRejected() {
        List<List<Long>> invalid = Arrays.asList(
                null, List.of(), List.of(1L), List.of(1L, 1L), Arrays.asList(1L, null));
        for (List<Long> options : invalid) {
            assertThatIllegalArgumentException().isThrownBy(() ->
                    CountingAlgorithms.count(options, List.of(), CountingMethod.BORDA));
        }
        assertThatIllegalArgumentException().isThrownBy(() ->
                CountingAlgorithms.count(OPTIONS, List.of(), null));
        for (CountingMethod method : CountingMethod.values()) {
            assertThat(CountingMethod.parse(method.wireName())).isEqualTo(method);
        }
        for (String value : Arrays.asList(null, "", "PLURALITY", "approval", " borda")) {
            assertThatIllegalArgumentException().isThrownBy(() -> CountingMethod.parse(value));
        }
    }
}
