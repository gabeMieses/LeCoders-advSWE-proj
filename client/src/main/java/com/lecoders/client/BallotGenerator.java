package com.lecoders.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Makes random ranked ballots for the {@code simulate} command.
 *
 * <p>Each option has a popularity weight. A ballot is built by repeatedly drawing one of the
 * options not yet ranked, with probability proportional to its weight, so popular options
 * tend to be ranked higher but every ordering is possible (the Plackett-Luce model). This
 * gives elections where the counting methods can disagree, unlike uniformly random ballots,
 * which make every option roughly equal.
 *
 * <p>The same seed always produces the same weights and ballots, so a simulation can be
 * repeated exactly.
 *
 * <p>AI-generated with Claude Code (Opus 5.5); reviewed and tested by Jason Dixon.
 */
public final class BallotGenerator {

    private final Random random;

    /**
     * Creates a generator.
     *
     * @param seed the random seed; equal seeds give equal output
     */
    public BallotGenerator(long seed) {
        this.random = new Random(seed);
    }

    /**
     * Picks a random popularity for each option, between 1 (unpopular) and 5 (popular).
     *
     * @param optionCount how many options the poll has
     * @return one weight per option, in option-id order
     */
    public List<Double> randomWeights(int optionCount) {
        List<Double> weights = new ArrayList<>(optionCount);
        for (int i = 0; i < optionCount; i++) {
            weights.add(1.0 + 4.0 * random.nextDouble());
        }
        return weights;
    }

    /**
     * Makes one ranked ballot.
     *
     * @param weights one positive weight per option, in option-id order
     * @param maxRank the most options a ballot ranks; smaller values make partial ballots
     * @return option ids, most preferred first, with no repeats
     * @throws IllegalArgumentException if there are no weights, a weight is not a positive
     *     finite number, or {@code maxRank} is less than 1
     */
    public List<Integer> ranking(List<Double> weights, int maxRank) {
        if (weights.isEmpty() || maxRank < 1) {
            throw new IllegalArgumentException("need at least one option and maxRank >= 1");
        }
        List<Integer> remaining = new ArrayList<>();
        List<Double> remainingWeights = new ArrayList<>();
        for (int i = 0; i < weights.size(); i++) {
            double weight = weights.get(i);
            if (!Double.isFinite(weight) || weight <= 0) {
                throw new IllegalArgumentException("weights must be positive: " + weights);
            }
            remaining.add(i);
            remainingWeights.add(weight);
        }
        int length = Math.min(maxRank, weights.size());
        List<Integer> ballot = new ArrayList<>(length);
        while (ballot.size() < length) {
            int pick = drawIndex(remainingWeights);
            ballot.add(remaining.remove(pick));
            remainingWeights.remove(pick);
        }
        return ballot;
    }

    /** Draws an index with probability proportional to its weight. */
    private int drawIndex(List<Double> weights) {
        double total = 0;
        for (double weight : weights) {
            total += weight;
        }
        double target = random.nextDouble() * total;
        for (int i = 0; i < weights.size() - 1; i++) {
            target -= weights.get(i);
            if (target < 0) {
                return i;
            }
        }
        return weights.size() - 1;
    }
}
