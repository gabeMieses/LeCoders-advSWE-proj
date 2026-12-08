package com.lecoders.poll.results;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lecoders.poll.support.MockApiKeys;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

// Test level: Endpoint test of GET /polls/{pollId}/results input partitions, through the whole
// application with real repositories. Label AI-generated with Claude Code (Opus 5.5); reviewed and
// tested by Gabriel Mieses.
/**
 * Result endpoint input partitions through Spring MVC and real service/repositories.
 *
 * <p>AI-generated with OpenAI Codex; reviewed and tested by Haoran Guo.
 * No network socket or test double is used.
 * The existing ResultsHttpTest independently retains real HTTP transport coverage.
 */
@SpringBootTest(properties = "poll.api-keys=" + MockApiKeys.CLIENT_A + "," + MockApiKeys.CLIENT_B)
@AutoConfigureMockMvc
class ResultsControllerPartitionsTest {
    @Autowired
    private MockMvc mvc;
    @Autowired
    private ObjectMapper mapper;

    private long createPoll() throws Exception {
        String response = mvc.perform(post("/polls")
                .header(MockApiKeys.HEADER, MockApiKeys.CLIENT_A)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"question":"Partition test", "options":["A","B","C"],
                         "counting_method":"plurality"}
                        """))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return mapper.readTree(response).get("poll_id").asLong();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"PLURALITY", "Ranked_choice", "Borda", "approval", " ",
        " plurality", "plurality ", "ranked-choice"})
    void invalidMethodsReturnBadRequestForExistingPoll(String method) throws Exception {
        long pollId = createPoll();
        MockHttpServletRequestBuilder request = get("/polls/{id}/results", pollId)
                .header(MockApiKeys.HEADER, MockApiKeys.CLIENT_A);
        if (method != null) {
            request.param("counting_method", method);
        }
        mvc.perform(request).andExpect(status().isBadRequest());
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc", "1.5", "9223372036854775808", "-9223372036854775809"})
    void nonNumericAndOverflowingPollIdsReturnBadRequest(String pollId) throws Exception {
        mvc.perform(get("/polls/{id}/results", pollId)
                .header(MockApiKeys.HEADER, MockApiKeys.CLIENT_A)
                .param("counting_method", "plurality"))
                .andExpect(status().isBadRequest());
    }

    @ParameterizedTest
    @ValueSource(strings = {"-9223372036854775808", "-1", "0", "9223372036854775807"})
    void representableUnknownPollIdsReturnNotFound(String pollId) throws Exception {
        mvc.perform(get("/polls/{id}/results", pollId)
                .header(MockApiKeys.HEADER, MockApiKeys.CLIENT_A)
                .param("counting_method", "plurality"))
                .andExpect(status().isNotFound());
    }
}
