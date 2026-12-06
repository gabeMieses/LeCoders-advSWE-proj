package com.lecoders.poll.results;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.NavigableSet;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Pure counting algorithms.
 *
 * <p>Ties: when several options share the highest score, there is no winner and the result
 * lists them in {@code tiedOptionIds}. In ranked choice the same applies when every option
 * still in the count has the same number of votes. A tie for last place in ranked choice is
 * broken by the earlier rounds (the option that had fewer votes in the most recent round
 * where the tied options differed is eliminated), and only if they were level in every
 * round by eliminating the highest option id.
 *
 * <p>AI-generated with OpenAI Codex; integration tested by Haoran (@lek1ma).
 *
 * <p>Tie handling (no winner on a tie, {@code tiedOptionIds}, and the earlier-round rule for
 * ranked-choice eliminations) AI-generated with Claude Code (Opus 5.5); reviewed and tested
 * by Gabriel Mieses.
 */
public final class CountingAlgorithms {
    private CountingAlgorithms() {}

    /**
     * Counts a validated snapshot without modifying its options or ballots.
     * Partial rankings are allowed; empty, duplicate and unknown rankings are rejected.
     */
    public static CountResult count(
            List<Long> options, List<List<Long>> ballots, CountingMethod method) {
        validate(options, ballots);
        if (method == null) {
            throw new IllegalArgumentException("counting_method is required");
        }
        if (ballots.isEmpty()) {
            return new CountResult(null, List.of(), zeroCounts(options), 0, List.of());
        }
        if (method == CountingMethod.RANKED_CHOICE) {
            return rankedChoice(options, ballots);
        }
        Map<Long, Long> counts = zeroCounts(options);
        for (List<Long> ballot : ballots) {
            if (method == CountingMethod.PLURALITY) {
                counts.merge(ballot.get(0), 1L, Long::sum);
            } else {
                for (int rank = 0; rank < ballot.size(); rank++) {
                    counts.merge(ballot.get(rank), (long) options.size() - rank - 1, Long::sum);
                }
            }
        }
        List<Long> leaders = leaders(counts);
        return new CountResult(leaders.size() == 1 ? leaders.get(0) : null,
                leaders.size() == 1 ? List.of() : leaders, counts, ballots.size(), List.of());
    }

    private static void validate(List<Long> options, List<List<Long>> ballots) {
        if (options == null || options.size() < 2
                || options.stream().anyMatch(java.util.Objects::isNull)
                || new HashSet<>(options).size() != options.size()) {
            throw new IllegalArgumentException(
                    "At least two distinct non-null option IDs required");
        }
        if (ballots == null) {
            throw new IllegalArgumentException("Ballots are required");
        }
        for (List<Long> ballot : ballots) {
            if (ballot == null || ballot.isEmpty()
                    || ballot.stream().anyMatch(java.util.Objects::isNull)
                    || !options.containsAll(ballot)
                    || new HashSet<>(ballot).size() != ballot.size()) {
                throw new IllegalArgumentException("Invalid stored ranking");
            }
        }
    }

    private static Map<Long, Long> zeroCounts(Iterable<Long> options) {
        Map<Long, Long> counts = new TreeMap<>();
        for (Long option : options) {
            counts.put(option, 0L);
        }
        return counts;
    }

    /**
     * Returns every option with the highest score, in ascending id order. More than one
     * means a tie.
     *
     * <p>AI-generated with Claude Code (Opus 5.5); reviewed and tested by Gabriel Mieses.
     */
    private static List<Long> leaders(Map<Long, Long> counts) {
        long top = Collections.max(counts.values());
        return counts.entrySet().stream().filter(entry -> entry.getValue() == top)
                .map(Map.Entry::getKey).sorted().toList();
    }

    // Tie handling AI-generated with Claude Code (Opus 5.5); reviewed and tested by
    // Gabriel Mieses.
    private static CountResult rankedChoice(List<Long> options, List<List<Long>> ballots) {
        NavigableSet<Long> active = new TreeSet<>(options);
        List<CountResult.Round> rounds = new ArrayList<>();
        while (true) {
            Map<Long, Long> counts = zeroCounts(active);
            long exhausted = 0;
            for (List<Long> ballot : ballots) {
                Long choice = ballot.stream().filter(active::contains).findFirst().orElse(null);
                if (choice == null) {
                    exhausted++;
                } else {
                    counts.merge(choice, 1L, Long::sum);
                }
            }
            // Every remaining option keeps at least the ballots that put it ahead of an
            // eliminated one, so activeBallots is never 0 here.
            long activeBallots = ballots.size() - exhausted;
            List<Long> leaders = leaders(counts);
            boolean majority = counts.get(leaders.get(0)) > activeBallots / 2;
            if (majority || leaders.size() == active.size()) {
                rounds.add(new CountResult.Round(
                        rounds.size() + 1, counts, activeBallots, exhausted, null));
                // A majority is unique; otherwise every remaining option is level: a tie.
                return majority
                        ? new CountResult(leaders.get(0), List.of(), counts, ballots.size(),
                                rounds)
                        : new CountResult(null, leaders, counts, ballots.size(), rounds);
            }
            Long eliminated = lastPlace(counts, rounds);
            rounds.add(new CountResult.Round(
                    rounds.size() + 1, counts, activeBallots, exhausted, eliminated));
            active.remove(eliminated);
        }
    }

    /**
     * Picks the option to eliminate: the one with the fewest votes this round. If several
     * share the fewest, the earlier rounds decide, most recent first: only those with the
     * fewest votes in that round stay in the running. If they were level in every round, the
     * highest option id is eliminated.
     *
     * <p>AI-generated with Claude Code (Opus 5.5); reviewed and tested by Gabriel Mieses.
     *
     * @param counts this round's counts, for the options still active
     * @param earlier the rounds already counted, oldest first
     * @return the option to eliminate
     */
    private static Long lastPlace(Map<Long, Long> counts, List<CountResult.Round> earlier) {
        List<Long> tied = fewest(counts.keySet(), counts);
        for (int index = earlier.size() - 1; index >= 0 && tied.size() > 1; index--) {
            tied = fewest(tied, earlier.get(index).counts());
        }
        return tied.get(tied.size() - 1);
    }

    /**
     * Returns the options with the lowest count, in ascending id order.
     *
     * <p>AI-generated with Claude Code (Opus 5.5); reviewed and tested by Gabriel Mieses.
     */
    private static List<Long> fewest(Collection<Long> candidates, Map<Long, Long> counts) {
        long low = candidates.stream().mapToLong(counts::get).min().orElseThrow();
        return candidates.stream().filter(option -> counts.get(option) == low).sorted()
                .toList();
    }
}
