package com.lecoders.poll.delete;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.lecoders.poll.support.MockApiKeys;
import com.lecoders.poll.support.MutableClock;
import java.time.Duration;
import java.util.Locale;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

// Test level: Endpoint test of DELETE /polls/{pollId} partitions and boundaries, through the whole
// application with real repositories. Label AI-generated with Claude Code (Opus 5.5); reviewed and
// tested by Gabriel Mieses.
/**
 * Boundary and partition tests for {@code DELETE /polls/{pollId}} that the existing delete
 * tests do not reach, through the whole application with real repositories and only the clock
 * replaced ({@link MutableClock}). Grouped by input: the poll id, the API key, and the state
 * of the poll being deleted.
 *
 * <p>AI-generated with Claude (Anthropic); reviewed by Aliasgar Sakarwala (as8199). Issue #45.
 */
@SpringBootTest(properties = "poll.api-keys=" + MockApiKeys.CLIENT_A + "," + MockApiKeys.CLIENT_B)
@AutoConfigureMockMvc
@Import(MutableClock.Config.class)
class DeletePollPartitionsTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void resetClock() {
        clock.set(MutableClock.START);
    }

    private long createPoll(String extraJson) throws Exception {
        String body = mvc.perform(post("/polls").header(MockApiKeys.HEADER, MockApiKeys.CLIENT_A)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\": \"Next map?\", \"options\": [\"Dust\", \"Nuke\"], "
                                + "\"counting_method\": \"plurality\"" + extraJson + "}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.poll_id")).longValue();
    }

    private void castBallot(long pollId, String voterId) throws Exception {
        mvc.perform(post("/polls/{id}/ballots", pollId).header(MockApiKeys.HEADER,
                        MockApiKeys.CLIENT_B).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"voter_id\": \"" + voterId + "\", \"ranked_option_ids\": [0]}"))
                .andExpect(status().isCreated());
    }

    private ResultActions deletePoll(Object pollId, String apiKey) throws Exception {
        return mvc.perform(delete("/polls/" + pollId).header(MockApiKeys.HEADER, apiKey));
    }

    private ResultActions readPoll(long pollId) throws Exception {
        return mvc.perform(get("/polls/{id}", pollId).header(MockApiKeys.HEADER,
                MockApiKeys.CLIENT_A));
    }

    /** {@code pollId}: valid {@code long} values that name no poll, and values that are not. */
    @Nested
    class PollId {

        @ParameterizedTest
        @ValueSource(strings = {"0", "-1", "9223372036854775807"})
        void validLongNamingNoPoll_returns404(String pollId) throws Exception {
            deletePoll(pollId, MockApiKeys.CLIENT_A)
                    .andExpect(status().isNotFound())
                    .andExpect(status().reason("unknown poll_id " + pollId));
        }

        @ParameterizedTest
        @ValueSource(strings = {"1.5", "9223372036854775808", "%20"})
        void notParsableAsLong_returns400(String pollId) throws Exception {
            deletePoll(pollId, MockApiKeys.CLIENT_A).andExpect(status().isBadRequest());
        }
    }

    /** {@code X-API-Key}: near-misses of the owner's key are other keys, not the owner. */
    @Nested
    class ApiKey {

        @Test
        void ownerKeyWithSurroundingSpaces_returns401AndKeepsPoll() throws Exception {
            long pollId = createPoll("");

            deletePoll(pollId, " " + MockApiKeys.CLIENT_A + " ")
                    .andExpect(status().isUnauthorized());
            readPoll(pollId).andExpect(status().isOk());
        }

        @Test
        void ownerKeyInDifferentCase_returns401AndKeepsPoll() throws Exception {
            long pollId = createPoll("");

            deletePoll(pollId, MockApiKeys.CLIENT_A.toUpperCase(Locale.ROOT))
                    .andExpect(status().isUnauthorized());
            readPoll(pollId).andExpect(status().isOk());
        }

        @Test
        void unknownKeyOnUnknownPoll_returns401NotRevealingThePollIsMissing() throws Exception {
            deletePoll(999999, "not-a-real-key").andExpect(status().isUnauthorized());
        }
    }

    /** The poll being deleted: how many ballots it has, and whether it has closed. */
    @Nested
    class PollState {

        @Test
        void noBallots_lowerBoundary_reportsZeroDeleted() throws Exception {
            long pollId = createPoll("");

            deletePoll(pollId, MockApiKeys.CLIENT_A)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.poll_id").value(pollId))
                    .andExpect(jsonPath("$.ballots_deleted").value(0));
        }

        @Test
        void oneBallot_reportsOneDeleted() throws Exception {
            long pollId = createPoll("");
            castBallot(pollId, "only-voter");

            deletePoll(pollId, MockApiKeys.CLIENT_A)
                    .andExpect(jsonPath("$.ballots_deleted").value(1));
        }

        @Test
        void manyBallots_areAllDeleted() throws Exception {
            long pollId = createPoll("");
            for (int voter = 0; voter < 25; voter++) {
                castBallot(pollId, "voter-" + voter);
            }

            deletePoll(pollId, MockApiKeys.CLIENT_A)
                    .andExpect(jsonPath("$.ballots_deleted").value(25));
            readPoll(pollId).andExpect(status().isNotFound());
        }

        @Test
        void closedPoll_canStillBeDeletedByItsOwner() throws Exception {
            long pollId = createPoll(", \"closing_time\": \""
                    + MutableClock.START.plus(Duration.ofHours(1)) + "\"");
            castBallot(pollId, "early-voter");
            clock.advance(Duration.ofDays(1));

            deletePoll(pollId, MockApiKeys.CLIENT_B).andExpect(status().isUnauthorized());
            deletePoll(pollId, MockApiKeys.CLIENT_A)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.ballots_deleted").value(1));
        }
    }
}
