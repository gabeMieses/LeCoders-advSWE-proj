package com.lecoders.poll.ballot;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.lecoders.poll.support.MockApiKeys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

// <p>AI-generated with Claude Code (Opus 5.5); reviewed and tested by JB Diei.
// Full application with its own in-memory database (iteration 2 persistent storage);
// switched from @WebMvcTest by Claude (Anthropic), reviewed by Aliasgar Sakarwala (as8199).
// Test level: Endpoint test (MockMvc slice) of POST /polls/{pollId}/ballots with the real
// repositories. Label AI-generated with Claude Code (Opus 5.5); reviewed and tested by Gabriel
// Mieses.
@SpringBootTest(properties = "poll.api-keys=" + MockApiKeys.CLIENT_A + "," + MockApiKeys.CLIENT_B)
@AutoConfigureMockMvc
class CastBallotControllerTest {

    @Autowired
    private MockMvc mvc;

    private long pollId;

    /** Creates a fresh three-option poll (option ids 0, 1, 2) so tests do not share voters. */
    @BeforeEach
    void createPoll() throws Exception {
        pollId = createThreeOptionPoll();
    }

    /**
     * Creates a three-option poll owned by client A.
     *
     * <p>Extracted from {@link #createPoll()} so tests can create a second poll. AI-generated
     * with Claude Code (Opus 5.5); reviewed and tested by JB Diei.
     */
    private long createThreeOptionPoll() throws Exception {
        String body = mvc.perform(post("/polls")
                        .header(MockApiKeys.HEADER, MockApiKeys.CLIENT_A)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"question": "Next map?",
                                 "options": ["Dust", "Inferno", "Nuke"],
                                 "counting_method": "borda"}
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.poll_id")).longValue();
    }

    private ResultActions castBallot(long poll, String apiKey, String body) throws Exception {
        var request = post("/polls/{pollId}/ballots", poll)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
        if (apiKey != null) {
            request.header(MockApiKeys.HEADER, apiKey);
        }
        return mvc.perform(request);
    }

    private ResultActions castBallot(String body) throws Exception {
        return castBallot(pollId, MockApiKeys.CLIENT_A, body);
    }

    @Test
    void castBallot_validFullRanking_returns201WithBallotId() throws Exception {
        castBallot("""
                {"voter_id": "v1", "ranked_option_ids": [2, 0, 1]}
                """)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.ballot_id").isNumber());
    }

    @Test
    void castBallot_partialRanking_returns201() throws Exception {
        castBallot("""
                {"voter_id": "v1", "ranked_option_ids": [1]}
                """)
                .andExpect(status().isCreated());
    }

    @Test
    void castBallot_differentClientKey_returns201() throws Exception {
        castBallot(pollId, MockApiKeys.CLIENT_B, """
                {"voter_id": "v1", "ranked_option_ids": [0]}
                """)
                .andExpect(status().isCreated());
    }

    @Test
    void castBallot_missingApiKey_returns401() throws Exception {
        castBallot(pollId, null, """
                {"voter_id": "v1", "ranked_option_ids": [0]}
                """)
                .andExpect(status().isUnauthorized());
    }

    @Test
    void castBallot_blankApiKey_returns401() throws Exception {
        castBallot(pollId, MockApiKeys.BLANK, """
                {"voter_id": "v1", "ranked_option_ids": [0]}
                """)
                .andExpect(status().isUnauthorized());
    }

    // AI-generated with Claude Code (Opus 5.5); reviewed and tested by Jason Dixon.
    @Test
    void castBallot_unknownApiKey_returns401() throws Exception {
        castBallot(pollId, "not-a-real-key", """
                {"voter_id": "v1", "ranked_option_ids": [0]}
                """)
                .andExpect(status().isUnauthorized());
    }

