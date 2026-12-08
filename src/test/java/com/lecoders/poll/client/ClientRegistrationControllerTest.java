package com.lecoders.poll.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.lecoders.poll.ClientRepository;
import com.lecoders.poll.support.MockApiKeys;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Endpoint tests for {@code POST /clients} over MockMvc with the real {@link ClientRepository}:
 * the response shape, that no API key is needed, every invalid body partition, and the
 * framework-level errors (malformed or missing body, missing content type, wrong method).
 *
 * <p>AI-generated with Claude (Anthropic); reviewed by Aliasgar Sakarwala (as8199).
 */
// Full application with its own in-memory database (iteration 2 persistent storage);
// switched from @WebMvcTest by Claude (Anthropic), reviewed by Aliasgar Sakarwala (as8199).
// Test level: Endpoint test (MockMvc slice) of POST /clients. Label AI-generated with Claude Code
// (Opus 5.5); reviewed and tested by Gabriel Mieses.
@SpringBootTest
@AutoConfigureMockMvc
class ClientRegistrationControllerTest {

    private static final String UUID_PATTERN =
            "^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ClientRepository clients;

    private ResultActions register(String body) throws Exception {
        return mvc.perform(post("/clients").contentType(MediaType.APPLICATION_JSON).content(body));
    }

    @Test
    void validName_returns201WithIdTrimmedNameAndUuidKey() throws Exception {
        register("{\"client_name\": \"  Election Simulator  \"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.client_id").isNumber())
                .andExpect(jsonPath("$.client_name").value("Election Simulator"))
                .andExpect(jsonPath("$.api_key").value(matchesPattern(UUID_PATTERN)));
    }

    @Test
    void registeredKey_isStoredWithTheClient() throws Exception {
        String body = register("{\"client_name\": \"Game Server\"}")
                .andReturn().getResponse().getContentAsString();
        String key = JsonPath.read(body, "$.api_key");

        assertThat(clients.findByApiKey(key))
                .hasValueSatisfying(client -> assertThat(client.name()).isEqualTo("Game Server"));
    }

    @Test
    void sameNameTwice_registersTwoInstancesWithDifferentIdsAndKeys() throws Exception {
        String first = register("{\"client_name\": \"Election Simulator\"}")
                .andReturn().getResponse().getContentAsString();
        String second = register("{\"client_name\": \"Election Simulator\"}")
                .andReturn().getResponse().getContentAsString();

        assertThat((Object) JsonPath.read(second, "$.client_id"))
                .isNotEqualTo(JsonPath.read(first, "$.client_id"));
        assertThat((String) JsonPath.read(second, "$.api_key"))
                .isNotEqualTo(JsonPath.read(first, "$.api_key"));
    }

    @Test
    void anyApiKeyHeader_isIgnored() throws Exception {
        mvc.perform(post("/clients").header(MockApiKeys.HEADER, "not-a-real-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"client_name\": \"Game Server\"}"))
                .andExpect(status().isCreated());
    }

    @Test
    void maxLengthName_isAccepted() throws Exception {
        register("{\"client_name\": \"" + "n".repeat(100) + "\"}")
                .andExpect(status().isCreated());
    }

    @Test
    void oneOverMaxLengthName_isRejected() throws Exception {
        register("{\"client_name\": \"" + "n".repeat(101) + "\"}")
                .andExpect(status().isBadRequest())
                .andExpect(status().reason(containsString("at most 100 characters")));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "{}",
        "{\"client_name\": null}",
        "{\"client_name\": \"\"}",
        "{\"client_name\": \"   \"}",
        "{\"client_name\": 42}",
        "{\"client_name\": [\"a\"]}",
        "{\"clientName\": \"a\"}",
        "{\"client_name\": \"a\", \"extra\": true}",
        "[\"Game Server\"]",
        "\"Game Server\"",
        "null"
    })
    void invalidBody_returns400AndRegistersNothing(String body) throws Exception {
        int before = clients.count();

        register(body).andExpect(status().isBadRequest());

        assertThat(clients.count()).isEqualTo(before);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "{\"client_name\": ", "not json"})
    void missingOrMalformedJson_returns400(String body) throws Exception {
        register(body)
                .andExpect(status().isBadRequest())
                .andExpect(status().reason("request body is missing or is not valid JSON"));
    }

    @Test
    void noContentType_returns415() throws Exception {
        mvc.perform(post("/clients").content("{\"client_name\": \"Game Server\"}"))
                .andExpect(status().isUnsupportedMediaType());
    }

    @Test
    void otherMethods_return405() throws Exception {
        mvc.perform(get("/clients")).andExpect(status().isMethodNotAllowed());
        mvc.perform(delete("/clients")).andExpect(status().isMethodNotAllowed());
    }
}
