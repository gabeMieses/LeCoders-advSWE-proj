package com.lecoders.client;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for {@link PollView}: option labels and how results are described.
 *
 * <p>AI-generated with Claude Code (Opus 5.5); reviewed and tested by Jason Dixon.
 */
class PollViewTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    private static final PollView POLL = PollView.of(json("""
            {"poll_id":5,"question":"Next map?","options":[
              {"option_id":0,"text":"Dust"},{"option_id":1,"text":"Inferno"},
              {"option_id":2,"text":"Nuke"}]}"""));

    static JsonNode json(String text) {
        try {
            return JSON.readTree(text);
        } catch (java.io.IOException e) {
            throw new IllegalArgumentException(e);
        }
    }

    @Test
    void of_readsIdQuestionAndOptions() {
        assertThat(POLL.pollId()).isEqualTo(5);
        assertThat(POLL.question()).isEqualTo("Next map?");
        assertThat(POLL.optionIds()).containsExactly(0, 1, 2);
        assertThat(POLL.name(1)).isEqualTo("Inferno (1)");
        assertThat(POLL.name(9)).isEqualTo("option 9");
    }

    @Test
    void outcome_winner() {
        JsonNode result = json("{\"winning_option_id\":1,\"tied_option_ids\":[],"
                + "\"total_ballots\":3}");

        assertThat(POLL.outcome(result)).isEqualTo("Inferno (1)");
        assertThat(PollView.winners(result)).containsExactly(1);
    }

    @Test
    void outcome_tie_listsTiedOptionsInOrder() {
        JsonNode result = json("{\"winning_option_id\":null,\"tied_option_ids\":[2,0],"
                + "\"total_ballots\":2}");

        assertThat(POLL.outcome(result)).isEqualTo("tie: Dust (0), Nuke (2)");
        assertThat(PollView.winners(result)).containsExactly(0, 2);
    }

    @Test
    void outcome_noBallots() {
        JsonNode result = json("{\"winning_option_id\":null,\"tied_option_ids\":[],"
                + "\"total_ballots\":0}");

        assertThat(POLL.outcome(result)).isEqualTo("no ballots yet");
        assertThat(PollView.winners(result)).isEmpty();
    }

    @Test
    void outcome_ballotsButNoWinnerOrTie_saysNoWinner() {
        JsonNode result = json("{\"winning_option_id\":null,\"total_ballots\":4}");

        assertThat(POLL.outcome(result)).isEqualTo("no winner");
    }
}
