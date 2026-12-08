package com.lecoders.poll.read;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.lecoders.poll.support.MockApiKeys;
import com.lecoders.poll.support.MutableClock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.hamcrest.Matchers;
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

// Test level: Endpoint and internal integration test of GET /polls/{pollId} through the whole
// application with real repositories, including use of its option ids with ballots and results.
// Label AI-generated with Claude Code (Opus 5.5); reviewed and tested by Gabriel Mieses.
/**
 * Endpoint and internal integration tests for {@code GET /polls/{pollId}}, through the whole
 * application with real repositories and only the clock replaced ({@link MutableClock}).
 * Grouped by input: the poll id, the API key, the poll's closing time, and how reading a poll
 * works together with the other endpoints.
 *
 * <p>AI-generated with Claude (Anthropic); reviewed by Aliasgar Sakarwala (as8199).
 */
@SpringBootTest(properties = "poll.api-keys=" + MockApiKeys.CLIENT_A + "," + MockApiKeys.CLIENT_B)
@AutoConfigureMockMvc
@Import(MutableClock.Config.class)
class ReadPollControllerTest {

    private static final Instant NOW = MutableClock.START;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void resetClock() {
        clock.set(NOW);
    }

    private long createPoll(String apiKey, String extraJson) throws Exception {
        String body = mvc.perform(post("/polls").header(MockApiKeys.HEADER, apiKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\": \"Next map?\", "
                                + "\"options\": [\"Dust\", \"Inferno\", \"Nuke\"], "
                                + "\"counting_method\": \"borda\"" + extraJson + "}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.poll_id")).longValue();
    }

    private long createPoll() throws Exception {
        return createPoll(MockApiKeys.CLIENT_A, "");
    }

    private ResultActions readPoll(Object pollId, String apiKey) throws Exception {
        var request = get("/polls/" + pollId);
        if (apiKey != null) {
            request.header(MockApiKeys.HEADER, apiKey);
        }
        return mvc.perform(request);
    }

    /** {@code pollId}: existing, unknown, deleted, and not a valid {@code long}. */
    @Nested
    class PollId {

        @Test
        void existingPoll_returns200WithQuestionLabelledOptionsAndStatus() throws Exception {
            long pollId = createPoll();

            readPoll(pollId, MockApiKeys.CLIENT_A)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.poll_id").value(pollId))
                    .andExpect(jsonPath("$.question").value("Next map?"))
                    .andExpect(jsonPath("$.options.length()").value(3))
                    .andExpect(jsonPath("$.options[0].option_id").value(0))
                    .andExpect(jsonPath("$.options[0].text").value("Dust"))
                    .andExpect(jsonPath("$.options[2].option_id").value(2))
                    .andExpect(jsonPath("$.options[2].text").value("Nuke"))
                    .andExpect(jsonPath("$.counting_method").value("borda"))
                    .andExpect(jsonPath("$.closing_time").value(Matchers.nullValue()))
                    .andExpect(jsonPath("$.closed").value(false))
                    .andExpect(jsonPath("$.is_owner").value(true));
        }

        @ParameterizedTest
        @ValueSource(strings = {"999999", "0", "-1", "9223372036854775807"})
        void unknownButValidId_returns404(String pollId) throws Exception {
            readPoll(pollId, MockApiKeys.CLIENT_A)
                    .andExpect(status().isNotFound())
                    .andExpect(status().reason("unknown poll_id " + pollId));
        }

        @Test
        void deletedPoll_returns404() throws Exception {
            long pollId = createPoll();
            mvc.perform(delete("/polls/{id}", pollId).header(MockApiKeys.HEADER,
                    MockApiKeys.CLIENT_A)).andExpect(status().isOk());

            readPoll(pollId, MockApiKeys.CLIENT_A).andExpect(status().isNotFound());
        }

        @ParameterizedTest
        @ValueSource(strings = {"abc", "1.5", "9223372036854775808", "%20"})
        void notParsableAsLong_returns400(String pollId) throws Exception {
            readPoll(pollId, MockApiKeys.CLIENT_A).andExpect(status().isBadRequest());
        }
    }

    /** {@code X-API-Key}: missing, blank, unknown, the creator's key, another client's key. */
    @Nested
    class ApiKey {

        @Test
        void missingKey_returns401() throws Exception {
            readPoll(createPoll(), null).andExpect(status().isUnauthorized());
        }

        @ParameterizedTest
        @ValueSource(strings = {"   ", "not-a-real-key", "demo-key-1"})
        void blankOrUnknownKey_returns401(String apiKey) throws Exception {
            readPoll(createPoll(), apiKey).andExpect(status().isUnauthorized());
        }

