package com.lecoders.poll.postgres;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import com.lecoders.poll.Ballot;
import com.lecoders.poll.BallotRepository;
import com.lecoders.poll.Client;
import com.lecoders.poll.ClientRepository;
import com.lecoders.poll.Poll;
import com.lecoders.poll.PollRepository;
import com.lecoders.poll.storage.BallotEntity;
import com.lecoders.poll.storage.BallotJpaRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

// Test level: External integration: the repositories and JPA mapping → PostgreSQL in Docker
// (Testcontainers). Label AI-generated with Claude Code (Opus 5.5); reviewed and tested by Gabriel
// Mieses.
/**
 * External integration: PostgreSQL via Testcontainers.
 *
 * <p>Runs the real repositories, JPA mapping and Hibernate-generated schema against a real
 * PostgreSQL 16 server that Testcontainers starts in Docker, instead of the in-memory H2 the
 * other tests use. It integrates {@link PollRepository}, {@link BallotRepository} and
 * {@link ClientRepository} with the {@code polls}, {@code poll_options}, {@code ballots},
 * {@code ballot_rankings} and {@code clients} tables, and checks what only the database can
 * guarantee: the order of options and rankings, the unique (poll_id, voter_id) constraint,
 * deletes, sequences and the precision PostgreSQL keeps for closing times.
 *
 * <p>Skipped, not failed, when Docker is not available. CI runners have Docker, so it always
 * runs there.
 *
 * <p>AI-generated with Claude Code (Opus 5.5); reviewed and tested by Gabriel Mieses.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@Testcontainers(disabledWithoutDocker = true)
class PostgresStorageTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    private PollRepository polls;

    @Autowired
    private BallotRepository ballots;

    @Autowired
    private BallotJpaRepository ballotRows;

    @Autowired
    private ClientRepository clients;

    private Poll savePoll(List<String> options) {
        return polls.save(new Poll(null, "Next map?", options, "owner-key", "plurality", null));
    }

    private Optional<Ballot> vote(long pollId, String voter, Integer... ranking) {
        return ballots.saveIfFirstVote(new Ballot(null, pollId, voter, List.of(ranking), "k"));
    }

    @Test
    void reallyRunsOnPostgres() {
        assertThat(POSTGRES.isRunning()).isTrue();
        assertThat(POSTGRES.getJdbcUrl()).startsWith("jdbc:postgresql://");
    }

    @Test
    void pollAndAllFiftyOptionsReadBackInTheirOriginalOrder() {
        // Options in reverse alphabetical order, so a read sorted by text would be caught.
        List<String> options = new ArrayList<>();
        for (int i = 50; i >= 1; i--) {
            options.add(String.format("option %02d", i));
        }
        Poll saved = savePoll(options);
        Poll read = polls.findById(saved.id()).orElseThrow();
        assertThat(read.options()).containsExactlyElementsOf(options);
        assertThat(read.optionIds()).hasSize(50);
        assertThat(read.question()).isEqualTo("Next map?");
        assertThat(read.apiKey()).isEqualTo("owner-key");
        assertThat(read.countingMethod()).isEqualTo("plurality");
        assertThat(read.closingTime()).isNull();
    }

    @Test
    void longestAllowedTextAndNonAsciiTextAreStoredUnchanged() {
        String question = "¿Qué".repeat(125);
        String option = "寿司🍣".repeat(25);
        Poll saved = polls.save(new Poll(null, question, List.of(option, "B"), "owner-key",
                "borda", null));
        Poll read = polls.findById(saved.id()).orElseThrow();
        assertThat(read.question()).hasSize(500).isEqualTo(question);
        assertThat(read.options()).containsExactly(option, "B");
    }

    @Test
    void closingTimeIsKeptToTheMicrosecond() {
        Instant closing = Instant.parse("2030-06-01T18:00:00.123456Z");
        Poll saved = polls.save(new Poll(null, "Q?", List.of("A", "B"), "owner-key",
                "plurality", closing));
        assertThat(polls.findById(saved.id()).orElseThrow().closingTime()).isEqualTo(closing);
    }

    @Test
    void closingTimeFinerThanMicrosecondsIsRoundedByPostgres() {
        // PostgreSQL timestamps hold microseconds. Nanoseconds are not kept, so a client that
        // sends them gets back a closing time up to half a microsecond away.
        Instant closing = Instant.parse("2030-06-01T18:00:00.123456789Z");
        Poll saved = polls.save(new Poll(null, "Q?", List.of("A", "B"), "owner-key",
                "plurality", closing));
        Instant read = polls.findById(saved.id()).orElseThrow().closingTime();
        assertThat(read.getNano() % 1_000).isZero();
        assertThat(ChronoUnit.NANOS.between(closing, read)).isBetween(-500L, 500L);
    }

    @Test
    void rankingIsReadBackInPreferenceOrder() {
        long pollId = savePoll(List.of("A", "B", "C", "D")).id();
        vote(pollId, "full", 3, 0, 2, 1);
        vote(pollId, "partial", 2, 1);
        assertThat(ballots.findByPollId(pollId))
                .extracting(Ballot::voterId, Ballot::rankedOptionIds)
                .containsExactly(
                        tuple("full", List.of(3, 0, 2, 1)),
                        tuple("partial", List.of(2, 1)));
    }

    @Test
    void secondVoteBySameVoterOnSamePollIsRefused() {
        long pollId = savePoll(List.of("A", "B")).id();
        assertThat(vote(pollId, "ana", 0)).isPresent();
        assertThat(vote(pollId, "ana", 1)).isEmpty();
        assertThat(ballots.findByPollId(pollId)).extracting(Ballot::rankedOptionIds)
                .containsExactly(List.of(0));
    }

    @Test
    void uniqueConstraintIsEnforcedByTheDatabaseItself() {
        // Bypasses BallotRepository's own existence check, so only PostgreSQL can refuse it.
        long pollId = savePoll(List.of("A", "B")).id();
        ballotRows.saveAndFlush(new BallotEntity(new Ballot(null, pollId, "ana", List.of(0))));
        assertThatThrownBy(() -> ballotRows.saveAndFlush(
                new BallotEntity(new Ballot(null, pollId, "ana", List.of(1)))))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void sameVoterMayVoteOnDifferentPollsAndVoterIdsAreCaseSensitive() {
        long first = savePoll(List.of("A", "B")).id();
        long second = savePoll(List.of("A", "B")).id();
        assertThat(vote(first, "ana", 0)).isPresent();
        assertThat(vote(second, "ana", 1)).isPresent();
        assertThat(vote(first, "Ana", 1)).isPresent();
        assertThat(ballots.findByPollId(first)).hasSize(2);
    }

    @Test
    void manySimultaneousVotesBySameVoterStoreExactlyOne() throws Exception {
        long pollId = savePoll(List.of("A", "B")).id();
        int threads = 20;
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            List<Future<Optional<Ballot>>> results = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                Callable<Optional<Ballot>> task = () -> {
                    start.await();
                    return vote(pollId, "racer", 0);
                };
                results.add(pool.submit(task));
            }
            start.countDown();
            int accepted = 0;
            for (Future<Optional<Ballot>> result : results) {
                if (result.get(30, TimeUnit.SECONDS).isPresent()) {
                    accepted++;
                }
            }
            assertThat(accepted).isEqualTo(1);
            assertThat(ballots.findByPollId(pollId)).hasSize(1);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void deletingPollRemovesOnlyItsBallotsAndIdsAreNotReused() {
        long removed = savePoll(List.of("A", "B")).id();
        long kept = savePoll(List.of("A", "B")).id();
        vote(removed, "ana", 0);
        vote(removed, "bo", 1);
        vote(kept, "ana", 1);

        assertThat(polls.deleteById(removed)).isTrue();
        assertThat(ballots.deleteByPollId(removed)).isEqualTo(2);

        assertThat(polls.findById(removed)).isEmpty();
        assertThat(ballots.findByPollId(removed)).isEmpty();
        assertThat(ballots.findByPollId(kept)).extracting(Ballot::voterId).containsExactly("ana");
        assertThat(polls.deleteById(removed)).isFalse();
        assertThat(ballots.deleteByPollId(removed)).isZero();
        assertThat(savePoll(List.of("A", "B")).id()).isGreaterThan(kept);
    }

    @Test
    void registeredClientKeysAreStoredAndLookedUp() {
        Client first = clients.register("simulator");
        Client second = clients.register("simulator");
        assertThat(second.id()).isNotEqualTo(first.id());
        assertThat(second.apiKey()).isNotEqualTo(first.apiKey());
        assertThat(clients.findByApiKey(first.apiKey())).contains(first);
        assertThat(clients.existsByApiKey(second.apiKey())).isTrue();
        assertThat(clients.existsByApiKey("never-issued")).isFalse();
        assertThat(clients.existsByApiKey(null)).isFalse();
        assertThat(clients.findByApiKey(null)).isEmpty();
    }
}
