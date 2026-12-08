package com.lecoders.poll.client;

import static org.assertj.core.api.Assertions.assertThat;

import com.lecoders.poll.Client;
import com.lecoders.poll.ClientRepository;
import com.lecoders.poll.support.RepositoryTest;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.test.annotation.DirtiesContext;

/**
 * Class tests for {@link ClientRepository}: registration, key lookups and concurrent
 * registration. Each test starts from an empty database.
 *
 * <p>AI-generated with Claude (Anthropic); reviewed by Aliasgar Sakarwala (as8199).
 */
// Runs against a real (in-memory H2) database since iteration 2 persistent storage;
// converted by Claude (Anthropic), reviewed by Aliasgar Sakarwala (as8199).
// Test level: Class test of ClientRepository (the client-registration store): register, then look
// keys up. Label AI-generated with Claude Code (Opus 5.5); reviewed and tested by Gabriel Mieses.
@RepositoryTest
@Import(ClientRepository.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class ClientRepositoryTest {

    @Autowired
    private ClientRepository clients;

    @Test
    void register_assignsIncreasingIdsStartingAtOne() {
        Client first = clients.register("Game Server");
        Client second = clients.register("Election Simulator");

        assertThat(first.id()).isEqualTo(1);
        assertThat(second.id()).isEqualTo(2);
        assertThat(first.name()).isEqualTo("Game Server");
        assertThat(clients.count()).isEqualTo(2);
    }

    @Test
    void register_issuesRandomUuidKey() {
        String key = clients.register("Game Server").apiKey();

        assertThat(UUID.fromString(key).toString()).isEqualTo(key);
    }

    @Test
    void sameNameTwice_givesTwoInstancesWithDifferentIdsAndKeys() {
        Client first = clients.register("Election Simulator");
        Client second = clients.register("Election Simulator");

        assertThat(second.id()).isNotEqualTo(first.id());
        assertThat(second.apiKey()).isNotEqualTo(first.apiKey());
    }

    @Test
    void registeredKey_isFoundAndExists() {
        Client client = clients.register("Game Server");

        assertThat(clients.existsByApiKey(client.apiKey())).isTrue();
        assertThat(clients.findByApiKey(client.apiKey())).contains(client);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "not-a-key", "00000000-0000-0000-0000-000000000000"})
    void unknownNullOrBlankKey_isNotFound(String key) {
        clients.register("Game Server");

        assertThat(clients.existsByApiKey(key)).isFalse();
        assertThat(clients.findByApiKey(key)).isEmpty();
    }

    @Test
    void keyLookup_isExactAndCaseSensitive() {
        String key = clients.register("Game Server").apiKey();

        assertThat(clients.existsByApiKey(key.toUpperCase(Locale.ROOT))).isFalse();
        assertThat(clients.existsByApiKey(" " + key)).isFalse();
        assertThat(clients.existsByApiKey(key.substring(1))).isFalse();
    }

    @Test
    void concurrentRegistrations_allGetUniqueIdsAndKeys() {
        int instances = 500;
        List<Client> registered = IntStream.range(0, instances).parallel()
                .mapToObj(i -> clients.register("instance-" + i)).toList();

        assertThat(registered.stream().map(Client::id).distinct()).hasSize(instances);
        assertThat(registered.stream().map(Client::apiKey).distinct()).hasSize(instances);
        assertThat(clients.count()).isEqualTo(instances);
        assertThat(registered).allMatch(client -> clients.existsByApiKey(client.apiKey()));
    }
}
