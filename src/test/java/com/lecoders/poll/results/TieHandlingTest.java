package com.lecoders.poll.results;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

// Test level: Unit test of tie handling in CountingAlgorithms. Label AI-generated with Claude Code
// (Opus 5.5); reviewed and tested by Gabriel Mieses.
/**
 * Unit tests of how {@link CountingAlgorithms} handles ties.
 *
 * <p>Equivalence partitions: no ballots (no winner and no tie); a unique top score (a winner,
 * even when lower places are tied); two or more options sharing the top score (no winner,
 * tied options listed in ascending id order). For ranked choice, also: every remaining option
 * level, in the first round or after eliminations (a tie); and a tie for last place that the
 * earlier rounds decide, or that was level in every round (highest id eliminated).
 *
 * <p>AI-generated with Claude Code (Opus 5.5); reviewed and tested by Gabriel Mieses.
 */
class TieHandlingTest {

    private static final List<Long> THREE = List.of(0L, 1L, 2L);

    private static CountResult count(List<Long> options, CountingMethod method,
            List<List<Long>> ballots) {
        return CountingAlgorithms.count(options, ballots, method);
    }

    /** Returns {@code times} copies of one ranking. */
    private static List<List<Long>> repeat(int times, Long... ranking) {
        List<List<Long>> ballots = new ArrayList<>();
        for (int i = 0; i < times; i++) {
            ballots.add(List.of(ranking));
        }
        return ballots;
    }

    @SafeVarargs
    private static List<List<Long>> ballots(List<List<Long>>... groups) {
        List<List<Long>> all = new ArrayList<>();
        for (List<List<Long>> group : groups) {
            all.addAll(group);
        }
        return all;
    }

    @ParameterizedTest
    @EnumSource(CountingMethod.class)
    void noBallotsMeansNoWinnerAndNoTie(CountingMethod method) {
        CountResult result = count(THREE, method, List.of());
        assertThat(result.winningOptionId()).isNull();
        assertThat(result.tiedOptionIds()).isEmpty();
    }

    @ParameterizedTest
    @EnumSource(CountingMethod.class)
    void clearWinnerHasEmptyTieList(CountingMethod method) {
        // Plurality 1 = 2 of 3, ranked choice the same majority, Borda 1 = 4, 0 = 2, 2 = 2.
        CountResult result = count(THREE, method, ballots(repeat(2, 1L, 0L), repeat(1, 2L, 0L)));
        assertThat(result.winningOptionId()).isEqualTo(1L);
        assertThat(result.tiedOptionIds()).isEmpty();
    }

    @Test
    void pluralityTwoWayTieForFirst() {
        CountResult result = count(THREE, CountingMethod.PLURALITY,
                ballots(repeat(2, 0L), repeat(2, 2L), repeat(1, 1L)));
        assertThat(result.winningOptionId()).isNull();
        assertThat(result.tiedOptionIds()).containsExactly(0L, 2L);
    }

    @Test
    void pluralityTieAmongEveryOption() {
        CountResult result = count(THREE, CountingMethod.PLURALITY,
                ballots(repeat(1, 2L), repeat(1, 1L), repeat(1, 0L)));
        assertThat(result.winningOptionId()).isNull();
        assertThat(result.tiedOptionIds()).containsExactly(0L, 1L, 2L);
    }

    @Test
    void pluralityTieBelowFirstPlaceDoesNotMatter() {
        CountResult result = count(THREE, CountingMethod.PLURALITY,
                ballots(repeat(3, 0L), repeat(1, 1L), repeat(1, 2L)));
        assertThat(result.winningOptionId()).isZero();
        assertThat(result.tiedOptionIds()).isEmpty();
    }

    @Test
    void bordaTieOnPoints() {
        // 0 gets 2 + 0 = 2 points, 1 gets 0 + 2 = 2, 2 gets 1 + 1 = 2.
        CountResult result = count(THREE, CountingMethod.BORDA,
                List.of(List.of(0L, 2L, 1L), List.of(1L, 2L, 0L)));
        assertThat(result.winningOptionId()).isNull();
        assertThat(result.tiedOptionIds()).containsExactly(0L, 1L, 2L);
    }

    @Test
    void bordaCanTieWhenPluralityHasWinner() {
        // First choices: 0 = 3, 1 = 2, 2 = 2, so plurality picks 0. Points: 0 = 3 x 2 = 6,
        // 1 = 2 x 2 + 2 x 1 = 6, 2 = 2 x 1 + 2 x 2 = 6, a three-way Borda tie.
        List<List<Long>> ballots = ballots(repeat(3, 0L), repeat(2, 1L, 2L), repeat(2, 2L, 1L));
        assertThat(count(THREE, CountingMethod.PLURALITY, ballots).winningOptionId()).isZero();
        CountResult borda = count(THREE, CountingMethod.BORDA, ballots);
        assertThat(borda.counts()).containsEntry(0L, 6L).containsEntry(1L, 6L)
                .containsEntry(2L, 6L);
        assertThat(borda.winningOptionId()).isNull();
        assertThat(borda.tiedOptionIds()).containsExactly(0L, 1L, 2L);
    }

