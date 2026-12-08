package com.lecoders.poll.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.lecoders.poll.ApiKeyValidator;
import com.lecoders.poll.ClientRepository;
import com.lecoders.poll.support.RepositoryTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Class tests for {@link ApiKeyValidator} with a real {@link ClientRepository}: keys issued by
 * registration, pre-configured keys, and every kind of rejected key.
 *
 * <p>AI-generated with Claude (Anthropic); reviewed by Aliasgar Sakarwala (as8199).
 */
// Runs against a real (in-memory H2) database since iteration 2 persistent storage;
// converted by Claude (Anthropic), reviewed by Aliasgar Sakarwala (as8199).
// Test level: Class test of ApiKeyValidator with the real ClientRepository on an in-memory
// database. Label AI-generated with Claude Code (Opus 5.5); reviewed and tested by Gabriel Mieses.
@RepositoryTest
@Import(ClientRepository.class)
class ApiKeyValidatorTest {

    @Autowired
    private ClientRepository clients;
    private ApiKeyValidator noConfiguredKeys;

    @BeforeEach
    void setUp() {
        noConfiguredKeys = new ApiKeyValidator("", clients);
    }

    private static void assertRejected(ApiKeyValidator validator, String key) {
        assertThatThrownBy(() -> validator.requireValid(key))
                .isInstanceOfSatisfying(ResponseStatusException.class, ex ->
                        assertThat(ex.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED));
    }

    @Test
    void registeredKey_isAccepted() {
        String key = clients.register("Game Server").apiKey();

        assertThatCode(() -> noConfiguredKeys.requireValid(key)).doesNotThrowAnyException();
    }

    @Test
    void keyRegisteredAfterTheValidatorWasCreated_isAccepted() {
        ApiKeyValidator validator = new ApiKeyValidator("", clients);
        String key = clients.register("Late Joiner").apiKey();

        assertThatCode(() -> validator.requireValid(key)).doesNotThrowAnyException();
    }

    @Test
    void everyRegisteredInstance_isAcceptedIndependently() {
        String first = clients.register("Election Simulator").apiKey();
        String second = clients.register("Election Simulator").apiKey();

        assertThatCode(() -> noConfiguredKeys.requireValid(first)).doesNotThrowAnyException();
        assertThatCode(() -> noConfiguredKeys.requireValid(second)).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "demo-key-1", "00000000-0000-0000-0000-000000000000"})
    void missingBlankOrNeverIssuedKey_isRejected(String key) {
        clients.register("Game Server");

        assertRejected(noConfiguredKeys, key);
    }

    @Test
    void noRegisteredClientsAndNoConfiguredKeys_rejectsEverything() {
        assertRejected(noConfiguredKeys, "anything");
    }

    @Test
    void preConfiguredKey_isAcceptedAlongsideRegisteredKeys() {
        ApiKeyValidator validator = new ApiKeyValidator(" ops-key , ", clients);
        String registered = clients.register("Game Server").apiKey();

        assertThatCode(() -> validator.requireValid("ops-key")).doesNotThrowAnyException();
        assertThatCode(() -> validator.requireValid(registered)).doesNotThrowAnyException();
        assertRejected(validator, " ops-key ");
    }

    @Test
    void configOnlyConstructor_knowsNoRegisteredClients() {
        ApiKeyValidator configOnly = new ApiKeyValidator("ops-key");
        String registeredElsewhere = clients.register("Game Server").apiKey();

        assertThatCode(() -> configOnly.requireValid("ops-key")).doesNotThrowAnyException();
        assertRejected(configOnly, registeredElsewhere);
    }
}
