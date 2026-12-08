package com.lecoders.poll.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lecoders.poll.BallotRepository;
import com.lecoders.poll.PollRepository;
import com.lecoders.poll.support.MockApiKeys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

// Test level: Internal integration: DELETE → PollController → poll and ballot repositories →
// database, then results, read and cast return 404. Label AI-generated with Claude Code (Opus
// 5.5); reviewed and tested by Gabriel Mieses.
/**
 * Internal integration: {@code DELETE /polls/{pollId}} → {@code PollController} →
 * {@link PollRepository} and {@link BallotRepository} → database, then results, read and cast
 * returning 404. Runs the whole application ({@code @SpringBootTest}) with real beans and an
 * in-memory database; nothing is mocked.
 *
 * <p>{@link Reused} re-runs every scenario of {@code delete/DeletePollControllerTest}, which
 * mocks both repositories, against the real ones: instead of verifying mock calls it checks
 * what is actually left in the database.
 *
 * <p>AI-generated with Claude Code (Opus 5.5); reviewed and tested by Gabriel Mieses.
 */
@SpringBootTest
@AutoConfigureMockMvc
class DeletePollIntegrationTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper mapper;

    @Autowired
    private PollRepository polls;

    @Autowired
    private BallotRepository ballots;

    private long pollId;

    /** Every test starts with a new poll owned by client A, holding 3 ballots. */
    @BeforeEach
    void createPollWithThreeBallots() throws Exception {
        pollId = createPoll();
        for (String voter : new String[] {"ana", "bo", "cy"}) {
            castBallot(pollId, voter).andExpect(status().isCreated());
        }
    }

    private long createPoll() throws Exception {
        String body = mvc.perform(post("/polls").header(MockApiKeys.HEADER, MockApiKeys.CLIENT_A)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\": \"Next map?\", "
                                + "\"options\": [\"Dust\", \"Inferno\"], "
                                + "\"counting_method\": \"plurality\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return mapper.readTree(body).get("poll_id").asLong();
    }

    private ResultActions castBallot(long id, String voter) throws Exception {
        return mvc.perform(post("/polls/{id}/ballots", id)
                .header(MockApiKeys.HEADER, MockApiKeys.CLIENT_B)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"voter_id\": \"" + voter + "\", \"ranked_option_ids\": [0]}"));
    }

    private ResultActions deletePoll(String path, String apiKey) throws Exception {
        var request = delete(path);
        if (apiKey != null) {
            request.header(MockApiKeys.HEADER, apiKey);
        }
        return mvc.perform(request);
    }

    private ResultActions deletePoll(long id, String apiKey) throws Exception {
        return deletePoll("/polls/" + id, apiKey);
    }

    private void assertNothingDeleted() {
        assertThat(polls.findById(pollId)).isPresent();
        assertThat(ballots.findByPollId(pollId)).hasSize(3);
    }

    /** What every other part of the service sees once a poll is deleted. */
    @Nested
    class AfterDelete {

        @BeforeEach
        void deleteThePoll() throws Exception {
            deletePoll(pollId, MockApiKeys.CLIENT_A).andExpect(status().isOk());
        }

        @ParameterizedTest
        @ValueSource(strings = {"plurality", "ranked_choice", "borda"})
        void resultsReturn404ForEveryCountingMethod(String method) throws Exception {
            mvc.perform(get("/polls/{id}/results", pollId)
                            .header(MockApiKeys.HEADER, MockApiKeys.CLIENT_B)
                            .param("counting_method", method))
                    .andExpect(status().isNotFound());
        }

        @Test
        void readReturns404() throws Exception {
            mvc.perform(get("/polls/{id}", pollId)
                            .header(MockApiKeys.HEADER, MockApiKeys.CLIENT_A))
                    .andExpect(status().isNotFound());
        }

        @Test
        void castReturns404AndStoresNothing() throws Exception {
            castBallot(pollId, "dee").andExpect(status().isNotFound());
            assertThat(ballots.findByPollId(pollId)).isEmpty();
        }

        @Test
        void deletingAgainReturns404() throws Exception {
            deletePoll(pollId, MockApiKeys.CLIENT_A).andExpect(status().isNotFound());
        }

        @Test
        void bothRepositoriesAreEmptyForThePoll() {
            assertThat(polls.findById(pollId)).isEmpty();
            assertThat(ballots.findByPollId(pollId)).isEmpty();
        }

        @Test
        void otherPollsAndTheirResultsAreUntouched() throws Exception {
            long other = createPoll();
            castBallot(other, "ana").andExpect(status().isCreated());
            mvc.perform(get("/polls/{id}/results", other)
                            .header(MockApiKeys.HEADER, MockApiKeys.CLIENT_B)
                            .param("counting_method", "plurality"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.total_ballots").value(1));
        }
    }

    /**
     * The scenarios of {@code delete/DeletePollControllerTest}, reused with the real
     * repositories in place of its Mockito mocks. Where that test verifies which repository
     * methods were called, this one checks the stored data instead.
     */
    @Nested
    class Reused {

        @Test
        void creatorKey_returns200WithPollIdAndBallotCount() throws Exception {
            deletePoll(pollId, MockApiKeys.CLIENT_A)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.poll_id").value(pollId))
                    .andExpect(jsonPath("$.ballots_deleted").value(3));
        }

        @Test
        void creatorKey_removesThePollAndAllItsBallots() throws Exception {
            // The mocked test checks the poll is deleted before its ballots; with real storage
            // the observable result is that both are gone.
            deletePoll(pollId, MockApiKeys.CLIENT_A);
            assertThat(polls.findById(pollId)).isEmpty();
            assertThat(ballots.findByPollId(pollId)).isEmpty();
        }

        @Test
        void otherClientKey_returns401AndDeletesNothing() throws Exception {
            deletePoll(pollId, MockApiKeys.CLIENT_B).andExpect(status().isUnauthorized());
            assertNothingDeleted();
        }

        @Test
        void missingApiKey_returns401AndDeletesNothing() throws Exception {
            deletePoll(pollId, null).andExpect(status().isUnauthorized());
            assertNothingDeleted();
        }

        @Test
        void blankApiKey_returns401AndDeletesNothing() throws Exception {
            deletePoll(pollId, MockApiKeys.BLANK).andExpect(status().isUnauthorized());
            assertNothingDeleted();
        }

        @Test
        void unknownApiKey_returns401AndDeletesNothing() throws Exception {
            deletePoll(pollId, "not-a-real-key").andExpect(status().isUnauthorized());
            assertNothingDeleted();
        }

        @Test
        void unknownPoll_returns404AndDeletesNothing() throws Exception {
            deletePoll(Long.MAX_VALUE, MockApiKeys.CLIENT_A).andExpect(status().isNotFound());
            assertNothingDeleted();
        }

        @Test
        void nonNumericPollId_returns400AndDeletesNothing() throws Exception {
            deletePoll("/polls/abc", MockApiKeys.CLIENT_A).andExpect(status().isBadRequest());
            assertNothingDeleted();
        }
    }
}
