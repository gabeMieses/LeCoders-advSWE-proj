package com.lecoders.poll;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.Instant;
import java.util.List;
import java.util.stream.IntStream;

/**
 * The {@code GET /polls/{pollId}} response: everything a client needs to show a poll to
 * voters, without revealing which API key created it.
 *
 * <p>AI-generated with Claude (Anthropic); reviewed by Aliasgar Sakarwala (as8199).
 *
 * @param pollId the poll's id
 * @param question the question the poll asks
 * @param options the options with their ids, in id order (0 to n-1)
 * @param countingMethod the counting method the poll was created with
 * @param closingTime the closing time in UTC (ISO-8601), or null for a poll that never closes
 * @param closed true once the closing time has been reached; ballots are then refused
 * @param isOwner true if the API key that made this request is the one that created the poll,
 *     and so may delete it
 */
public record PollView(
        @JsonProperty("poll_id") long pollId,
        String question,
        List<OptionView> options,
        @JsonProperty("counting_method") String countingMethod,
        @JsonProperty("closing_time") String closingTime,
        boolean closed,
        @JsonProperty("is_owner") boolean isOwner) {

    /**
     * Takes an immutable copy of the options, so the view cannot be changed after it is built.
     */
    public PollView {
        options = List.copyOf(options);
    }

    /**
     * Builds the view of a stored poll for one caller at one moment.
     *
     * @param poll the stored poll
     * @param callerKey the API key of the client making the request
     * @param now the current time, used to decide whether the poll has closed
     * @return the poll as the caller should see it
     */
    public static PollView of(Poll poll, String callerKey, Instant now) {
        List<OptionView> options = IntStream.range(0, poll.options().size())
                .mapToObj(index -> new OptionView(index, poll.options().get(index)))
                .toList();
        return new PollView(poll.id(), poll.question(), options, poll.countingMethod(),
                poll.closingTime() == null ? null : poll.closingTime().toString(),
                poll.isClosedAt(now), poll.apiKey().equals(callerKey));
    }

    /**
     * One answer option: the id ballots use to rank it, and its label.
     *
     * @param optionId the option's id, its zero-based position in the poll
     * @param text the option's label
     */
    public record OptionView(@JsonProperty("option_id") long optionId, String text) {
    }
}
