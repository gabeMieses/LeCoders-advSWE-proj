package com.lecoders.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for {@link PollServiceClient} against {@link FakePollServer}: that each method
 * sends the method, path, headers and JSON body docs/API.md specifies, and turns error
 * responses into {@link ServiceException}s.
 *
 * <p>AI-generated with Claude Code (Opus 5.5); reviewed and tested by Jason Dixon.
 */
class PollServiceClientTest {

    private static final String KEY = "key-123";

    private FakePollServer server;
    private PollServiceClient client;

    @BeforeEach
    void startServer() throws IOException {
        server = new FakePollServer();
        client = new PollServiceClient(server.baseUrl(), KEY);
    }

    @AfterEach
    void stopServer() {
        server.close();
    }

    @Nested
    class Requests {

        @Test
        void register_postsClientNameWithoutApiKey() throws Exception {
            server.reply(201, "{\"client_id\":1,\"client_name\":\"Sim\",\"api_key\":\"k\"}");
            PollServiceClient unregistered = new PollServiceClient(server.baseUrl(), null);

            JsonNode response = unregistered.register("Sim");

            assertThat(response.get("api_key").asText()).isEqualTo("k");
            FakePollServer.Recorded request = server.lastRequest();
            assertThat(request.method()).isEqualTo("POST");
            assertThat(request.pathAndQuery()).isEqualTo("/clients");
            assertThat(request.apiKey()).isNull();
            assertThat(request.contentType()).isEqualTo("application/json");
            assertThat(request.body()).isEqualTo("{\"client_name\":\"Sim\"}");
        }

        @Test
        void createPoll_sendsAllFieldsAndKey() throws Exception {
            server.reply(201, "{\"poll_id\":7,\"option_ids\":[0,1],\"closing_time\":null}");

            JsonNode response = client.createPoll("Lunch?", List.of("Tacos", "Pizza"), "borda",
                    "2030-01-01T00:00:00Z");

            assertThat(response.get("poll_id").asLong()).isEqualTo(7);
            FakePollServer.Recorded request = server.lastRequest();
            assertThat(request.method()).isEqualTo("POST");
            assertThat(request.pathAndQuery()).isEqualTo("/polls");
            assertThat(request.apiKey()).isEqualTo(KEY);
            assertThat(request.body()).isEqualTo("{\"question\":\"Lunch?\","
                    + "\"counting_method\":\"borda\",\"options\":[\"Tacos\",\"Pizza\"],"
                    + "\"closing_time\":\"2030-01-01T00:00:00Z\"}");
        }

        @Test
        void createPoll_withoutClosingTime_leavesFieldOut() throws Exception {
            server.reply(201, "{\"poll_id\":7}");

            client.createPoll("Lunch?", List.of("Tacos", "Pizza"), "plurality", null);

            assertThat(server.lastRequest().body()).doesNotContain("closing_time");
        }

        @Test
        void getPoll_getsPollPathWithKeyAndNoBody() throws Exception {
            server.reply(200, "{\"poll_id\":3,\"question\":\"Q?\"}");

            JsonNode poll = client.getPoll(3);

            assertThat(poll.get("question").asText()).isEqualTo("Q?");
            FakePollServer.Recorded request = server.lastRequest();
            assertThat(request.method()).isEqualTo("GET");
            assertThat(request.pathAndQuery()).isEqualTo("/polls/3");
            assertThat(request.apiKey()).isEqualTo(KEY);
            assertThat(request.body()).isEmpty();
        }

        @Test
        void castBallot_postsVoterAndRanking() throws Exception {
            server.reply(201, "{\"ballot_id\":11}");

            JsonNode response = client.castBallot(3, "alice", List.of(2, 0, 1));

            assertThat(response.get("ballot_id").asLong()).isEqualTo(11);
            FakePollServer.Recorded request = server.lastRequest();
            assertThat(request.pathAndQuery()).isEqualTo("/polls/3/ballots");
            assertThat(request.body())
                    .isEqualTo("{\"voter_id\":\"alice\",\"ranked_option_ids\":[2,0,1]}");
        }

        @Test
        void getResults_putsCountingMethodInQuery() throws Exception {
            server.reply(200, "{\"winning_option_id\":1}");

            client.getResults(3, "ranked_choice");

            FakePollServer.Recorded request = server.lastRequest();
            assertThat(request.method()).isEqualTo("GET");
            assertThat(request.pathAndQuery())
                    .isEqualTo("/polls/3/results?counting_method=ranked_choice");
        }

        @Test
        void deletePoll_sendsDeleteWithKey() throws Exception {
            server.reply(200, "{\"poll_id\":3,\"ballots_deleted\":4}");

            JsonNode response = client.deletePoll(3);

            assertThat(response.get("ballots_deleted").asInt()).isEqualTo(4);
            assertThat(server.lastRequest().method()).isEqualTo("DELETE");
            assertThat(server.lastRequest().pathAndQuery()).isEqualTo("/polls/3");
            assertThat(server.lastRequest().apiKey()).isEqualTo(KEY);
        }

        @Test
        void baseUrlWithTrailingSlashes_doesNotDoubleTheSlash() throws Exception {
            server.reply(200, "{}");
            PollServiceClient slashed = new PollServiceClient(server.baseUrl() + "//", KEY);

            slashed.getPoll(1);

            assertThat(server.lastRequest().pathAndQuery()).isEqualTo("/polls/1");
        }

        @Test
        void emptySuccessBody_returnsJsonNull() throws Exception {
            server.reply(200, "");

            assertThat(client.getPoll(1).isNull()).isTrue();
        }
    }

    @Nested
    class Errors {

        @Test
        void errorStatus_usesServiceMessage() {
            server.reply(401, "{\"status\":401,\"error\":\"Unauthorized\",\"message\":"
                    + "\"only the client program that created the poll may delete it\"}");

            assertThatThrownBy(() -> client.deletePoll(3))
                    .isInstanceOfSatisfying(ServiceException.class, e -> {
                        assertThat(e.status()).isEqualTo(401);
                        assertThat(e.describe()).isEqualTo(
                                "401: only the client program that created the poll may delete it");
                    });
        }

        @Test
        void errorWithoutMessage_fallsBackToErrorField() {
            server.reply(404, "{\"status\":404,\"error\":\"Not Found\",\"message\":\"\"}");

            assertThatThrownBy(() -> client.getPoll(9))
                    .isInstanceOfSatisfying(ServiceException.class,
                            e -> assertThat(e.describe()).isEqualTo("404: Not Found"));
        }

        @Test
        void errorWithNonJsonBody_usesRawBody() {
            server.reply(502, "Bad Gateway from proxy");

            assertThatThrownBy(() -> client.getPoll(9))
                    .isInstanceOfSatisfying(ServiceException.class,
                            e -> assertThat(e.describe()).isEqualTo("502: Bad Gateway from proxy"));
        }

        @Test
        void errorWithEmptyBody_saysRequestFailed() {
            server.reply(503, "");

            assertThatThrownBy(() -> client.getPoll(9))
                    .isInstanceOfSatisfying(ServiceException.class,
                            e -> assertThat(e.describe()).isEqualTo("503: request failed"));
        }

        @Test
        void unreachableService_reportsNoResponse() {
            server.close();

            assertThatThrownBy(() -> client.getPoll(1))
                    .isInstanceOfSatisfying(ServiceException.class, e -> {
                        assertThat(e.status()).isEqualTo(ServiceException.NO_RESPONSE);
                        assertThat(e.describe()).startsWith("could not reach the poll service at "
                                + server.baseUrl());
                    });
        }
    }
}