        @Test
        void unknownKeyOnUnknownPoll_returns401NotRevealingThePollIsMissing() throws Exception {
            readPoll(999999, "not-a-real-key").andExpect(status().isUnauthorized());
        }

        @Test
        void anotherClientsKey_canReadButIsNotOwner() throws Exception {
            long pollId = createPoll();

            readPoll(pollId, MockApiKeys.CLIENT_B)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.question").value("Next map?"))
                    .andExpect(jsonPath("$.is_owner").value(false));
        }

        @Test
        void response_neverContainsTheCreatorsKey() throws Exception {
            readPoll(createPoll(), MockApiKeys.CLIENT_B)
                    .andExpect(content().string(not(Matchers.containsString(
                            MockApiKeys.CLIENT_A))));
        }
    }

    /** The poll's closing time: none, in the future, reached exactly, and passed. */
    @Nested
    class ClosingTime {

        private final Instant closing = NOW.plus(Duration.ofHours(1));

        private long createClosingPoll() throws Exception {
            return createPoll(MockApiKeys.CLIENT_A, ", \"closing_time\": \"" + closing + "\"");
        }

        @Test
        void futureClosingTime_isShownInUtcAndPollIsOpen() throws Exception {
            long pollId = createPoll(MockApiKeys.CLIENT_A,
                    ", \"closing_time\": \"2026-12-10T15:00:00+02:00\"");

            readPoll(pollId, MockApiKeys.CLIENT_A)
                    .andExpect(jsonPath("$.closing_time").value("2026-12-10T13:00:00Z"))
                    .andExpect(jsonPath("$.closed").value(false));
        }

        @Test
        void oneMillisecondBeforeClosing_isOpen() throws Exception {
            long pollId = createClosingPoll();
            clock.set(closing.minusMillis(1));

            readPoll(pollId, MockApiKeys.CLIENT_B).andExpect(jsonPath("$.closed").value(false));
        }

        @Test
        void exactlyAtClosing_isClosed() throws Exception {
            long pollId = createClosingPoll();
            clock.set(closing);

            readPoll(pollId, MockApiKeys.CLIENT_B).andExpect(jsonPath("$.closed").value(true));
        }

        @Test
        void afterClosing_isStillReadableAndClosed() throws Exception {
            long pollId = createClosingPoll();
            clock.advance(Duration.ofDays(30));

            readPoll(pollId, MockApiKeys.CLIENT_B)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.closed").value(true))
                    .andExpect(jsonPath("$.options.length()").value(3));
        }
    }

    /** Reading a poll alongside the other endpoints. */
    @Nested
    class WithOtherEndpoints {

        @Test
        void optionIdsFromRead_areTheOnesBallotsAndResultsUse() throws Exception {
            long pollId = createPoll();
            String read = readPoll(pollId, MockApiKeys.CLIENT_B)
                    .andReturn().getResponse().getContentAsString();
            List<Integer> matches = JsonPath.read(read, "$.options[?(@.text == 'Nuke')].option_id");
            int nuke = matches.get(0);

            mvc.perform(post("/polls/{id}/ballots", pollId).header(MockApiKeys.HEADER,
                            MockApiKeys.CLIENT_B).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"voter_id\": \"v1\", \"ranked_option_ids\": [" + nuke
                                    + "]}"))
                    .andExpect(status().isCreated());
            mvc.perform(get("/polls/{id}/results", pollId).header(MockApiKeys.HEADER,
                            MockApiKeys.CLIENT_A).param("counting_method", "plurality"))
                    .andExpect(jsonPath("$.winning_option_id").value(nuke));
        }

        @Test
        void readingIsSafeAndRepeatable() throws Exception {
            long pollId = createPoll();
            String first = readPoll(pollId, MockApiKeys.CLIENT_A)
                    .andReturn().getResponse().getContentAsString();
            String second = readPoll(pollId, MockApiKeys.CLIENT_A)
                    .andReturn().getResponse().getContentAsString();

            assertThat(second).isEqualTo(first);
            mvc.perform(get("/polls/{id}/results", pollId).header(MockApiKeys.HEADER,
                            MockApiKeys.CLIENT_A).param("counting_method", "borda"))
                    .andExpect(jsonPath("$.total_ballots").value(0));
        }

        @Test
        void otherMethodsOnThePollPath_areNotAllowed() throws Exception {
            long pollId = createPoll();

            mvc.perform(put("/polls/{id}", pollId).header(MockApiKeys.HEADER,
                    MockApiKeys.CLIENT_A)).andExpect(status().isMethodNotAllowed());
            mvc.perform(post("/polls/{id}", pollId).header(MockApiKeys.HEADER,
                    MockApiKeys.CLIENT_A)).andExpect(status().isMethodNotAllowed());
        }
    }
}
