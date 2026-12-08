package com.lecoders.poll.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.lecoders.poll.ApiKeyValidator;
import com.lecoders.poll.Ballot;
import com.lecoders.poll.BallotRepository;
import com.lecoders.poll.ClientRepository;
import com.lecoders.poll.Poll;
import com.lecoders.poll.PollApplication;
import com.lecoders.poll.PollRepository;
import com.lecoders.poll.results.ResultsService;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

// Test level: Internal integration: the whole application → repositories → an H2 database file,
// started twice: data survives a restart. Label AI-generated with Claude Code (Opus 5.5); reviewed
// and tested by Gabriel Mieses.
/**
 * Integration test of persistence across a restart: the whole application (without its web
 * server) is started, used, shut down and started again against the <b>same</b> database
 * file, and everything written by the first run must still be there in the second. This is
 * what keeps polls, ballots and client keys alive when the cloud platform restarts or
 * replaces the service.
 *
 * <p>Uses an H2 database file in a temporary folder with the production schema setting
 * ({@code ddl-auto=update}), so the second start must reuse the tables the first one created.
 *
 * <p>AI-generated with Claude (Anthropic); reviewed by Aliasgar Sakarwala (as8199).
 */
class DataSurvivesRestartTest {

    private static final Instant CLOSING = Instant.parse("2030-06-01T18:00:00Z");

    @TempDir
    Path folder;

    private String databaseUrl;

    @BeforeEach
    void chooseDatabaseFile() {
        databaseUrl = "jdbc:h2:file:" + folder.resolve("pollservice").toAbsolutePath();
    }

    /**
     * Starts the application without a web server against the test's database file. The
     * settings are passed as command-line arguments so they win over the test configuration
     * (which would otherwise drop the tables when the application stops).
     */
    private ConfigurableApplicationContext start() {
        return new SpringApplicationBuilder(PollApplication.class)
                .web(WebApplicationType.NONE)
                .run("--spring.datasource.url=" + databaseUrl,
                        "--spring.datasource.generate-unique-name=false",
                        "--spring.jpa.hibernate.ddl-auto=update",
                        "--poll.api-keys=");
    }

    @Test
    void pollsBallotsAndClientKeysSurviveRestart() {
        String key;
        long pollId;
        try (ConfigurableApplicationContext first = start()) {
            key = first.getBean(ClientRepository.class).register("Game Server").apiKey();
            pollId = first.getBean(PollRepository.class).save(new Poll(null, "Next map?",
                    List.of("Dust", "Inferno", "Nuke"), key, "plurality", CLOSING)).id();
            BallotRepository ballots = first.getBean(BallotRepository.class);
            ballots.saveIfFirstVote(new Ballot(null, pollId, "alice", List.of(2, 0), key));
            ballots.saveIfFirstVote(new Ballot(null, pollId, "bob", List.of(2), key));
        }

        try (ConfigurableApplicationContext second = start()) {
            second.getBean(ApiKeyValidator.class).requireValid(key);

            Poll poll = second.getBean(PollRepository.class).findById(pollId).orElseThrow();
            assertThat(poll.question()).isEqualTo("Next map?");
            assertThat(poll.options()).containsExactly("Dust", "Inferno", "Nuke");
            assertThat(poll.apiKey()).isEqualTo(key);
            assertThat(poll.closingTime()).isEqualTo(CLOSING);

            List<Ballot> stored = second.getBean(BallotRepository.class).findByPollId(pollId);
            assertThat(stored).extracting(Ballot::voterId).containsExactly("alice", "bob");
            assertThat(stored.get(0).rankedOptionIds()).containsExactly(2, 0);
            assertThat(stored.get(0).apiKey()).isEqualTo(key);

            assertThat(second.getBean(ResultsService.class).results(pollId, "plurality")
                    .winningOptionId()).isEqualTo(2L);
        }
    }

    @Test
    void oneVoteRuleAndIdsStillHoldAfterRestart() {
        long pollId;
        try (ConfigurableApplicationContext first = start()) {
            pollId = first.getBean(PollRepository.class).save(new Poll(null, "Q?",
                    List.of("A", "B"), "key", "borda")).id();
            first.getBean(BallotRepository.class)
                    .saveIfFirstVote(new Ballot(null, pollId, "alice", List.of(0)));
        }

        try (ConfigurableApplicationContext second = start()) {
            assertThat(second.getBean(BallotRepository.class)
                    .saveIfFirstVote(new Ballot(null, pollId, "alice", List.of(1)))).isEmpty();
            long nextPollId = second.getBean(PollRepository.class).save(new Poll(null, "Q2?",
                    List.of("A", "B"), "key", "borda")).id();
            assertThat(nextPollId).isGreaterThan(pollId);
        }
    }

    @Test
    void deletedPollsStayDeletedAfterRestart() {
        long pollId;
        try (ConfigurableApplicationContext first = start()) {
            PollRepository polls = first.getBean(PollRepository.class);
            pollId = polls.save(new Poll(null, "Q?", List.of("A", "B"), "key", "borda")).id();
            BallotRepository ballots = first.getBean(BallotRepository.class);
            ballots.saveIfFirstVote(new Ballot(null, pollId, "alice", List.of(0)));
            polls.deleteById(pollId);
            ballots.deleteByPollId(pollId);
        }

        try (ConfigurableApplicationContext second = start()) {
            assertThat(second.getBean(PollRepository.class).findById(pollId)).isEmpty();
            assertThat(second.getBean(BallotRepository.class).findByPollId(pollId)).isEmpty();
        }
    }
}
