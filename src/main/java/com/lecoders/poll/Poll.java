package com.lecoders.poll;

import java.time.Instant;
import java.util.List;
import java.util.stream.LongStream;

/**
 * A poll created by a client program.
 *
 * <p>AI-generated with Claude Code (Opus 5.5); reviewed and tested by Gabriel Mieses.
 *
 * <p>Closing time ({@code closingTime}, the 5-argument constructor and {@link #isClosedAt})
 * AI-generated with Claude Code (Opus 5.5); reviewed and tested by Gabriel Mieses.
 *
 * @param id unique poll id, or null before the poll is saved
 * @param question the question the poll asks
 * @param options the answer options voters can rank
 * @param apiKey API key of the client program that created the poll
 * @param countingMethod the counting method requested for the poll
 * @param closingTime the instant from which ballots are refused, or null if it never closes
 */
public record Poll(
        Long id, String question, List<String> options, String apiKey, String countingMethod,
        Instant closingTime) {

    /**
     * Protects the zero-based option positions used by ballot POST.
     *
     */
    public Poll {
        options = List.copyOf(options);
    }

    /**
     * Creates a poll that never closes.
     *
     * @param id unique poll id, or null before the poll is saved
     * @param question the question the poll asks
     * @param options the answer options voters can rank
     * @param apiKey API key of the client program that created the poll
     * @param countingMethod the counting method requested for the poll
     */
    public Poll(Long id, String question, List<String> options, String apiKey,
            String countingMethod) {
        this(id, question, options, apiKey, countingMethod, null);
    }

    /**
     * Matches the team's zero-based option IDs, 0 through N-1.
     *
     */
    public List<Long> optionIds() {
        return LongStream.range(0, options.size()).boxed().toList();
    }

    /**
     * Tells whether the poll has closed. A poll is closed from its closing time onwards, so a
     * ballot arriving at exactly the closing time is refused.
     *
     * @param now the current time
     * @return true if the poll has a closing time and {@code now} is at or after it
     */
    public boolean isClosedAt(Instant now) {
        return closingTime != null && !now.isBefore(closingTime);
    }
}