    @Test
    void rankedChoiceThreeWayTieInFirstRoundEliminatesNothing() {
        CountResult result = count(THREE, CountingMethod.RANKED_CHOICE,
                ballots(repeat(2, 0L, 1L), repeat(2, 1L, 0L), repeat(2, 2L, 0L)));
        assertThat(result.winningOptionId()).isNull();
        assertThat(result.tiedOptionIds()).containsExactly(0L, 1L, 2L);
        assertThat(result.rounds()).hasSize(1);
        assertThat(result.rounds().get(0).eliminatedOptionId()).isNull();
    }

    @Test
    void rankedChoiceTieInFinalRoundAfterAnElimination() {
        // Round 1: 0 = 2, 1 = 2, 2 = 1. Option 2 goes and its ballot exhausts: 2-2 in round 2.
        CountResult result = count(THREE, CountingMethod.RANKED_CHOICE,
                ballots(repeat(2, 0L), repeat(2, 1L), repeat(1, 2L)));
        assertThat(result.rounds()).extracting(CountResult.Round::eliminatedOptionId)
                .containsExactly(2L, null);
        assertThat(result.winningOptionId()).isNull();
        assertThat(result.tiedOptionIds()).containsExactly(0L, 1L);
        assertThat(result.counts()).containsOnlyKeys(0L, 1L);
        assertThat(result.rounds().get(1).exhaustedBallots()).isEqualTo(1);
    }

    @Test
    void rankedChoiceLastPlaceTieIsDecidedByTheEarlierRound() {
        // Round 1: 0 = 4, 1 = 2, 2 = 3, 3 = 1, so 3 goes and its ballot moves to 1.
        // Round 2: 0 = 4, 1 = 3, 2 = 3. Options 1 and 2 tie for last, but 1 had fewer votes in
        // round 1, so 1 goes (the old rule removed the higher id, 2, and 0 would have won).
        // Round 3: 1's ballots move to 2, which wins 6 of 10.
        List<Long> four = List.of(0L, 1L, 2L, 3L);
        CountResult result = count(four, CountingMethod.RANKED_CHOICE, ballots(
                repeat(4, 0L), repeat(2, 1L, 2L), repeat(3, 2L), repeat(1, 3L, 1L, 2L)));
        assertThat(result.rounds()).extracting(CountResult.Round::eliminatedOptionId)
                .containsExactly(3L, 1L, null);
        assertThat(result.rounds().get(1).counts())
                .containsEntry(1L, 3L).containsEntry(2L, 3L);
        assertThat(result.winningOptionId()).isEqualTo(2L);
        assertThat(result.counts()).containsEntry(0L, 4L).containsEntry(2L, 6L);
        assertThat(result.tiedOptionIds()).isEmpty();
    }

    @Test
    void rankedChoiceLooksBackOnlyAsFarAsTheMostRecentRoundThatDiffers() {
        // Round 1: 0 = 10, 1 = 5, 2 = 7, 3 = 4, 4 = 1. 4 goes, its ballot moves to 1.
        // Round 2: 0 = 10, 1 = 6, 2 = 7, 3 = 4. 3 goes: two ballots to 1, one to 2, one exhausts.
        // Round 3: 0 = 10, 1 = 8, 2 = 8. Round 2 (1 = 6, 2 = 7) settles it, so 1 goes, even
        // though round 1 is never needed.
        // Round 4: 0 = 10, 2 = 13 of 23 active ballots, a majority.
        List<Long> five = List.of(0L, 1L, 2L, 3L, 4L);
        CountResult result = count(five, CountingMethod.RANKED_CHOICE, ballots(
                repeat(10, 0L), repeat(5, 1L, 2L), repeat(7, 2L), repeat(2, 3L, 1L),
                repeat(1, 3L, 2L), repeat(1, 3L), repeat(1, 4L, 1L)));
        assertThat(result.rounds()).extracting(CountResult.Round::eliminatedOptionId)
                .containsExactly(4L, 3L, 1L, null);
        assertThat(result.rounds().get(2).counts()).isEqualTo(Map.of(0L, 10L,
                1L, 8L, 2L, 8L));
        assertThat(result.counts()).isEqualTo(Map.of(0L, 10L, 2L, 13L));
        assertThat(result.rounds().get(3).activeBallots()).isEqualTo(23);
        assertThat(result.winningOptionId()).isEqualTo(2L);
    }

    @Test
    void rankedChoiceLastPlaceTieLevelInEveryRoundEliminatesHighestId() {
        // Round 1 tie for last between 1 and 2, with no earlier round to look at.
        CountResult result = count(THREE, CountingMethod.RANKED_CHOICE,
                ballots(repeat(2, 0L), repeat(1, 1L, 0L), repeat(1, 2L, 1L)));
        assertThat(result.rounds().get(0).eliminatedOptionId()).isEqualTo(2L);
        // Round 2: 0 = 2, 1 = 2, a tie between the last two.
        assertThat(result.tiedOptionIds()).containsExactly(0L, 1L);
        assertThat(result.winningOptionId()).isNull();
    }

    @Test
    void tieListIsImmutable() {
        CountResult result = count(THREE, CountingMethod.PLURALITY,
                ballots(repeat(1, 0L), repeat(1, 1L)));
        assertThat(result.tiedOptionIds()).isUnmodifiable();
    }
}
