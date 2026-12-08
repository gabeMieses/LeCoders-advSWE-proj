package com.lecoders.poll.results;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.lecoders.poll.ApiKeyValidator;
import com.lecoders.poll.Ballot;
import com.lecoders.poll.BallotRepository;
import com.lecoders.poll.Poll;
import com.lecoders.poll.PollRepository;
import com.lecoders.poll.support.RepositoryTest;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.web.server.ResponseStatusException;

/**
 * Tests snapshot isolation, stable IDs and fail-closed authentication.
 *
 * <p>AI-generated with OpenAI Codex; integration tested by Haoran (@lek1ma).
 */
// Runs against a real (in-memory H2) database since iteration 2 persistent storage;
// converted by Claude (Anthropic), reviewed by Aliasgar Sakarwala (as8199).
// Test level: Class test of storage and auth invariants: immutable ballot snapshots, per-poll
// isolation, saved option order, an empty key list. Label AI-generated with Claude Code (Opus
// 5.5); reviewed and tested by Gabriel Mieses.
@RepositoryTest
@Import({PollRepository.class, BallotRepository.class})
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class StorageAndAuthTest {
    @Autowired
    private BallotRepository ballots;

    @Autowired
    private PollRepository repository;

    @Test
    void ballotsAreImmutableSnapshotsAndPollsAreIsolated() {
        RepositoryRankedBallotStore store = new RepositoryRankedBallotStore(ballots);
        List<Integer> input = new ArrayList<>(List.of(0, 1));
        assertThat(store.findRankings(1)).isEmpty();
        ballots.saveIfFirstVote(new Ballot(null, 1, "v1", input));
        final List<List<Long>> snapshot = store.findRankings(1);
        input.clear();
        ballots.saveIfFirstVote(new Ballot(null, 1, "v2", List.of(1)));
        ballots.saveIfFirstVote(new Ballot(null, 2, "v1", List.of(0)));
        assertThat(snapshot).containsExactly(List.of(0L, 1L));
        assertThat(store.findRankings(1)).hasSize(2);
        assertThatThrownBy(() -> snapshot.add(List.of(1L)))
                .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> snapshot.get(0).add(3L))
                .isInstanceOf(UnsupportedOperationException.class);
        assertThat(store.findRankings(2)).hasSize(1);
    }

    @Test
    void pollOptionOrderCannotBeChangedByCaller() {
        List<String> labels = new ArrayList<>(List.of("A", "B"));
        Poll poll = repository.save(new Poll(null, "Question", labels, "key", "borda"));
        labels.clear();
        assertThat(poll.optionIds()).containsExactly(0L, 1L);
        assertThat(poll.options()).containsExactly("A", "B");
        assertThat(repository.save(poll).id()).isEqualTo(poll.id());
        assertThat(repository.findById(poll.id())).contains(poll);
    }

    @Test
    void noConfiguredKeysMeansNoAccess() {
        ApiKeyValidator empty = new ApiKeyValidator("");
        assertThatThrownBy(() -> empty.requireValid("anything"))
                .isInstanceOf(ResponseStatusException.class);
        ApiKeyValidator configured = new ApiKeyValidator(" first, second, ,first ");
        configured.requireValid("first");
        configured.requireValid("second");
        for (String key : new String[] {null, "", " first", "wrong"}) {
            assertThatThrownBy(() -> configured.requireValid(key))
                    .isInstanceOf(ResponseStatusException.class);
        }
    }
}