    @Test
    void castBallot_unknownPoll_returns404() throws Exception {
        castBallot(pollId + 1000, MockApiKeys.CLIENT_A, """
                {"voter_id": "v1", "ranked_option_ids": [0]}
                """)
                .andExpect(status().isNotFound());
    }

    @Test
    void castBallot_missingVoterId_returns400() throws Exception {
        castBallot("""
                {"ranked_option_ids": [0]}
                """)
                .andExpect(status().isBadRequest());
    }

    @Test
    void castBallot_blankVoterId_returns400() throws Exception {
        castBallot("""
                {"voter_id": " ", "ranked_option_ids": [0]}
                """)
                .andExpect(status().isBadRequest());
    }

    @Test
    void castBallot_missingRanking_returns400() throws Exception {
        castBallot("""
                {"voter_id": "v1"}
                """)
                .andExpect(status().isBadRequest());
    }

    @Test
    void castBallot_emptyRanking_returns400() throws Exception {
        castBallot("""
                {"voter_id": "v1", "ranked_option_ids": []}
                """)
                .andExpect(status().isBadRequest());
    }

    @Test
    void castBallot_optionIdTooLarge_returns400() throws Exception {
        castBallot("""
                {"voter_id": "v1", "ranked_option_ids": [3]}
                """)
                .andExpect(status().isBadRequest());
    }

    @Test
    void castBallot_negativeOptionId_returns400() throws Exception {
        castBallot("""
                {"voter_id": "v1", "ranked_option_ids": [-1]}
                """)
                .andExpect(status().isBadRequest());
    }

    @Test
    void castBallot_nullOptionId_returns400() throws Exception {
        castBallot("""
                {"voter_id": "v1", "ranked_option_ids": [0, null]}
                """)
                .andExpect(status().isBadRequest());
    }

    @Test
    void castBallot_duplicateOptionId_returns400() throws Exception {
        castBallot("""
                {"voter_id": "v1", "ranked_option_ids": [1, 0, 1]}
                """)
                .andExpect(status().isBadRequest());
    }

    @Test
    void castBallot_voterAlreadyVoted_returns400() throws Exception {
        castBallot("""
                {"voter_id": "v1", "ranked_option_ids": [0]}
                """)
                .andExpect(status().isCreated());

        castBallot("""
                {"voter_id": "v1", "ranked_option_ids": [1]}
                """)
                .andExpect(status().isBadRequest());
    }

    // Edge cases found during the first iteration demo.
    // AI-generated with Claude Code (Opus 5.5); reviewed and tested by JB Diei.

