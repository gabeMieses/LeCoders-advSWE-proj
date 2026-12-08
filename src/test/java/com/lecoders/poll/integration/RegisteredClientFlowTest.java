package com.lecoders.poll.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.lecoders.poll.Ballot;
import com.lecoders.poll.BallotRepository;
import com.lecoders.poll.support.MockApiKeys;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

// Test level: Internal integration: POST /clients → ClientRepository → ApiKeyValidator → every
// poll endpoint, with no pre-configured keys. Label AI-generated with Claude Code (Opus 5.5);
// reviewed and tested by Gabriel Mieses.
/**
 * Internal integration of client registration with every poll endpoint, using the whole
 * application with real repositories and <b>no pre-configured API keys</b>
 * ({@code poll.api-keys} is emptied), so the only valid keys are the ones
 * {@code POST /clients} hands out. Checks that create, cast, results and delete all work with
 * registered keys, that instances of the same client program are told apart, and that
 * never-issued keys are refused everywhere.
 *
 * <p>AI-generated with Claude (Anthropic); reviewed by Aliasgar Sakarwala (as8199).
 */
@SpringBootTest(properties = "poll.api-keys=")
@AutoConfigureMockMvc
class RegisteredClientFlowTest {

    private static final String POLL = """
            {"question": "Next map?", "options": ["Dust", "Inferno", "Nuke"],
             "counting_method": "plurality"}
            """;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private BallotRepository ballots;

    private String registerClient(String name) throws Exception {
        String body = mvc.perform(post("/clients").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"client_name\": \"" + name + "\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.api_key");
    }

    private ResultActions createPoll(String apiKey) throws Exception {
        return mvc.perform(post("/polls").header(MockApiKeys.HEADER, apiKey)
                .contentType(MediaType.APPLICATION_JSON).content(POLL));
    }

    private long createPollId(String apiKey) throws Exception {
        String body = createPoll(apiKey).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.poll_id")).longValue();
    }

    private ResultActions vote(long pollId, String apiKey, String voter, int first)
            throws Exception {
        return mvc.perform(post("/polls/{id}/ballots", pollId).header(MockApiKeys.HEADER, apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"voter_id\": \"" + voter + "\", \"ranked_option_ids\": [" + first
                        + "]}"));
    }

    private ResultActions results(long pollId, String apiKey) throws Exception {
        return mvc.perform(get("/polls/{id}/results", pollId).header(MockApiKeys.HEADER, apiKey)
                .param("counting_method", "plurality"));
    }

    private ResultActions deletePoll(long pollId, String apiKey) throws Exception {
        return mvc.perform(delete("/polls/{id}", pollId).header(MockApiKeys.HEADER, apiKey));
    }

    @Test
    void fullLifecycle_worksWithRegisteredKeysAndOwnershipFollowsTheKey() throws Exception {
        String gameServer = registerClient("Game Server");
        String simulator = registerClient("Election Simulator");
        long pollId = createPollId(gameServer);

        vote(pollId, gameServer, "alice", 1).andExpect(status().isCreated());
        vote(pollId, simulator, "bob", 1).andExpect(status().isCreated());
        vote(pollId, simulator, "carol", 2).andExpect(status().isCreated());
        results(pollId, gameServer)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total_ballots").value(3))
                .andExpect(jsonPath("$.winning_option_id").value(1));
        results(pollId, simulator).andExpect(status().isOk());

        deletePoll(pollId, simulator).andExpect(status().isUnauthorized());
        deletePoll(pollId, gameServer)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ballots_deleted").value(3));
        results(pollId, gameServer).andExpect(status().isNotFound());
    }

    @Test
    void instancesOfTheSameProgram_areToldApart() throws Exception {
        String instanceOne = registerClient("Election Simulator");
        String instanceTwo = registerClient("Election Simulator");
        long pollId = createPollId(instanceOne);

        assertThat(instanceTwo).isNotEqualTo(instanceOne);
        vote(pollId, instanceTwo, "v1", 0).andExpect(status().isCreated());
        deletePoll(pollId, instanceTwo).andExpect(status().isUnauthorized());
        deletePoll(pollId, instanceOne).andExpect(status().isOk());
    }

    @Test
    void ballots_recordWhichClientInstanceSubmittedThem() throws Exception {
        String creator = registerClient("Game Server");
        String voterClient = registerClient("Map Vote Bot");
        long pollId = createPollId(creator);

        vote(pollId, creator, "v1", 0).andExpect(status().isCreated());
        vote(pollId, voterClient, "v2", 1).andExpect(status().isCreated());

        List<Ballot> stored = ballots.findByPollId(pollId);
        assertThat(stored).extracting(Ballot::voterId).containsExactly("v1", "v2");
        assertThat(stored).extracting(Ballot::apiKey).containsExactly(creator, voterClient);
    }

    @Test
    void neverIssuedKey_isRejectedOnEveryEndpoint() throws Exception {
        String owner = registerClient("Game Server");
        long pollId = createPollId(owner);
        String stranger = UUID.randomUUID().toString();

        createPoll(stranger).andExpect(status().isUnauthorized());
        vote(pollId, stranger, "v1", 0).andExpect(status().isUnauthorized());
        results(pollId, stranger).andExpect(status().isUnauthorized());
        deletePoll(pollId, stranger).andExpect(status().isUnauthorized());
        results(pollId, owner).andExpect(jsonPath("$.total_ballots").value(0));
    }

    @Test
    void oldDemoAndTestKeys_areRejectedWhenNoKeysAreConfigured() throws Exception {
        for (String key : List.of("demo-key-1", "demo-key-2", MockApiKeys.CLIENT_A)) {
            createPoll(key).andExpect(status().isUnauthorized());
        }
    }

    @Test
    void committedProductionConfig_containsNoApiKeys() throws IOException {
        List<String> lines = Files.readAllLines(
                Path.of("src", "main", "resources", "application.properties"));

        assertThat(lines).noneMatch(line -> line.strip().matches("poll\\.api-keys\\s*=\\s*\\S.*"));
    }
}
