package com.lecoders.poll.poll;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.lecoders.poll.Poll;
import com.lecoders.poll.PollRepository;
import com.lecoders.poll.support.RepositoryTest;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.test.annotation.DirtiesContext;

// Runs against a real (in-memory H2) database since iteration 2 persistent storage;
// converted by Claude (Anthropic), reviewed by Aliasgar Sakarwala (as8199).
// Test level: Class test of PollRepository on an in-memory database: sequences of save, findById
// and deleteById on shared stored polls. Label AI-generated with Claude Code (Opus 5.5); reviewed
// and tested by Gabriel Mieses.
@RepositoryTest
@Import(PollRepository.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class PollRepositoryTest {

    @Autowired
    private PollRepository polls;

    private static Poll newPoll(String question) {
        return new Poll(null, question, List.of("A", "B"), "key", "borda");
    }

    // AI-generated with Claude Code (Opus 5.5); reviewed and tested by Gabriel Mieses.
    @Test
    void save_newPoll_assignsIdAndKeepsFields() {
        Poll saved = polls.save(newPoll("Q?"));

        assertThat(saved.id()).isEqualTo(1L);
        assertThat(saved.question()).isEqualTo("Q?");
        assertThat(saved.options()).containsExactly("A", "B");
        assertThat(saved.apiKey()).isEqualTo("key");
        assertThat(saved.countingMethod()).isEqualTo("borda");
    }

    @Test
    void save_assignsIncreasingIds() {
        Poll first = polls.save(newPoll("First?"));
        Poll second = polls.save(newPoll("Second?"));

        assertThat(second.id()).isGreaterThan(first.id());
    }

    @Test
    void save_pollWithId_keepsThatId() {
        Poll saved = polls.save(newPoll("Q?"));

        Poll updated = polls.save(new Poll(saved.id(), "Changed?", List.of("C", "D", "E"),
                "key", "plurality"));

        assertThat(updated.id()).isEqualTo(saved.id());
        assertThat(polls.findById(saved.id())).contains(updated);
        assertThat(updated.options()).containsExactly("C", "D", "E");
    }

    // AI-generated with Claude (Anthropic); reviewed by Aliasgar Sakarwala (as8199).
    @Test
    void save_unknownId_isRejected() {
        assertThatThrownBy(() -> polls.save(new Poll(42L, "Q?", List.of("A", "B"), "key",
                "borda"))).isInstanceOf(IllegalArgumentException.class);
    }

    // AI-generated with Claude (Anthropic); reviewed by Aliasgar Sakarwala (as8199).
    @Test
    void save_keepsOptionOrderForFiftyOptions() {
        List<String> options = IntStream.range(0, 50)
                .mapToObj(i -> "option " + (49 - i)).toList();

        Poll saved = polls.save(new Poll(null, "Q?", options, "key", "borda"));

        assertThat(polls.findById(saved.id()).orElseThrow().options())
                .containsExactlyElementsOf(options);
    }

    // AI-generated with Claude Code (Opus 5.5); reviewed and tested by Jason Dixon.
    @Test
    void deleteById_existingPoll_removesItAndReturnsTrue() {
        Poll saved = polls.save(newPoll("Q?"));

        assertThat(polls.deleteById(saved.id())).isTrue();
        assertThat(polls.findById(saved.id())).isEmpty();
    }

    @Test
    void deleteById_unknownPoll_returnsFalse() {
        assertThat(polls.deleteById(99L)).isFalse();
    }

    @Test
    void deleteById_leavesOtherPollsInPlace() {
        Poll kept = polls.save(newPoll("Kept?"));
        Poll deleted = polls.save(newPoll("Deleted?"));

        polls.deleteById(deleted.id());

        assertThat(polls.findById(kept.id())).isPresent();
    }
}
