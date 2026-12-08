package com.lecoders.poll.poll;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.lecoders.poll.BallotRepository;
import com.lecoders.poll.support.MockApiKeys;
import com.lecoders.poll.support.MutableClock;
import java.time.Duration;
import java.time.Instant;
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

/**
 * Tests the closing-time rules of {@code POST /polls} and {@code POST /polls/{pollId}/ballots}
 * over MockMvc, with the real repositories and a {@link MutableClock} so the time can be set
 * exactly.
 *
 * <p>Equivalence partitions for {@code closing_time} on create: absent or null (no closing
 * time); a valid timestamp in the future, in UTC ({@code Z}) or another offset; in the past,
 * with the boundary at now (1 ms before, exactly now, 1 ms after); not a timestamp, or a
 * timestamp without a time zone; not a string. For casting a ballot, the partitions are a
 * poll with no closing time, and a poll whose closing time is after, exactly at, or before
 * the current time.
 *
 * <p>AI-generated with Claude Code (Opus 5.5); reviewed and tested by Gabriel Mieses.
 */
// Full application with its own in-memory database (iteration 2 persistent storage);
// switched from @WebMvcTest by Claude (Anthropic), reviewed by Aliasgar Sakarwala (as8199).
// Test level: Endpoint test (MockMvc slice) of closing_time on POST /polls and ballots, with real
// repositories and a MutableClock. Label AI-generated with Claude Code (Opus 5.5); reviewed and
// tested by Gabriel Mieses.
@SpringBootTest
@AutoConfigureMockMvc
@Import(MutableClock.Config.class)
class ClosingTimeControllerTest {

    private static final Instant NOW = MutableClock.START;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private MutableClock clock;

    @Autowired
    private BallotRepository ballots;

    /** Every test starts at the same instant, whatever an earlier test did to the clock. */
    @BeforeEach
    void resetClock() {
        clock.set(NOW);
    }

