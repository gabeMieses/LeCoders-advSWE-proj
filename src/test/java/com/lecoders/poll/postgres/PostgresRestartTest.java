package com.lecoders.poll.postgres;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.lecoders.poll.PollApplication;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

// Test level: External integration: the whole service over HTTP → PostgreSQL in Docker
// (Testcontainers), across restarts. Label AI-generated with Claude Code (Opus 5.5); reviewed and
// tested by Gabriel Mieses.
/**
 * External integration: PostgreSQL via Testcontainers.
 *
 * <p>Checks that data survives a restart of the service. The whole application is started,
 * used over real HTTP, stopped, and started again as a new application context against the
 * same PostgreSQL database, which Testcontainers runs in Docker. It integrates every endpoint
 * with the database, using the production schema setting ({@code ddl-auto=update}) so the
 * second start reuses the tables the first one created.
 *
 * <p>Skipped, not failed, when Docker is not available. CI runners have Docker, so it always
 * runs there.
 *
 * <p>AI-generated with Claude Code (Opus 5.5); reviewed and tested by Gabriel Mieses.
 */
@Testcontainers(disabledWithoutDocker = true)
class PostgresRestartTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    /** A running copy of the service and an HTTP client pointed at it. */
    private record Service(ConfigurableApplicationContext context, TestRestTemplate http)
            implements AutoCloseable {

        ResponseEntity<JsonNode> send(HttpMethod method, String path, String key, Object body) {
            HttpHeaders headers = new HttpHeaders();
            if (key != null) {
                headers.set("X-API-Key", key);
            }
            return http.exchange(path, method, new HttpEntity<>(body, headers), JsonNode.class);
        }

        @Override
        public void close() {
            context.close();
        }
    }

    /**
     * Starts the whole service on a random port against the test database, as a deployment
     * would: no pre-configured API keys, and tables kept between starts.
     */
    private static Service start() {
        // Command-line arguments, because they override src/test/resources/application.properties;
        // its create-drop setting would drop every table when the first copy shuts down.
        ConfigurableApplicationContext context = new SpringApplicationBuilder(PollApplication.class)
                .run("--server.port=0",
                        "--poll.api-keys=",
                        "--spring.datasource.url=" + POSTGRES.getJdbcUrl(),
                        "--spring.datasource.username=" + POSTGRES.getUsername(),
                        "--spring.datasource.password=" + POSTGRES.getPassword(),
                        "--spring.jpa.hibernate.ddl-auto=update");
        String port = context.getEnvironment().getProperty("local.server.port");
        return new Service(context,
                new TestRestTemplate(new RestTemplateBuilder().rootUri("http://localhost:" + port)));
    }

    @Test
    void pollsBallotsAndClientKeysSurviveRestarts() {
        String key;
        long pollId;
        try (Service first = start()) {
            key = first.send(HttpMethod.POST, "/clients", null, Map.of("client_name", "sim"))
                    .getBody().get("api_key").asText();
            pollId = first.send(HttpMethod.POST, "/polls", key, Map.of(
                    "question", "Next map?", "options", List.of("Dust", "Inferno", "Nuke"),
                    "counting_method", "ranked_choice",
                    "closing_time", "2099-01-01T00:00:00Z"))
                    .getBody().get("poll_id").asLong();
            assertThat(first.send(HttpMethod.POST, "/polls/" + pollId + "/ballots", key,
                    Map.of("voter_id", "ana", "ranked_option_ids", List.of(2, 0)))
                    .getStatusCode().value()).isEqualTo(201);
            assertThat(first.send(HttpMethod.POST, "/polls/" + pollId + "/ballots", key,
                    Map.of("voter_id", "bo", "ranked_option_ids", List.of(2)))
                    .getStatusCode().value()).isEqualTo(201);
        }

        try (Service second = start()) {
            // The key issued before the restart still authenticates.
            ResponseEntity<JsonNode> poll = second.send(HttpMethod.GET, "/polls/" + pollId,
                    key, null);
            assertThat(poll.getStatusCode().value()).isEqualTo(200);
            assertThat(poll.getBody().get("question").asText()).isEqualTo("Next map?");
            assertThat(poll.getBody().get("options").findValuesAsText("text"))
                    .containsExactly("Dust", "Inferno", "Nuke");
            assertThat(poll.getBody().get("closing_time").asText())
                    .isEqualTo("2099-01-01T00:00:00Z");

            JsonNode results = second.send(HttpMethod.GET,
                    "/polls/" + pollId + "/results?counting_method=ranked_choice", key, null)
                    .getBody();
            assertThat(results.get("total_ballots").asInt()).isEqualTo(2);
            assertThat(results.get("winning_option_id").asInt()).isEqualTo(2);

            // The one-vote rule still holds for ballots cast before the restart.
            assertThat(second.send(HttpMethod.POST, "/polls/" + pollId + "/ballots", key,
                    Map.of("voter_id", "ana", "ranked_option_ids", List.of(1)))
                    .getStatusCode().value()).isEqualTo(400);

            // New polls continue the id sequence rather than reusing old ids.
            long next = second.send(HttpMethod.POST, "/polls", key, Map.of(
                    "question", "Q?", "options", List.of("A", "B"),
                    "counting_method", "borda"))
                    .getBody().get("poll_id").asLong();
            assertThat(next).isGreaterThan(pollId);

            // Only the creating key may delete, and a delete is permanent across restarts.
            assertThat(second.send(HttpMethod.DELETE, "/polls/" + pollId, key, null)
                    .getBody().get("ballots_deleted").asInt()).isEqualTo(2);
        }

        try (Service third = start()) {
            assertThat(third.send(HttpMethod.GET, "/polls/" + pollId, key, null)
                    .getStatusCode().value()).isEqualTo(404);
        }
    }

    @Test
    void keyThatWasNeverIssuedIsRefused() {
        try (Service service = start()) {
            assertThat(service.send(HttpMethod.POST, "/polls", "never-issued", Map.of(
                    "question", "Q?", "options", List.of("A", "B"),
                    "counting_method", "borda"))
                    .getStatusCode().value()).isEqualTo(401);
        }
    }
}
