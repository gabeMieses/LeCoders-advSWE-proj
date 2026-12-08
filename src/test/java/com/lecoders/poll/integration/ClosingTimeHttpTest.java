package com.lecoders.poll.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.lecoders.poll.support.MockApiKeys;
import com.lecoders.poll.support.MutableClock;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;

// Test level: Internal integration: create, cast and results controllers → both repositories →
// database, with the shared clock, over real HTTP: a poll closes and its results become final.
// Label AI-generated with Claude Code (Opus 5.5); reviewed and tested by Gabriel Mieses.
/**
 * Full-stack integration test of a poll's life across its closing time, over real HTTP: create
 * with a closing time, vote while open, see the vote refused once closed, and read final
 * results. Integrates the create, cast and results controllers, both repositories and the
 * shared clock; only the clock is replaced, by a {@link MutableClock}.
 *
 * <p>AI-generated with Claude Code (Opus 5.5); reviewed and tested by Gabriel Mieses.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"poll.api-keys=" + MockApiKeys.CLIENT_A + "," + MockApiKeys.CLIENT_B,
            // As in production, so the error body carries the closed-poll message.
            "server.error.include-message=always"})
@Import(MutableClock.Config.class)
class ClosingTimeHttpTest {

    @Autowired
    private TestRestTemplate http;

    @Autowired
    private MutableClock clock;

    private ResponseEntity<JsonNode> send(HttpMethod method, String path, Object body) {
        HttpHeaders headers = new HttpHeaders();
        headers.set(MockApiKeys.HEADER, MockApiKeys.CLIENT_A);
        return http.exchange(path, method, new HttpEntity<>(body, headers), JsonNode.class);
    }

    private int vote(long pollId, String voter) {
        return send(HttpMethod.POST, "/polls/" + pollId + "/ballots",
                Map.of("voter_id", voter, "ranked_option_ids", List.of(1)))
                .getStatusCode().value();
    }

    @Test
    void pollAcceptsBallotsUntilItClosesThenReportsFinalResults() {
        clock.set(MutableClock.START);
        ResponseEntity<JsonNode> created = send(HttpMethod.POST, "/polls", Map.of(
                "question", "Next map?", "options", List.of("Dust", "Nuke"),
                "counting_method", "plurality", "closing_time", "2026-12-10T12:00:30Z"));
        assertThat(created.getStatusCode().value()).isEqualTo(201);
        assertThat(created.getBody().get("closing_time").asText())
                .isEqualTo("2026-12-10T12:00:30Z");
        long pollId = created.getBody().get("poll_id").asLong();
        String results = "/polls/" + pollId + "/results?counting_method=plurality";

        assertThat(vote(pollId, "v1")).isEqualTo(201);
        JsonNode open = send(HttpMethod.GET, results, null).getBody();
        assertThat(open.get("closed").asBoolean()).isFalse();
        assertThat(open.get("closing_time").asText()).isEqualTo("2026-12-10T12:00:30Z");

        clock.advance(Duration.ofSeconds(30));
        ResponseEntity<JsonNode> late = send(HttpMethod.POST, "/polls/" + pollId + "/ballots",
                Map.of("voter_id", "v2", "ranked_option_ids", List.of(0)));
        assertThat(late.getStatusCode().value()).isEqualTo(400);
        assertThat(late.getBody().get("message").asText()).contains("closed at");

        JsonNode closed = send(HttpMethod.GET, results, null).getBody();
        assertThat(closed.get("closed").asBoolean()).isTrue();
        assertThat(closed.get("total_ballots").asInt()).isEqualTo(1);
        assertThat(closed.get("winning_option_id").asInt()).isEqualTo(1);
    }

    @Test
    void pollWithoutClosingTimeReportsNullAndStaysOpen() {
        clock.set(MutableClock.START);
        long pollId = send(HttpMethod.POST, "/polls", Map.of("question", "Q?",
                "options", List.of("A", "B"), "counting_method", "borda"))
                .getBody().get("poll_id").asLong();
        clock.advance(Duration.ofDays(365));
        assertThat(vote(pollId, "v1")).isEqualTo(201);
        JsonNode result = send(HttpMethod.GET,
                "/polls/" + pollId + "/results?counting_method=borda", null).getBody();
        assertThat(result.get("closing_time").isNull()).isTrue();
        assertThat(result.get("closed").asBoolean()).isFalse();
    }
}
