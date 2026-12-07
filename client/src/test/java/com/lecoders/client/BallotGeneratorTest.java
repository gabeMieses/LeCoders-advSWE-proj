package com.lecoders.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for {@link BallotGenerator}: ballots are always valid, seeds make runs
 * repeatable, and weights make popular options win more first places.
 *
 * <p>AI-generated with Claude Code (Opus 5.5); reviewed and tested by Jason Dixon.
 */
class BallotGeneratorTest {

    private static final List<Double> EQUAL = List.of(1.0, 1.0, 1.0, 1.0);

    @Test
    void ranking_isPermutationOfAllOptions() {
        BallotGenerator generator = new BallotGenerator(42);

        for (int i = 0; i < 200; i++) {
            List<Integer> ballot = generator.ranking(EQUAL, 10);
            assertThat(ballot).hasSize(4).containsExactlyInAnyOrder(0, 1, 2, 3);
        }
    }

    @Test
    void ranking_maxRank_makesPartialBallotsWithoutRepeats() {
        BallotGenerator generator = new BallotGenerator(7);

        for (int i = 0; i < 200; i++) {
            List<Integer> ballot = generator.ranking(EQUAL, 2);
            assertThat(ballot).hasSize(2).doesNotHaveDuplicates()
                    .allMatch(id -> id >= 0 && id < 4);
        }
    }

    @Test
    void sameSeed_givesSameWeightsAndBallots() {
        BallotGenerator first = new BallotGenerator(123);
        BallotGenerator second = new BallotGenerator(123);

        assertThat(first.randomWeights(5)).isEqualTo(second.randomWeights(5));
        for (int i = 0; i < 50; i++) {
            assertThat(first.ranking(EQUAL, 4)).isEqualTo(second.ranking(EQUAL, 4));
        }
    }

    @Test
    void differentSeeds_giveDifferentBallots() {
        List<List<Integer>> fromA = new ArrayList<>();
        List<List<Integer>> fromB = new ArrayList<>();
        BallotGenerator a = new BallotGenerator(1);
        BallotGenerator b = new BallotGenerator(2);
        for (int i = 0; i < 20; i++) {
            fromA.add(a.ranking(EQUAL, 4));
            fromB.add(b.ranking(EQUAL, 4));
        }

        assertThat(fromA).isNotEqualTo(fromB);
    }

    @Test
    void heavyOption_winsMostFirstPlaces() {
        BallotGenerator generator = new BallotGenerator(99);
        List<Double> weights = List.of(1.0, 20.0, 1.0);
        int[] firsts = new int[3];

        for (int i = 0; i < 1000; i++) {
            firsts[generator.ranking(weights, 3).get(0)]++;
        }

        assertThat(firsts[1]).isGreaterThan(800);
    }

    @Test
    void randomWeights_areBetweenOneAndFive() {
        List<Double> weights = new BallotGenerator(5).randomWeights(100);

        assertThat(weights).hasSize(100).allMatch(w -> w >= 1.0 && w < 5.0);
        assertThat(new HashSet<>(weights)).hasSizeGreaterThan(90);
    }

    @Test
    void ranking_invalidInput_isRejected() {
        BallotGenerator generator = new BallotGenerator(1);

        assertThatThrownBy(() -> generator.ranking(List.of(), 3))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> generator.ranking(EQUAL, 0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> generator.ranking(List.of(1.0, 0.0), 2))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> generator.ranking(List.of(1.0, Double.NaN), 2))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> generator.ranking(List.of(1.0, Double.POSITIVE_INFINITY), 2))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
