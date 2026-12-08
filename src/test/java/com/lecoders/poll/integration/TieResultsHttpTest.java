package com.lecoders.poll.integration;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lecoders.poll.support.MockApiKeys;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

// Test level: Internal integration: cast ballot → ballot store → ResultsService → results JSON,
// for ties. Label AI-generated with Claude Code (Opus 5.5); reviewed and tested by Gabriel Mieses.
/**
 * Integration test of ties through the whole application: create a poll, cast ballots and
 * read {@code winning_option_id} and {@code tied_option_ids} from the results JSON.
 *
 * <p>AI-generated with Claude Code (Opus 5.5); reviewed and tested by Gabriel Mieses.
 */
@SpringBootTest(properties = "poll.api-keys=" + MockApiKeys.CLIENT_A + "," + MockApiKeys.CLIENT_B)
@AutoConfigureMockMvc
class TieResultsHttpTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper mapper;

    private long createPoll() throws Exception {
        String body = mvc.perform(post("/polls").header(MockApiKeys.HEADER, MockApiKeys.CLIENT_A)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\": \"Next map?\", \"options\": "
                                + "[\"Dust\", \"Inferno\", \"Nuke\"], "
                                + "\"counting_method\": \"plurality\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return mapper.readTree(body).get("poll_id").asLong();
    }

    private void vote(long pollId, String voter, String ranking) throws Exception {
        mvc.perform(post("/polls/{id}/ballots", pollId)
                        .header(MockApiKeys.HEADER, MockApiKeys.CLIENT_B)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"voter_id\": \"" + voter + "\", \"ranked_option_ids\": "
                                + ranking + "}"))
                .andExpect(status().isCreated());
    }

    private ResultActions results(long pollId, String method) throws Exception {
        return mvc.perform(get("/polls/{id}/results", pollId)
                .header(MockApiKeys.HEADER, MockApiKeys.CLIENT_A)
                .param("counting_method", method));
    }

    @Test
    void tieReportsNoWinnerAndListsTiedOptions() throws Exception {
        long pollId = createPoll();
        vote(pollId, "ana", "[0]");
        vote(pollId, "bo", "[2]");
        for (String method : new String[] {"plurality", "ranked_choice"}) {
            results(pollId, method).andExpect(status().isOk())
                    .andExpect(jsonPath("$.winning_option_id").value(nullValue()))
                    .andExpect(jsonPath("$.tied_option_ids", contains(0, 2)));
        }
    }

    @Test
    void breakingTheTieProducesWinnerAndEmptyTieList() throws Exception {
        long pollId = createPoll();
        vote(pollId, "ana", "[0]");
        vote(pollId, "bo", "[2]");
        vote(pollId, "cy", "[2, 0]");
        results(pollId, "plurality").andExpect(status().isOk())
                .andExpect(jsonPath("$.winning_option_id").value(2))
                .andExpect(jsonPath("$.tied_option_ids", empty()));
    }

    @Test
    void emptyPollHasNoWinnerAndNoTie() throws Exception {
        results(createPoll(), "borda").andExpect(status().isOk())
                .andExpect(jsonPath("$.winning_option_id").value(nullValue()))
                .andExpect(jsonPath("$.tied_option_ids", empty()));
    }
}
