package com.lecoders.poll.results;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.params.provider.Arguments;

/**
 * Shared, hand-calculated elections for iteration 2.
 *
 * <p>AI-generated with OpenAI Codex; reviewed and tested by Haoran Guo.
 *
 * <p>Made public, so tests in the {@code integration} package can share the same elections,
 * AI-generated with Claude Code (Opus 5.5); reviewed and tested by Gabriel Mieses.
 */
public final class ResultsTestFixtures {
    public static final List<Long> OPTIONS = List.of(0L, 1L, 2L);

    private ResultsTestFixtures() {}

    /** Hand-calculated elections: method, rankings and expected counts. */
    public static Stream<Arguments> elections() {
        List<List<Long>> rankings = List.of(List.of(1L, 0L, 2L), List.of(1L), List.of(0L, 1L));
        return Stream.of(
                Arguments.of(CountingMethod.PLURALITY, rankings, Map.of(0L, 1L, 1L, 2L, 2L, 0L)),
                Arguments.of(CountingMethod.BORDA, rankings, Map.of(0L, 3L, 1L, 5L, 2L, 0L)),
                Arguments.of(CountingMethod.RANKED_CHOICE, rankings,
                        Map.of(0L, 1L, 1L, 2L, 2L, 0L)));
    }

    /** Invalid ballot sets, each with a name for the test report. */
    public static Stream<Arguments> invalidBallotSets() {
        return Stream.of(
                Arguments.of("missing set", null),
                Arguments.of("null ballot", Arrays.asList((List<Long>) null)),
                Arguments.of("empty ranking", List.of(List.of())),
                Arguments.of("null option", List.of(Arrays.asList(0L, null))),
                Arguments.of("duplicate option", List.of(List.of(0L, 0L))),
                Arguments.of("below option range", List.of(List.of(-1L))),
                Arguments.of("above option range", List.of(List.of(3L))),
                Arguments.of("too many ranks", List.of(List.of(0L, 1L, 2L, 3L))));
    }

    /** Invalid option lists, each with a name for the test report. */
    public static Stream<Arguments> invalidOptions() {
        return Stream.of(
                Arguments.of("null options", null),
                Arguments.of("zero options", List.of()),
                Arguments.of("one option", List.of(0L)),
                Arguments.of("duplicate options", List.of(0L, 0L)),
                Arguments.of("null option", Arrays.asList(0L, null)));
    }

    /** Single-choice ballots: the given number for options 0, 1 and 2. */
    public static List<List<Long>> firstChoices(int first, int second, int third) {
        List<List<Long>> ballots = new ArrayList<>();
        int[] sizes = {first, second, third};
        for (int option = 0; option < sizes.length; option++) {
            for (int vote = 0; vote < sizes[option]; vote++) {
                ballots.add(List.of((long) option));
            }
        }
        return ballots;
    }
}
