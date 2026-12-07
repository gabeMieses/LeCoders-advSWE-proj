package com.lecoders.client;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A poll as returned by {@code GET /polls/{pollId}}, used to show option ids with their labels
 * and to describe the outcome of a results response in words.
 *
 * <p>AI-generated with Claude Code (Opus 5.5); reviewed and tested by Jason Dixon.
 */
public final class PollView {

    private final long pollId;
    private final String question;
    private final Map<Integer, String> labels;

    private PollView(long pollId, String question, Map<Integer, String> labels) {
        this.pollId = pollId;
        this.question = question;
        this.labels = Collections.unmodifiableMap(labels);
    }

    /**
     * Reads the parts of a poll response the client needs.
     *
     * @param poll the body of {@code GET /polls/{pollId}}
     * @return the view
     */
    public static PollView of(JsonNode poll) {
        Map<Integer, String> labels = new LinkedHashMap<>();
        for (JsonNode option : poll.path("options")) {
            labels.put(option.path("option_id").asInt(), option.path("text").asText());
        }
        return new PollView(poll.path("poll_id").asLong(), poll.path("question").asText(),
                labels);
    }

    /**
     * Returns the poll id.
     *
     * @return the id
     */
    public long pollId() {
        return pollId;
    }

    /**
     * Returns the poll's question.
     *
     * @return the question text
     */
    public String question() {
        return question;
    }

    /**
     * Returns the option ids in the poll's order.
     *
     * @return the ids, starting at 0
     */
    public List<Integer> optionIds() {
        return new ArrayList<>(labels.keySet());
    }

    /**
     * Names an option with its label and id, such as {@code Inferno (1)}.
     *
     * @param optionId the option id
     * @return the label and id, or {@code option 7} if the poll has no such option
     */
    public String name(int optionId) {
        String label = labels.get(optionId);
        return label == null ? "option " + optionId : label + " (" + optionId + ")";
    }

    /**
     * Describes who won according to one results response.
     *
     * @param result the body of {@code GET /polls/{pollId}/results}
     * @return {@code Inferno (1)}, {@code tie: Dust (0), Inferno (1)} or {@code no ballots yet}
     */
    public String outcome(JsonNode result) {
        JsonNode winner = result.path("winning_option_id");
        if (winner.isIntegralNumber()) {
            return name(winner.asInt());
        }
        List<Integer> tied = tiedOptionIds(result);
        if (tied.isEmpty()) {
            return result.path("total_ballots").asInt() == 0 ? "no ballots yet" : "no winner";
        }
        List<String> names = new ArrayList<>();
        tied.forEach(id -> names.add(name(id)));
        return "tie: " + String.join(", ", names);
    }

    /**
     * Returns the winning option, or every option tied for the win, so two results can be
     * compared: two counting methods agree when these lists are equal.
     *
     * @param result the body of {@code GET /polls/{pollId}/results}
     * @return the winner alone, the tied options in ascending order, or an empty list
     */
    public static List<Integer> winners(JsonNode result) {
        JsonNode winner = result.path("winning_option_id");
        if (winner.isIntegralNumber()) {
            return List.of(winner.asInt());
        }
        return tiedOptionIds(result);
    }

    private static List<Integer> tiedOptionIds(JsonNode result) {
        List<Integer> tied = new ArrayList<>();
        for (JsonNode id : result.path("tied_option_ids")) {
            tied.add(id.asInt());
        }
        Collections.sort(tied);
        return tied;
    }
}
