package com.lecoders.poll.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lecoders.poll.Poll;
import com.lecoders.poll.PollRepository;
import com.lecoders.poll.support.MockApiKeys;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

// Test level: Internal integration: POST /polls → PollController → PollRepository → database → GET
// /polls/{pollId}. Label AI-generated with Claude Code (Opus 5.5); reviewed and tested by Gabriel
// Mieses.
/**
 * Internal integration: {@code POST /polls} → {@code PollController} → {@code CreatePollRequest}
 * → {@link PollRepository} → database, then {@code GET /polls/{pollId}} reading the same row
 * back through {@code PollView}. Runs the whole application ({@code @SpringBootTest}) with real
 * beans and an in-memory database; nothing is mocked. Between the two calls it checks the
 * stored row directly, so a mistake in either direction (writing or reading) is caught.
 *
 * <p>AI-generated with Claude Code (Opus 5.5); reviewed and tested by Gabriel Mieses.
 */
@SpringBootTest
@AutoConfigureMockMvc
class CreateThenReadPollIntegrationTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper mapper;

    @Autowired
    private PollRepository polls;

    @Test
    void createdPollIsStoredAndReadBackUnchanged() throws Exception {
        String created = mvc.perform(post("/polls")
                        .header(MockApiKeys.HEADER, MockApiKeys.CLIENT_A)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\": \"  Lunch?  \", \"options\": [\"Tacos\", "
                                + "\"Pizza\", \"Sushi\"], \"counting_method\": \"borda\", "
                                + "\"closing_time\": \"2099-06-01T20:00:00+02:00\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long pollId = mapper.readTree(created).get("poll_id").asLong();

        // What the controller wrote to the database.
        Poll stored = polls.findById(pollId).orElseThrow();
        assertThat(stored.options()).containsExactly("Tacos", "Pizza", "Sushi");
        assertThat(stored.apiKey()).isEqualTo(MockApiKeys.CLIENT_A);
        assertThat(stored.countingMethod()).isEqualTo("borda");
        assertThat(stored.closingTime()).isEqualTo(Instant.parse("2099-06-01T18:00:00Z"));

        // What reading it back returns, to the owner and to another client.
        mvc.perform(get("/polls/{id}", pollId).header(MockApiKeys.HEADER, MockApiKeys.CLIENT_A))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.poll_id").value(pollId))
                .andExpect(jsonPath("$.question").value(stored.question()))
                .andExpect(jsonPath("$.options[*].text", contains("Tacos", "Pizza", "Sushi")))
                .andExpect(jsonPath("$.options[*].option_id", contains(0, 1, 2)))
                .andExpect(jsonPath("$.counting_method").value("borda"))
                .andExpect(jsonPath("$.closing_time").value("2099-06-01T18:00:00Z"))
                .andExpect(jsonPath("$.closed").value(false))
                .andExpect(jsonPath("$.is_owner").value(true));
        mvc.perform(get("/polls/{id}", pollId).header(MockApiKeys.HEADER, MockApiKeys.CLIENT_B))
                .andExpect(jsonPath("$.is_owner").value(false));
    }

    @Test
    void rejectedCreateWritesNothing() throws Exception {
        long before = mapper.readTree(mvc.perform(post("/polls")
                        .header(MockApiKeys.HEADER, MockApiKeys.CLIENT_A)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\": \"Q?\", \"options\": [\"A\", \"B\"], "
                                + "\"counting_method\": \"plurality\"}"))
                .andReturn().getResponse().getContentAsString()).get("poll_id").asLong();

        mvc.perform(post("/polls").header(MockApiKeys.HEADER, MockApiKeys.CLIENT_A)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\": \"Q?\", \"options\": [\"A\", \"A\"], "
                                + "\"counting_method\": \"plurality\"}"))
                .andExpect(status().isBadRequest());

        // The next poll id would have been taken if the rejected poll had been stored.
        assertThat(polls.findById(before + 1)).isEmpty();
    }
}