    @Test
    void castBallot_camelCaseFieldNames_returns400NamingTheField() throws Exception {
        castBallot("""
                {"voterId": "v1", "rankedOptionIds": [0]}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(status().reason(
                        "unknown field 'voterId'; expected only voter_id and ranked_option_ids"));
    }

    @Test
    void castBallot_paddedVoterId_countsAsSameVoter() throws Exception {
        castBallot("""
                {"voter_id": "Alice", "ranked_option_ids": [0]}
                """)
                .andExpect(status().isCreated());

        castBallot("""
                {"voter_id": "  Alice ", "ranked_option_ids": [1]}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(status().reason(
                        "voter Alice has already voted on this poll"));
    }

    @Test
    void castBallot_voterIdsDifferingOnlyInCase_areDifferentVoters() throws Exception {
        castBallot("""
                {"voter_id": "Alice", "ranked_option_ids": [0]}
                """)
                .andExpect(status().isCreated());

        castBallot("""
                {"voter_id": "alice", "ranked_option_ids": [1]}
                """)
                .andExpect(status().isCreated());
    }

    @Test
    void castBallot_fractionalOptionId_returns400InsteadOfRoundingDown() throws Exception {
        castBallot("""
                {"voter_id": "v1", "ranked_option_ids": [1.9]}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(status().reason("option id 1.9 must be a whole number"));
    }

    @Test
    void castBallot_stringOptionId_returns400() throws Exception {
        castBallot("""
                {"voter_id": "v1", "ranked_option_ids": ["1"]}
                """)
                .andExpect(status().isBadRequest());
    }

    @Test
    void castBallot_numericVoterId_returns400() throws Exception {
        castBallot("""
                {"voter_id": 123, "ranked_option_ids": [0]}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(status().reason("voter_id must be a string"));
    }

    @Test
    void castBallot_optionIdBeyondIntRange_returns400WithCleanMessage() throws Exception {
        castBallot("""
                {"voter_id": "v1", "ranked_option_ids": [99999999999]}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(status().reason("unknown option id 99999999999"));
    }

    @Test
    void castBallot_rankingNotAnArray_returns400WithCleanMessage() throws Exception {
        castBallot("""
                {"voter_id": "v1", "ranked_option_ids": 0}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(status().reason(
                        "ranked_option_ids must be an array of option ids"));
    }

    @Test
    void castBallot_jsonNullBody_returns400() throws Exception {
        castBallot("null")
                .andExpect(status().isBadRequest());
    }

    @Test
    void castBallot_emptyBody_returns400WithoutJavaClassNames() throws Exception {
        castBallot("")
                .andExpect(status().isBadRequest())
                .andExpect(status().reason(
                        "request body is missing or is not valid JSON"));
    }

    @Test
    void castBallot_malformedJson_returns400WithoutParserDetails() throws Exception {
        castBallot("{\"voter_id\":")
                .andExpect(status().isBadRequest())
                .andExpect(status().reason(
                        "request body is missing or is not valid JSON"));
    }

    @Test
    void castBallot_rejectedBallot_doesNotBlockLaterValidVote() throws Exception {
        castBallot("""
                {"voter_id": "v1", "ranked_option_ids": [9]}
                """)
                .andExpect(status().isBadRequest());

        castBallot("""
                {"voter_id": "v1", "ranked_option_ids": [0]}
                """)
                .andExpect(status().isCreated());
    }

    // Partitions added for issue #44; see docs/test-partitions.md.
    // AI-generated with Claude Code (Opus 5.5); reviewed and tested by JB Diei.

    @Test
    void castBallot_deletedPoll_returns404() throws Exception {
        mvc.perform(delete("/polls/{pollId}", pollId)
                        .header(MockApiKeys.HEADER, MockApiKeys.CLIENT_A))
                .andExpect(status().isOk());

        castBallot("""
                {"voter_id": "v1", "ranked_option_ids": [0]}
                """)
                .andExpect(status().isNotFound())
                .andExpect(status().reason("unknown poll_id " + pollId));
    }

    @Test
    void castBallot_nonNumericPollId_returns400() throws Exception {
        mvc.perform(post("/polls/{pollId}/ballots", "abc")
                        .header(MockApiKeys.HEADER, MockApiKeys.CLIENT_A)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"voter_id": "v1", "ranked_option_ids": [0]}
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void castBallot_voterWhoVotedOnDifferentPoll_returns201() throws Exception {
        long otherPollId = createThreeOptionPoll();
        castBallot(otherPollId, MockApiKeys.CLIENT_A, """
                {"voter_id": "v1", "ranked_option_ids": [0]}
                """)
                .andExpect(status().isCreated());

        castBallot("""
                {"voter_id": "v1", "ranked_option_ids": [1]}
                """)
                .andExpect(status().isCreated());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void castBallot_optionIdAtRangeBoundary_returns201(int optionId) throws Exception {
        castBallot("{\"voter_id\": \"v1\", \"ranked_option_ids\": [" + optionId + "]}")
                .andExpect(status().isCreated());
    }

    @Test
    void castBallot_rankingLongerThanOptionCount_returns400() throws Exception {
        castBallot("""
                {"voter_id": "v1", "ranked_option_ids": [0, 1, 2, 0]}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(status().reason("option id 0 is ranked more than once"));
    }
}
