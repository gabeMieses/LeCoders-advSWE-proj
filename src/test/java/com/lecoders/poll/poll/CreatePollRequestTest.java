package com.lecoders.poll.poll;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lecoders.poll.CreatePollRequest;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

// Test level: Unit test of CreatePollRequest parsing; no Spring, no storage. Label AI-generated
// with Claude Code (Opus 5.5); reviewed and tested by Gabriel Mieses.
/**
 * Unit tests for {@link CreatePollRequest#parse}, grouped by input. Each test changes one
 * field of an otherwise valid body, so a failure points at that field's partition.
 *
 * <p>AI-generated with Claude Code (Opus 5.5); reviewed and tested by JB Diei.
 */
class CreatePollRequestTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    private static final String QUESTION = "\"Next map?\"";
    private static final String OPTIONS = "[\"Dust\", \"Nuke\"]";
    private static final String METHOD = "\"borda\"";

    /** Builds a body from raw JSON values; a null value leaves that field out. */
    private static String body(String question, String options, String method,
            String closingTime) {
        List<String> fields = new ArrayList<>();
        if (question != null) {
            fields.add("\"question\": " + question);
        }
        if (options != null) {
            fields.add("\"options\": " + options);
        }
        if (method != null) {
            fields.add("\"counting_method\": " + method);
        }
        if (closingTime != null) {
            fields.add("\"closing_time\": " + closingTime);
        }
        return "{" + String.join(", ", fields) + "}";
    }

    private static CreatePollRequest parse(String text) throws JsonProcessingException {
        return CreatePollRequest.parse(JSON.readTree(text));
    }

    private static void assertRejected(String text, String messagePart) {
        assertThatThrownBy(() -> parse(text))
                .isInstanceOfSatisfying(ResponseStatusException.class, ex -> {
                    assertThat(ex.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(ex.getReason()).contains(messagePart);
                });
    }

    /** A JSON array of {@code count} distinct option labels. */
    private static String optionsOfCount(int count) {
        return IntStream.range(0, count).mapToObj(i -> "\"Option " + i + "\"")
                .collect(Collectors.joining(", ", "[", "]"));
    }

    private static String quoted(String text) {
        return "\"" + text + "\"";
    }

    /** Partitions of the body as a whole: object with known fields, other JSON values. */
    @Nested
    class Body {

        @Test
        void validObject_isParsed() throws Exception {
            CreatePollRequest request = parse(body(QUESTION, OPTIONS, METHOD, null));
            assertThat(request.question()).isEqualTo("Next map?");
            assertThat(request.options()).containsExactly("Dust", "Nuke");
            assertThat(request.countingMethod()).isEqualTo("borda");
            assertThat(request.closingTime()).isNull();
        }

        @Test
        void javaNull_isRejected() {
            assertThatThrownBy(() -> CreatePollRequest.parse(null))
                    .isInstanceOf(ResponseStatusException.class)
                    .hasMessageContaining("must be a JSON object");
        }

        @ParameterizedTest
        @ValueSource(strings = {"null", "[]", "\"text\"", "5"})
        void nonObjectJson_isRejected(String text) {
            assertRejected(text, "must be a JSON object");
        }

        @ParameterizedTest
        @ValueSource(strings = {"countingMethod", "Question", "closingTime", "extra"})
        void unknownOrMisnamedField_isRejectedByName(String field) {
            String text = body(QUESTION, OPTIONS, METHOD, null)
                    .replace("}", ", \"" + field + "\": 1}");
            assertRejected(text, "unknown field '" + field + "'");
        }

        @Test
        void options_areCopiedAndUnmodifiable() {
            List<String> options = new ArrayList<>(List.of("A", "B"));
            CreatePollRequest request = new CreatePollRequest("Q?", options, "borda", null);

            options.set(0, "Z");
            assertThat(request.options()).containsExactly("A", "B");
            assertThatThrownBy(() -> request.options().add("C"))
                    .isInstanceOf(UnsupportedOperationException.class);
        }
    }

    /** Partitions of question: missing/null, wrong type, blank, padded, length boundary. */
    @Nested
    class Question {

        @ParameterizedTest
        @ValueSource(strings = {"null", "\"\"", "\"   \""})
        void nullOrBlank_isRequired(String question) {
            assertRejected(body(question, OPTIONS, METHOD, null), "question is required");
        }

        @Test
        void missing_isRequired() {
            assertRejected(body(null, OPTIONS, METHOD, null), "question is required");
        }

        @ParameterizedTest
        @ValueSource(strings = {"123", "true", "[\"Q\"]", "{\"text\": \"Q\"}"})
        void nonString_isRejected(String question) {
            assertRejected(body(question, OPTIONS, METHOD, null), "question must be a string");
        }

        @Test
        void surroundingWhitespace_isTrimmed() throws Exception {
            assertThat(parse(body("\"  Next map? \\t\"", OPTIONS, METHOD, null)).question())
                    .isEqualTo("Next map?");
        }

        @Test
        void oneCharacter_lowerBoundary_isAccepted() throws Exception {
            assertThat(parse(body("\"Q\"", OPTIONS, METHOD, null)).question()).isEqualTo("Q");
        }

        @Test
        void atMaxLength_isAccepted() throws Exception {
            String question = "q".repeat(CreatePollRequest.MAX_QUESTION_LENGTH);
            assertThat(parse(body(quoted(question), OPTIONS, METHOD, null)).question())
                    .hasSize(CreatePollRequest.MAX_QUESTION_LENGTH);
        }

        @Test
        void oneOverMaxLength_isRejected() {
            String question = "q".repeat(CreatePollRequest.MAX_QUESTION_LENGTH + 1);
            assertRejected(body(quoted(question), OPTIONS, METHOD, null),
                    "question must be at most " + CreatePollRequest.MAX_QUESTION_LENGTH);
        }
    }

    /** Partitions of options as a whole: missing/null, wrong type, count boundaries. */
    @Nested
    class Options {

        @Test
        void jsonNull_isRequired() {
            assertRejected(body(QUESTION, "null", METHOD, null), "options is required");
        }

        @Test
        void missing_isRequired() {
            assertRejected(body(QUESTION, null, METHOD, null), "options is required");
        }

        @ParameterizedTest
        @ValueSource(strings = {"\"Dust,Nuke\"", "2", "{\"0\": \"Dust\"}"})
        void nonArray_isRejected(String options) {
            assertRejected(body(QUESTION, options, METHOD, null), "must be an array");
        }

        @ParameterizedTest
        @ValueSource(ints = {0, 1})
        void belowMinimumCount_isRejected(int count) {
            assertRejected(body(QUESTION, optionsOfCount(count), METHOD, null),
                    "between 2 and 50 entries, got " + count);
        }

        @ParameterizedTest
        @ValueSource(ints = {2, 3, 50})
        void withinCountBoundaries_isAccepted(int count) throws Exception {
            assertThat(parse(body(QUESTION, optionsOfCount(count), METHOD, null)).options())
                    .hasSize(count);
        }

        @Test
        void oneOverMaximumCount_isRejected() {
            assertRejected(body(QUESTION, optionsOfCount(51), METHOD, null),
                    "between 2 and 50 entries, got 51");
        }

        @Test
        void order_isKept() throws Exception {
            assertThat(parse(body(QUESTION, "[\"C\", \"A\", \"B\"]", METHOD, null)).options())
                    .containsExactly("C", "A", "B");
        }
    }

    /** Partitions of each option: wrong type, blank, padded, length boundary, duplicates. */
    @Nested
    class Option {

        @ParameterizedTest
        @ValueSource(strings = {"null", "1", "true", "[\"A\"]"})
        void nonString_isRejectedWithPosition(String entry) {
            assertRejected(body(QUESTION, "[\"Dust\", " + entry + "]", METHOD, null),
                    "option at position 1 must be a string");
        }

        @ParameterizedTest
        @ValueSource(strings = {"\"\"", "\"   \""})
        void blank_isRejectedWithPosition(String entry) {
            assertRejected(body(QUESTION, "[" + entry + ", \"Nuke\"]", METHOD, null),
                    "option at position 0 must not be blank");
        }

        @Test
        void surroundingWhitespace_isTrimmed() throws Exception {
            assertThat(parse(body(QUESTION, "[\" Dust \", \"Nuke\\t\"]", METHOD, null))
                    .options()).containsExactly("Dust", "Nuke");
        }

        @Test
        void oneCharacter_lowerBoundary_isAccepted() throws Exception {
            assertThat(parse(body(QUESTION, "[\"A\", \"B\"]", METHOD, null)).options())
                    .containsExactly("A", "B");
        }

        @Test
        void atMaxLength_isAccepted() throws Exception {
            String option = "o".repeat(CreatePollRequest.MAX_OPTION_LENGTH);
            assertThat(parse(body(QUESTION, "[" + quoted(option) + ", \"B\"]", METHOD, null))
                    .options().get(0)).hasSize(CreatePollRequest.MAX_OPTION_LENGTH);
        }

        @Test
        void oneOverMaxLength_isRejected() {
            String option = "o".repeat(CreatePollRequest.MAX_OPTION_LENGTH + 1);
            assertRejected(body(QUESTION, "[\"A\", " + quoted(option) + "]", METHOD, null),
                    "option at position 1 must be at most "
                            + CreatePollRequest.MAX_OPTION_LENGTH);
        }

        @ParameterizedTest
        @ValueSource(strings = {
            "[\"Tacos\", \"Tacos\"]",
            "[\"Tacos\", \"Tacos \"]",
            "[\"Tacos\", \"tacos\"]",
            "[\"Tacos\", \"Pizza\", \" TACOS\"]"
        })
        void duplicateIgnoringSpacesAndCase_isRejected(String options) {
            assertRejected(body(QUESTION, options, METHOD, null), "is listed more than once");
        }
    }

    /** Partitions of counting_method: each supported value, missing/null, anything else. */
    @Nested
    class CountingMethod {

        @ParameterizedTest
        @ValueSource(strings = {"plurality", "ranked_choice", "borda"})
        void supportedMethod_isAccepted(String method) throws Exception {
            assertThat(parse(body(QUESTION, OPTIONS, quoted(method), null)).countingMethod())
                    .isEqualTo(method);
        }

        @Test
        void missing_isRequired() {
            assertRejected(body(QUESTION, OPTIONS, null, null), "counting_method is required");
        }

        @Test
        void jsonNull_isRequired() {
            assertRejected(body(QUESTION, OPTIONS, "null", null),
                    "counting_method is required");
        }

        @ParameterizedTest
        @ValueSource(strings = {"\"\"", "\"approval\"", "\"Plurality\"", "\"BORDA\"",
            "\" borda\"", "\"ranked-choice\"", "1", "true"})
        void unsupportedOrWrongType_isRejected(String method) {
            assertRejected(body(QUESTION, OPTIONS, method, null),
                    "counting_method must be one of [plurality, ranked_choice, borda]");
        }
    }

    /** Partitions of closing_time's shape; its value is checked by the controller. */
    @Nested
    class ClosingTime {

        @Test
        void missing_meansNeverCloses() throws Exception {
            assertThat(parse(body(QUESTION, OPTIONS, METHOD, null)).closingTime()).isNull();
        }

        @Test
        void jsonNull_meansNeverCloses() throws Exception {
            assertThat(parse(body(QUESTION, OPTIONS, METHOD, "null")).closingTime()).isNull();
        }

        @Test
        void string_isPassedOnUnchanged() throws Exception {
            assertThat(parse(body(QUESTION, OPTIONS, METHOD, "\"2026-12-10T18:00:00Z\""))
                    .closingTime()).isEqualTo("2026-12-10T18:00:00Z");
        }

        @ParameterizedTest
        @ValueSource(strings = {"5", "true", "[\"2026-12-10T18:00:00Z\"]",
            "{\"at\": \"2026-12-10T18:00:00Z\"}"})
        void nonString_isRejectedAsInvalidTimestamp(String closingTime) {
            assertRejected(body(QUESTION, OPTIONS, METHOD, closingTime), "ISO-8601");
        }
    }
}
