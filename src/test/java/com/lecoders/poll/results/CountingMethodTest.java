package com.lecoders.poll.results;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

// Test level: Unit test of CountingMethod parsing. Label AI-generated with Claude Code (Opus 5.5);
// reviewed and tested by Gabriel Mieses.
/**
 * Wire-value partitions for Issue #46.
 *
 * <p>AI-generated with OpenAI Codex; reviewed and tested by Haoran Guo.
 */
class CountingMethodTest {
    @ParameterizedTest
    @CsvSource({"plurality, PLURALITY", "ranked_choice, RANKED_CHOICE", "borda, BORDA"})
    void parsesExactWireValues(String wire, CountingMethod expected) {
        assertThat(CountingMethod.parse(wire)).isEqualTo(expected);
        assertThat(expected.wireName()).isEqualTo(wire);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"PLURALITY", "Ranked_choice", "Borda", "approval", " ",
        " plurality", "plurality ", "ranked-choice"})
    void rejectsMissingEmptyCaseWhitespaceAndUnknownValues(String value) {
        assertThatIllegalArgumentException().isThrownBy(() -> CountingMethod.parse(value))
                .withMessage("Unsupported counting_method");
    }
}
