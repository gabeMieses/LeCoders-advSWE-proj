package com.lecoders.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for {@link CommandLine} parsing.
 *
 * <p>AI-generated with Claude Code (Opus 5.5); reviewed and tested by Jason Dixon.
 */
class CommandLineTest {

    @Test
    void parse_splitsCommandArgumentsAndOptions() throws UsageException {
        CommandLine line = CommandLine.parse("--instance", "alice", "create", "Lunch?",
                "--method=borda", "Tacos", "Pizza");

        assertThat(line.command()).isEqualTo("create");
        assertThat(line.arguments()).containsExactly("Lunch?", "Tacos", "Pizza");
        assertThat(line.option("instance", "x")).isEqualTo("alice");
        assertThat(line.option("method", "x")).isEqualTo("borda");
        assertThat(line.option("closes", "never")).isEqualTo("never");
    }

    @Test
    void parse_noArguments_hasEmptyCommand() throws UsageException {
        CommandLine line = CommandLine.parse();

        assertThat(line.command()).isEmpty();
        assertThat(line.arguments()).isEmpty();
    }

    @Test
    void parse_doubleDash_makesLaterArgumentsPositional() throws UsageException {
        CommandLine line = CommandLine.parse("create", "--", "--weird question?", "A", "B");

        assertThat(line.arguments()).containsExactly("--weird question?", "A", "B");
    }

    @Test
    void parse_optionWithoutValue_isUsageError() {
        assertThatThrownBy(() -> CommandLine.parse("show", "--instance"))
                .isInstanceOf(UsageException.class).hasMessage("option --instance needs a value");
    }

    @Test
    void parse_optionTwice_isUsageError() {
        assertThatThrownBy(() -> CommandLine.parse("--url", "a", "show", "--url=b"))
                .isInstanceOf(UsageException.class).hasMessageContaining("more than once");
    }

    @Test
    void requireOnlyOptions_rejectsUnknownOption() throws UsageException {
        CommandLine line = CommandLine.parse("show", "1", "--colour", "red");

        assertThatThrownBy(() -> line.requireOnlyOptions(Set.of("instance", "url")))
                .isInstanceOf(UsageException.class)
                .hasMessage("unknown option --colour for command 'show'");
    }

    @Test
    void requireArgumentCount_checksBothBounds() throws UsageException {
        CommandLine line = CommandLine.parse("show", "1", "2");

        line.requireArgumentCount(2, 2, "show POLL_ID");
        assertThatThrownBy(() -> line.requireArgumentCount(1, 1, "show POLL_ID"))
                .isInstanceOf(UsageException.class).hasMessage("usage: show POLL_ID");
        assertThatThrownBy(() -> line.requireArgumentCount(3, 5, "x"))
                .isInstanceOf(UsageException.class);
    }
}
