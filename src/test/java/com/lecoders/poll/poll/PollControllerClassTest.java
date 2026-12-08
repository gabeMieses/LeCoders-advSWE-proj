package com.lecoders.poll.poll;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lecoders.poll.ApiKeyValidator;
import com.lecoders.poll.Ballot;
import com.lecoders.poll.BallotRepository;
import com.lecoders.poll.ClientRepository;
import com.lecoders.poll.PollController;
import com.lecoders.poll.PollRepository;
import com.lecoders.poll.PollView;
import com.lecoders.poll.support.MockApiKeys;
import com.lecoders.poll.support.MutableClock;
import com.lecoders.poll.support.RepositoryTest;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.web.server.ResponseStatusException;

// Test level: Class test of PollController: sequences of its four endpoint methods on the real
// repositories. Label AI-generated with Claude Code (Opus 5.5); reviewed and tested by Gabriel
// Mieses.
/**
 * Class test of {@link PollController}: calls its four endpoint methods directly, in sequence,
 * and checks how each call changes what the later calls see. The controller is built by hand
 * around the real {@link PollRepository} and {@link BallotRepository} on an in-memory
 * database, the real {@link ApiKeyValidator}, and a {@link MutableClock}, so the shared state
 * is the real stored polls and ballots and nothing is mocked except time.
 *
 * <p>Test level: class test (no HTTP layer; see the {@code integration} package for the same
 * behaviour through the whole application).
 *
 * <p>AI-generated with Claude Code (Opus 5.5); reviewed and tested by Gabriel Mieses.
 */
@RepositoryTest
@Import({PollRepository.class, BallotRepository.class, ClientRepository.class,
        ApiKeyValidator.class})
// A fresh database for the next test class, which may expect poll 1 to have no ballots.
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class PollControllerClassTest {

    private static final String OWNER = MockApiKeys.CLIENT_A;
    private static final String OTHER = MockApiKeys.CLIENT_B;
    private static final ObjectMapper JSON = new ObjectMapper();

    @Autowired
    private PollRepository polls;

    @Autowired
    private BallotRepository ballots;

    @Autowired
    private ApiKeyValidator apiKeys;

    private MutableClock clock;
    private PollController controller;

    /** One controller call, which may throw. */
    @FunctionalInterface
    private interface ThrowingCall {
        void run() throws Exception;
    }

    @BeforeEach
    void buildController() {
        clock = new MutableClock();
        controller = new PollController(polls, ballots, apiKeys, clock);
    }

    private static JsonNode json(String body) throws Exception {
        return JSON.readTree(body);
    }

    private long create(String closingTime) throws Exception {
        String closing = closingTime == null ? "" : ", \"closing_time\": \"" + closingTime + "\"";
        Map<String, Object> created = controller.createPoll(OWNER, json(
                "{\"question\": \"Next map?\", \"options\": [\"Dust\", \"Inferno\", \"Nuke\"],"
                        + " \"counting_method\": \"plurality\"" + closing + "}"));
        return (Long) created.get("poll_id");
    }

    private Map<String, Object> vote(String key, long pollId, String voter, String ranking)
            throws Exception {
        return controller.castBallot(key, pollId, json(
                "{\"voter_id\": \"" + voter + "\", \"ranked_option_ids\": " + ranking + "}"));
    }

    private static int status(ResponseStatusException e) {
        return e.getStatusCode().value();
    }

    @Test
    void createReadVoteAndDeleteShareTheSameStoredPoll() throws Exception {
        long pollId = create(null);

        PollView asOwner = controller.readPoll(OWNER, pollId);
        assertThat(asOwner.question()).isEqualTo("Next map?");
        assertThat(asOwner.options()).extracting(PollView.OptionView::text)
                .containsExactly("Dust", "Inferno", "Nuke");
        assertThat(asOwner.isOwner()).isTrue();
        assertThat(controller.readPoll(OTHER, pollId).isOwner()).isFalse();

        vote(OTHER, pollId, "ana", "[2, 0]");
        vote(OWNER, pollId, "bo", "[1]");
        assertThat(ballots.findByPollId(pollId)).extracting(Ballot::voterId)
                .containsExactly("ana", "bo");

        assertThatThrownBy(() -> controller.deletePoll(OTHER, pollId))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(status(e)).isEqualTo(401));
        assertThat(polls.findById(pollId)).isPresent();

        assertThat(controller.deletePoll(OWNER, pollId))
                .containsEntry("poll_id", pollId).containsEntry("ballots_deleted", 2);

        // Every later call sees the poll as gone.
        for (ThrowingCall call : new ThrowingCall[] {
                () -> controller.readPoll(OWNER, pollId),
                () -> vote(OWNER, pollId, "cy", "[0]"),
                () -> controller.deletePoll(OWNER, pollId)}) {
            assertThatThrownBy(call::run).isInstanceOfSatisfying(ResponseStatusException.class,
                    e -> assertThat(status(e)).isEqualTo(404));
        }
        assertThat(ballots.findByPollId(pollId)).isEmpty();
    }

    @Test
    void secondVoteIsRefusedButRejectedBallotDoesNotUseUpTheVote() throws Exception {
        long pollId = create(null);
        assertThatThrownBy(() -> vote(OTHER, pollId, "ana", "[7]"))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
        assertThat(ballots.findByPollId(pollId)).isEmpty();

        assertThat(vote(OTHER, pollId, "ana", "[0]")).containsKey("ballot_id");
        assertThatThrownBy(() -> vote(OTHER, pollId, "ana", "[1]"))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getReason()).contains("already voted"));
        assertThat(ballots.findByPollId(pollId)).hasSize(1);
    }

    @Test
    void pollsKeepSeparateBallotsAndDeletingOneLeavesTheOther() throws Exception {
        long first = create(null);
        long second = create(null);
        assertThat(second).isGreaterThan(first);
        vote(OTHER, first, "ana", "[0]");
        vote(OTHER, second, "ana", "[1]");

        controller.deletePoll(OWNER, first);

        assertThat(controller.readPoll(OTHER, second).question()).isEqualTo("Next map?");
        assertThat(ballots.findByPollId(second)).extracting(Ballot::rankedOptionIds)
                .containsExactly(List.of(1));
    }

    @Test
    void closingTimeChangesWhatLaterCallsAllow() throws Exception {
        long pollId = create(MutableClock.START.plusSeconds(60).toString());
        assertThat(controller.readPoll(OTHER, pollId).closed()).isFalse();
        vote(OTHER, pollId, "early", "[0]");

        clock.advance(Duration.ofSeconds(60));

        assertThat(controller.readPoll(OTHER, pollId).closed()).isTrue();
        assertThatThrownBy(() -> vote(OTHER, pollId, "late", "[1]"))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getReason()).contains("closed at"));
        assertThat(controller.deletePoll(OWNER, pollId)).containsEntry("ballots_deleted", 1);
    }

    @Test
    void invalidKeyIsRefusedByEveryMethodAndChangesNothing() throws Exception {
        long pollId = create(null);
        for (ThrowingCall call : new ThrowingCall[] {
                () -> controller.createPoll("wrong", json("{}")),
                () -> controller.readPoll("wrong", pollId),
                () -> vote("wrong", pollId, "ana", "[0]"),
                () -> controller.deletePoll("wrong", pollId)}) {
            assertThatThrownBy(call::run).isInstanceOfSatisfying(ResponseStatusException.class,
                    e -> assertThat(status(e)).isEqualTo(401));
        }
        assertThat(polls.findById(pollId)).isPresent();
        assertThat(ballots.findByPollId(pollId)).isEmpty();
    }
}