    private ResultActions createPoll(String closingTimeJson) throws Exception {
        String closing = closingTimeJson == null ? "" : ", \"closing_time\": " + closingTimeJson;
        return mvc.perform(post("/polls")
                .header(MockApiKeys.HEADER, MockApiKeys.CLIENT_A)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"question\": \"Next map?\", \"options\": [\"Dust\", \"Nuke\"], "
                        + "\"counting_method\": \"plurality\"" + closing + "}"));
    }

    private long createPollClosingAt(Instant closingTime) throws Exception {
        String body = createPoll("\"" + closingTime + "\"")
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.poll_id")).longValue();
    }

    private ResultActions castBallot(long pollId, String apiKey, String body) throws Exception {
        return mvc.perform(post("/polls/{pollId}/ballots", pollId)
                .header(MockApiKeys.HEADER, apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private ResultActions castBallot(long pollId, String voterId) throws Exception {
        return castBallot(pollId, MockApiKeys.CLIENT_B,
                "{\"voter_id\": \"" + voterId + "\", \"ranked_option_ids\": [0]}");
    }

    /** {@code closing_time} on {@code POST /polls}. */
    @Nested
    class Create {

        @Test
        void absent_createsPollThatNeverCloses() throws Exception {
            createPoll(null).andExpect(status().isCreated())
                    .andExpect(jsonPath("$.closing_time").value(nullValue()))
                    .andExpect(jsonPath("$.option_ids.length()").value(2));
        }

        @Test
        void jsonNull_createsPollThatNeverCloses() throws Exception {
            createPoll("null").andExpect(status().isCreated())
                    .andExpect(jsonPath("$.closing_time").value(nullValue()));
        }

        @Test
        void futureUtcTimestamp_isStoredAndEchoed() throws Exception {
            createPoll("\"2026-12-10T18:00:00Z\"").andExpect(status().isCreated())
                    .andExpect(jsonPath("$.closing_time").value("2026-12-10T18:00:00Z"));
        }

        @Test
        void otherOffset_isEchoedInUtc() throws Exception {
            createPoll("\"2026-12-10T20:30:00+02:00\"").andExpect(status().isCreated())
                    .andExpect(jsonPath("$.closing_time").value("2026-12-10T18:30:00Z"));
        }

        @Test
        void fractionalSeconds_areKept() throws Exception {
            createPoll("\"2026-12-10T18:00:00.250Z\"").andExpect(status().isCreated())
                    .andExpect(jsonPath("$.closing_time").value("2026-12-10T18:00:00.250Z"));
        }

        @Test
        void oneMillisecondAfterNow_isAccepted() throws Exception {
            createPoll("\"" + NOW.plusMillis(1) + "\"").andExpect(status().isCreated());
        }

        @Test
        void exactlyNow_isRejected() throws Exception {
            createPoll("\"" + NOW + "\"").andExpect(status().isBadRequest())
                    .andExpect(status().reason("closing_time must be in the future"));
        }

        @Test
        void oneMillisecondBeforeNow_isRejected() throws Exception {
            createPoll("\"" + NOW.minusMillis(1) + "\"").andExpect(status().isBadRequest())
                    .andExpect(status().reason("closing_time must be in the future"));
        }

        @Test
        void farPast_isRejected() throws Exception {
            createPoll("\"2020-01-01T00:00:00Z\"").andExpect(status().isBadRequest());
        }

        @ParameterizedTest(name = "closing_time {0}")
        @ValueSource(strings = {"\"\"", "\"   \"", "\"tomorrow\"", "\"2026-12-10\"",
                "\"2026-12-10T18:00:00\"", "\"2026-13-01T00:00:00Z\"",
                "\"2026-12-10 18:00:00Z\"", "1765389600", "true"})
        void notAnIsoTimestampWithZone_isRejected(String closingTime) throws Exception {
            createPoll(closingTime).andExpect(status().isBadRequest())
                    .andExpect(status().reason(containsString("ISO-8601")));
        }

        @Test
        void jsonObject_isRejectedAsUnreadableBody() throws Exception {
            createPoll("{\"at\": \"2026-12-10T18:00:00Z\"}").andExpect(status().isBadRequest());
        }

        @Test
        void invalidKey_isCheckedBeforeClosingTime() throws Exception {
            mvc.perform(post("/polls").header(MockApiKeys.HEADER, "wrong")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"question\": \"Q?\", \"options\": [\"A\", \"B\"], "
                                    + "\"counting_method\": \"borda\", "
                                    + "\"closing_time\": \"not a time\"}"))
                    .andExpect(status().isUnauthorized());
        }
    }

    /** Casting ballots on polls with and without a closing time. */
    @Nested
    class Cast {

        @Test
        void pollWithoutClosingTime_acceptsBallotsYearsLater() throws Exception {
            String body = createPoll(null).andReturn().getResponse().getContentAsString();
            long pollId = ((Number) JsonPath.read(body, "$.poll_id")).longValue();
            clock.advance(Duration.ofDays(3650));
            castBallot(pollId, "v1").andExpect(status().isCreated());
        }

        @Test
        void oneMillisecondBeforeClosing_isAccepted() throws Exception {
            long pollId = createPollClosingAt(NOW.plusSeconds(60));
            clock.set(NOW.plusSeconds(60).minusMillis(1));
            castBallot(pollId, "v1").andExpect(status().isCreated());
        }

        @Test
        void exactlyAtClosing_isRejected() throws Exception {
            long pollId = createPollClosingAt(NOW.plusSeconds(60));
            clock.set(NOW.plusSeconds(60));
            castBallot(pollId, "v1").andExpect(status().isBadRequest())
                    .andExpect(status().reason("poll " + pollId
                            + " closed at 2026-12-10T12:01:00Z; ballots are no longer accepted"));
        }

        @Test
        void afterClosing_isRejectedAndStoresNothing() throws Exception {
            long pollId = createPollClosingAt(NOW.plusSeconds(60));
            castBallot(pollId, "early").andExpect(status().isCreated());
            clock.advance(Duration.ofHours(1));
            castBallot(pollId, "late").andExpect(status().isBadRequest());
            assertThat(ballots.findByPollId(pollId)).extracting("voterId")
                    .containsExactly("early");
        }

        @Test
        void closedPoll_isReportedBeforeBodyErrors() throws Exception {
            long pollId = createPollClosingAt(NOW.plusSeconds(1));
            clock.advance(Duration.ofSeconds(2));
            castBallot(pollId, MockApiKeys.CLIENT_A, "{\"ranked_option_ids\": [9]}")
                    .andExpect(status().isBadRequest())
                    .andExpect(status().reason(containsString("closed at")));
        }

        @Test
        void closedPoll_stillChecksKeyAndPollFirst() throws Exception {
            long pollId = createPollClosingAt(NOW.plusSeconds(1));
            clock.advance(Duration.ofSeconds(2));
            castBallot(pollId, "wrong", "{}").andExpect(status().isUnauthorized());
            castBallot(999_999, "v1").andExpect(status().isNotFound());
        }

        @Test
        void closedPoll_canStillBeDeletedByItsOwner() throws Exception {
            long pollId = createPollClosingAt(NOW.plusSeconds(1));
            castBallot(pollId, "v1").andExpect(status().isCreated());
            clock.advance(Duration.ofSeconds(2));
            mvc.perform(delete("/polls/{pollId}", pollId)
                            .header(MockApiKeys.HEADER, MockApiKeys.CLIENT_A))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.ballots_deleted").value(1));
        }
    }
}
