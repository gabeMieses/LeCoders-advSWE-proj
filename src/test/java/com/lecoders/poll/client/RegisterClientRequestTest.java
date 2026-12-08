package com.lecoders.poll.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lecoders.poll.RegisterClientRequest;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

// Test level: Unit test of RegisterClientRequest parsing; no Spring, no storage. Label AI-
// generated with Claude Code (Opus 5.5); reviewed and tested by Gabriel Mieses.
/**
 * Unit tests for {@link RegisterClientRequest#parse}, grouped by input: the body as a whole,
 * then {@code client_name}. Covers valid and invalid partitions and the length boundaries
 * (0, 1, 100 and 101 characters after trimming).
 *
 * <p>AI-generated with Claude (Anthropic); reviewed by Aliasgar Sakarwala (as8199).
 */
class RegisterClientRequestTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    private static RegisterClientRequest parse(String text) throws JsonProcessingException {
        return RegisterClientRequest.parse(JSON.readTree(text));
    }

    private static void assertRejected(String text, String messagePart) {
        assertThatThrownBy(() -> parse(text))
                .isInstanceOfSatisfying(ResponseStatusException.class, ex -> {
                    assertThat(ex.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(ex.getReason()).contains(messagePart);
                });
    }

    private static String nameOfLength(int length) {
        return "n".repeat(length);
    }

    @Nested
    class Body {

        @Test
        void javaNull_isRejected() {
            assertThatThrownBy(() -> RegisterClientRequest.parse((JsonNode) null))
                    .isInstanceOf(ResponseStatusException.class)
                    .hasMessageContaining("JSON object");
        }

        @ParameterizedTest
        @ValueSource(strings = {
            "null",
            "[]",
            "[\"Game Server\"]",
            "\"Game Server\"",
            "42",
            "true"
        })
        void nonObjectJson_isRejected(String body) {
            assertRejected(body, "must be a JSON object");
        }

        @Test
        void emptyObject_isMissingTheName() {
            assertRejected("{}", "client_name is required");
        }

        @ParameterizedTest
        @ValueSource(strings = {
            "{\"clientName\": \"a\"}",
            "{\"name\": \"a\"}",
            "{\"client_name\": \"a\", \"extra\": 1}"
        })
        void unknownField_isRejected(String body) {
            assertRejected(body, "unknown field");
        }
    }

    @Nested
    class ClientName {

        @Test
        void normalName_isAccepted() throws JsonProcessingException {
            assertThat(parse("{\"client_name\": \"Election Simulator\"}").clientName())
                    .isEqualTo("Election Simulator");
        }

        @Test
        void surroundingWhitespace_isTrimmed() throws JsonProcessingException {
            assertThat(parse("{\"client_name\": \"  Game Server \\t\"}").clientName())
                    .isEqualTo("Game Server");
        }

        @Test
        void innerWhitespaceAndCase_arePreserved() throws JsonProcessingException {
            assertThat(parse("{\"client_name\": \"Map  Vote BOT\"}").clientName())
                    .isEqualTo("Map  Vote BOT");
        }

        @Test
        void nonAsciiName_isAccepted() throws JsonProcessingException {
            assertThat(parse("{\"client_name\": \"Élection 投票\"}").clientName())
                    .isEqualTo("Élection 投票");
        }

        @Test
        void oneCharacter_lowerBoundary_isAccepted() throws JsonProcessingException {
            assertThat(parse("{\"client_name\": \"a\"}").clientName()).isEqualTo("a");
        }

        @Test
        void maxLength_upperBoundary_isAccepted() throws JsonProcessingException {
            String name = nameOfLength(RegisterClientRequest.MAX_NAME_LENGTH);
            assertThat(parse("{\"client_name\": \"" + name + "\"}").clientName())
                    .isEqualTo(name);
        }

        @Test
        void oneOverMaxLength_isRejected() {
            String name = nameOfLength(RegisterClientRequest.MAX_NAME_LENGTH + 1);
            assertRejected("{\"client_name\": \"" + name + "\"}", "at most 100 characters");
        }

        @Test
        void overMaxLengthOnlyBecauseOfPadding_isAccepted() throws JsonProcessingException {
            String name = nameOfLength(RegisterClientRequest.MAX_NAME_LENGTH);
            assertThat(parse("{\"client_name\": \"   " + name + "   \"}").clientName())
                    .isEqualTo(name);
        }

        @ParameterizedTest
        @ValueSource(strings = {
            "{\"client_name\": null}",
            "{\"client_name\": \"\"}",
            "{\"client_name\": \"   \"}",
            "{\"client_name\": \"\\t\\n\"}"
        })
        void nullEmptyOrBlank_isRequired(String body) {
            assertRejected(body, "client_name is required");
        }

        @ParameterizedTest
        @ValueSource(strings = {
            "{\"client_name\": 42}",
            "{\"client_name\": true}",
            "{\"client_name\": [\"a\"]}",
            "{\"client_name\": {\"a\": 1}}",
            "{\"client_name\": 1.5}"
        })
        void nonString_isRejected(String body) {
            assertRejected(body, "client_name must be a string");
        }
    }
}
