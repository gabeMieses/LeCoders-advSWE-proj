package com.lecoders.poll.ballot;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lecoders.poll.CastBallotRequest;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

// Test level: Unit test of CastBallotRequest parsing; no Spring, no storage. Label AI-generated
// with Claude Code (Opus 5.5); reviewed and tested by Gabriel Mieses.
/**
 * Unit tests for {@link CastBallotRequest#parse}, grouped by input. Every test parses against
 * a three-option poll, so valid option ids are 0, 1 and 2.
 *
 * <p>AI-generated with Claude Code (Opus 5.5); reviewed and tested by JB Diei.
 */
class CastBallotRequestTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final int OPTION_COUNT = 3;

    private static JsonNode json(String text) throws JsonProcessingException {
        return JSON.readTree(text);
    }

    private static CastBallotRequest parse(String text) throws JsonProcessingException {
        return CastBallotRequest.parse(json(text), OPTION_COUNT);
    }

    private static void assertRejected(String text, String messagePart) {
        assertThatThrownBy(() -> parse(text))
                .isInstanceOfSatisfying(ResponseStatusException.class, ex -> {
                    assertThat(ex.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(ex.getReason()).contains(messagePart);
                });
    }

    /** Partitions of the body as a whole: object with known fields, other JSON values. */
    @Nested
    class Body {

        @Test
        void validObject_isParsed() throws Exception {
            CastBallotRequest request = parse(
                    "{\"voter_id\": \"alice\", \"ranked_option_ids\": [2, 0, 1]}");
            assertThat(request.voterId()).isEqualTo("alice");
            assertThat(request.rankedOptionIds()).containsExactly(2, 0, 1);
        }

        @Test
        void ranking_isCopiedAndUnmodifiable() {
            List<Integer> ranking = new ArrayList<>(List.of(1, 0));
            CastBallotRequest request = new CastBallotRequest("alice", ranking);

            ranking.set(0, 2);
            assertThat(request.rankedOptionIds()).containsExactly(1, 0);
            assertThatThrownBy(() -> request.rankedOptionIds().add(2))
                    .isInstanceOf(UnsupportedOperationException.class);
        }

        @Test
        void javaNull_isRejected() {
            assertThatThrownBy(() -> CastBallotRequest.parse(null, OPTION_COUNT))
                    .isInstanceOf(ResponseStatusException.class)
                    .hasMessageContaining("must be a JSON object");
        }

        @ParameterizedTest
        @ValueSource(strings = {"null", "[]", "\"text\"", "5"})
        void nonObjectJson_isRejected(String text) {
            assertRejected(text, "must be a JSON object");
        }

        @ParameterizedTest
        @ValueSource(strings = {
            "{\"voterId\": \"a\", \"rankedOptionIds\": [0]}",
            "{\"voter_id\": \"a\", \"ranked_option_ids\": [0], \"closing_time\": 1}",
            "{\"Voter_ID\": \"a\", \"ranked_option_ids\": [0]}"
        })
        void unknownOrMisnamedField_isRejectedByName(String text) {
            assertRejected(text, "unknown field");
        }
    }

    /** Partitions of voter_id: missing/null, wrong type, blank, padded, length boundary. */
    @Nested
    class VoterId {

        @ParameterizedTest
        @ValueSource(strings = {
            "{\"ranked_option_ids\": [0]}",
            "{\"voter_id\": null, \"ranked_option_ids\": [0]}",
            "{\"voter_id\": \"\", \"ranked_option_ids\": [0]}",
            "{\"voter_id\": \"   \", \"ranked_option_ids\": [0]}"
        })
        void missingNullOrBlank_isRequired(String text) {
            assertRejected(text, "voter_id is required");
        }

        @ParameterizedTest
        @ValueSource(strings = {"123", "true", "[\"a\"]", "{\"id\": \"a\"}"})
        void nonString_isRejected(String value) {
            assertRejected("{\"voter_id\": " + value + ", \"ranked_option_ids\": [0]}",
                    "voter_id must be a string");
        }

        @Test
        void surroundingWhitespace_isTrimmed() throws Exception {
            assertThat(parse("{\"voter_id\": \"  Alice \\t\", \"ranked_option_ids\": [0]}")
                    .voterId()).isEqualTo("Alice");
        }

        @Test
        void caseIsPreserved() throws Exception {
            assertThat(parse("{\"voter_id\": \"Alice\", \"ranked_option_ids\": [0]}")
                    .voterId()).isEqualTo("Alice");
        }

        @Test
        void oneCharacter_lowerBoundary_isAccepted() throws Exception {
            assertThat(parse("{\"voter_id\": \"a\", \"ranked_option_ids\": [0]}").voterId())
                    .isEqualTo("a");
        }

        @Test
        void atMaxLength_isAccepted() throws Exception {
            String id = "v".repeat(CastBallotRequest.MAX_VOTER_ID_LENGTH);
            assertThat(parse("{\"voter_id\": \"" + id + "\", \"ranked_option_ids\": [0]}")
                    .voterId()).hasSize(CastBallotRequest.MAX_VOTER_ID_LENGTH);
        }

        @Test
        void oneOverMaxLength_isRejected() {
            String id = "v".repeat(CastBallotRequest.MAX_VOTER_ID_LENGTH + 1);
            assertRejected("{\"voter_id\": \"" + id + "\", \"ranked_option_ids\": [0]}",
                    "at most " + CastBallotRequest.MAX_VOTER_ID_LENGTH);
        }

        @Test
        void overMaxLengthOnlyBecauseOfPadding_isAccepted() throws Exception {
            String id = " " + "v".repeat(CastBallotRequest.MAX_VOTER_ID_LENGTH) + " ";
            assertThat(parse("{\"voter_id\": \"" + id + "\", \"ranked_option_ids\": [0]}")
                    .voterId()).hasSize(CastBallotRequest.MAX_VOTER_ID_LENGTH);
        }
    }

    /** Partitions of ranked_option_ids as a whole: missing/null, wrong type, length. */
    @Nested
    class Ranking {

        @ParameterizedTest
        @ValueSource(strings = {
            "{\"voter_id\": \"a\"}",
            "{\"voter_id\": \"a\", \"ranked_option_ids\": null}",
            "{\"voter_id\": \"a\", \"ranked_option_ids\": []}"
        })
        void missingNullOrEmpty_needsAnOption(String text) {
            assertRejected(text, "must contain at least one option");
        }

        @ParameterizedTest
        @ValueSource(strings = {"0", "\"0,1\"", "{\"0\": 1}"})
        void nonArray_isRejected(String value) {
            assertRejected("{\"voter_id\": \"a\", \"ranked_option_ids\": " + value + "}",
                    "must be an array");
        }

        @Test
        void singleEntry_lowerBoundary_isAccepted() throws Exception {
            assertThat(parse("{\"voter_id\": \"a\", \"ranked_option_ids\": [1]}")
                    .rankedOptionIds()).containsExactly(1);
        }

        @Test
        void everyOption_upperBoundary_isAccepted() throws Exception {
            assertThat(parse("{\"voter_id\": \"a\", \"ranked_option_ids\": [1, 2, 0]}")
                    .rankedOptionIds()).containsExactly(1, 2, 0);
        }

        @Test
        void moreEntriesThanOptions_isRejectedAsRepeat() {
            assertRejected("{\"voter_id\": \"a\", \"ranked_option_ids\": [0, 1, 2, 0]}",
                    "ranked more than once");
        }
    }

    /** Partitions of each option id: in range, out of range, not a whole number, null. */
    @Nested
    class OptionId {

        @ParameterizedTest
        @ValueSource(ints = {0, 2})
        void atRangeBoundaries_isAccepted(int optionId) throws Exception {
            assertThat(parse("{\"voter_id\": \"a\", \"ranked_option_ids\": [" + optionId + "]}")
                    .rankedOptionIds()).containsExactly(optionId);
        }

        @ParameterizedTest
        @ValueSource(strings = {"-1", "3", "2147483647", "99999999999",
            "123456789012345678901234567890"})
        void outOfRange_isUnknown(String optionId) {
            assertRejected("{\"voter_id\": \"a\", \"ranked_option_ids\": [" + optionId + "]}",
                    "unknown option id " + optionId);
        }

        @ParameterizedTest
        @ValueSource(strings = {"1.9", "1.0", "\"1\"", "true", "[1]"})
        void fractionOrNonNumber_isRejected(String optionId) {
            assertRejected("{\"voter_id\": \"a\", \"ranked_option_ids\": [" + optionId + "]}",
                    "must be a whole number");
        }

        @Test
        void nullEntry_isUnknown() {
            assertRejected("{\"voter_id\": \"a\", \"ranked_option_ids\": [0, null]}",
                    "unknown option id null");
        }

        @Test
        void repeatedEntry_isRejected() {
            assertRejected("{\"voter_id\": \"a\", \"ranked_option_ids\": [1, 0, 1]}",
                    "option id 1 is ranked more than once");
        }
    }
}
