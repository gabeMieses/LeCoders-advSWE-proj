package com.lecoders.poll.poll;

import static org.assertj.core.api.Assertions.assertThat;

import com.lecoders.poll.Poll;
import com.lecoders.poll.PollRepository;
import com.lecoders.poll.support.RepositoryTest;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;

/**
 * Unit tests for {@link Poll#isClosedAt} and for {@link PollRepository} keeping a poll's
 * closing time.
 *
 * <p>Partitions of {@code now} relative to the closing time: no closing time (never closed),
 * before it (open), exactly at it (closed) and after it (closed), with the boundary checked
 * 1 ms either side.
 *
 * <p>AI-generated with Claude Code (Opus 5.5); reviewed and tested by Gabriel Mieses.
 */
// Runs against a real (in-memory H2) database since iteration 2 persistent storage;
// converted by Claude (Anthropic), reviewed by Aliasgar Sakarwala (as8199).
// Test level: Unit test of Poll.isClosedAt, plus PollRepository keeping the closing time. Label
// AI-generated with Claude Code (Opus 5.5); reviewed and tested by Gabriel Mieses.
@RepositoryTest
@Import(PollRepository.class)
class PollClosingTimeTest {

    private static final Instant CLOSE = Instant.parse("2026-12-10T18:00:00Z");

    @Autowired
    private PollRepository polls;

    private static Poll closingAt(Instant closingTime) {
        return new Poll(null, "Q?", List.of("A", "B"), "key", "borda", closingTime);
    }

    @ParameterizedTest(name = "{0} ms from the closing time -> closed: {1}")
    @CsvSource({"-86400000, false", "-1, false", "0, true", "1, true", "86400000, true"})
    void closedFromTheClosingTimeOnwards(long offsetMillis, boolean closed) {
        assertThat(closingAt(CLOSE).isClosedAt(CLOSE.plusMillis(offsetMillis)))
                .isEqualTo(closed);
    }

    @Test
    void pollWithoutClosingTimeNeverCloses() {
        Poll poll = new Poll(null, "Q?", List.of("A", "B"), "key", "borda");
        assertThat(poll.closingTime()).isNull();
        assertThat(poll.isClosedAt(Instant.MIN)).isFalse();
        assertThat(poll.isClosedAt(Instant.MAX)).isFalse();
    }

    @Test
    void saveKeepsClosingTimeWhenAssigningAnId() {
        Poll saved = polls.save(closingAt(CLOSE));
        assertThat(saved.id()).isNotNull();
        assertThat(saved.closingTime()).isEqualTo(CLOSE);
        assertThat(polls.findById(saved.id()).orElseThrow().closingTime()).isEqualTo(CLOSE);
    }

    @Test
    void saveKeepsMissingClosingTime() {
        assertThat(polls.save(closingAt(null)).closingTime()).isNull();
        assertThat(polls.save(closingAt(CLOSE.plus(Duration.ofDays(1)))).closingTime())
                .isEqualTo(CLOSE.plus(Duration.ofDays(1)));
    }
}
