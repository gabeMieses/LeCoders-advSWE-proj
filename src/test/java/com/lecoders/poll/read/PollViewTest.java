package com.lecoders.poll.read;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.lecoders.poll.Poll;
import com.lecoders.poll.PollView;
import com.lecoders.poll.PollView.OptionView;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

// Test level: Unit test of PollView; no Spring, no storage. Label AI-generated with Claude Code
// (Opus 5.5); reviewed and tested by Gabriel Mieses.
/**
 * Unit tests for {@link PollView#of}: how a stored poll is turned into the
 * {@code GET /polls/{pollId}} response for one caller at one moment. Partitions: polls with and
 * without a closing time; the current time before, exactly at and after it; the caller being
 * the owner, another client, or no key; two options (the minimum) and many options.
 *
 * <p>AI-generated with Claude (Anthropic); reviewed by Aliasgar Sakarwala (as8199).
 */
class PollViewTest {

    private static final String OWNER = "owner-key";
    private static final Instant CLOSING = Instant.parse("2026-12-10T18:00:00Z");

    private static Poll poll(List<String> options, Instant closingTime) {
        return new Poll(7L, "Next map?", options, OWNER, "ranked_choice", closingTime);
    }

    @Test
    void copiesIdQuestionAndCountingMethod() {
        PollView view = PollView.of(poll(List.of("Dust", "Nuke"), null), OWNER, CLOSING);

        assertThat(view.pollId()).isEqualTo(7);
        assertThat(view.question()).isEqualTo("Next map?");
        assertThat(view.countingMethod()).isEqualTo("ranked_choice");
    }

    @Test
    void twoOptions_lowerBoundary_areNumberedZeroAndOne() {
        PollView view = PollView.of(poll(List.of("Dust", "Nuke"), null), OWNER, CLOSING);

        assertThat(view.options())
                .containsExactly(new OptionView(0, "Dust"), new OptionView(1, "Nuke"));
    }

    @Test
    void manyOptions_keepTheirCreationOrderAsIds() {
        List<String> labels = List.of("A", "B", "C", "D", "E", "F", "G", "H", "I", "J");
        PollView view = PollView.of(poll(labels, null), OWNER, CLOSING);

        assertThat(view.options()).extracting(OptionView::optionId)
                .containsExactly(0L, 1L, 2L, 3L, 4L, 5L, 6L, 7L, 8L, 9L);
        assertThat(view.options()).extracting(OptionView::text).containsExactlyElementsOf(labels);
    }

    @Test
    void noClosingTime_isNullAndNeverClosed() {
        PollView view = PollView.of(poll(List.of("A", "B"), null), OWNER,
                Instant.parse("2999-01-01T00:00:00Z"));

        assertThat(view.closingTime()).isNull();
        assertThat(view.closed()).isFalse();
    }

    @Test
    void closingTime_isReportedInUtc() {
        PollView view = PollView.of(poll(List.of("A", "B"), CLOSING), OWNER, CLOSING);

        assertThat(view.closingTime()).isEqualTo("2026-12-10T18:00:00Z");
    }

    @Test
    void oneMillisecondBeforeClosing_isOpen() {
        PollView view = PollView.of(poll(List.of("A", "B"), CLOSING), OWNER,
                CLOSING.minusMillis(1));

        assertThat(view.closed()).isFalse();
    }

    @Test
    void exactlyAtClosing_isClosed() {
        assertThat(PollView.of(poll(List.of("A", "B"), CLOSING), OWNER, CLOSING).closed())
                .isTrue();
    }

    @Test
    void oneMillisecondAfterClosing_isClosed() {
        PollView view = PollView.of(poll(List.of("A", "B"), CLOSING), OWNER,
                CLOSING.plusMillis(1));

        assertThat(view.closed()).isTrue();
    }

    @Test
    void creatorsKey_isOwner() {
        assertThat(PollView.of(poll(List.of("A", "B"), null), OWNER, CLOSING).isOwner()).isTrue();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"other-key", "OWNER-KEY", " owner-key"})
    void anyOtherKey_isNotOwner(String callerKey) {
        assertThat(PollView.of(poll(List.of("A", "B"), null), callerKey, CLOSING).isOwner())
                .isFalse();
    }

    @Test
    void options_cannotBeChangedAfterTheViewIsBuilt() {
        List<OptionView> source = new ArrayList<>(List.of(new OptionView(0, "A")));
        PollView view = new PollView(1, "Q?", source, "borda", null, false, true);

        source.add(new OptionView(1, "B"));

        assertThat(view.options()).hasSize(1);
        assertThatThrownBy(() -> view.options().add(new OptionView(2, "C")))
                .isInstanceOf(UnsupportedOperationException.class);
    }
}
