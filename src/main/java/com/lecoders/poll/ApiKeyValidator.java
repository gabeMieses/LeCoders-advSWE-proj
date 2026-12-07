package com.lecoders.poll;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/**
 * Shared API key check used by every poll endpoint.
 *
 * <p>A key is accepted if a client received it from {@code POST /clients}. Keys may also be
 * pre-configured through the optional {@code poll.api-keys} property (environment variable
 * {@code POLL_API_KEYS}); the committed production configuration sets none, and the test
 * configuration uses it for fixed test keys. Missing, blank and unknown keys are rejected.
 *
 * <p>AI-generated with OpenAI Codex; integration tested by Haoran (@lek1ma).
 * Registered-client keys AI-generated with Claude (Anthropic); reviewed by Aliasgar
 * Sakarwala (as8199).
 */
@Component
public class ApiKeyValidator {
    private final Set<String> configured;
    private final ClientRepository clients;

    /**
     * Creates a validator that only knows pre-configured keys (no registered clients).
     *
     * @param keys comma-separated keys; blank entries are ignored
     */
    public ApiKeyValidator(String keys) {
        this(keys, null);
    }

    /**
     * Creates the validator Spring uses.
     *
     * @param keys comma-separated pre-configured keys from {@code poll.api-keys}; may be empty
     * @param clients repository of registered clients, checked on every request; null for a
     *     validator that only knows pre-configured keys
     */
    @Autowired
    public ApiKeyValidator(@Value("${poll.api-keys:}") String keys, ClientRepository clients) {
        configured = Arrays.stream(keys.split(",")).map(String::trim)
                .filter(key -> !key.isEmpty()).collect(Collectors.toUnmodifiableSet());
        this.clients = clients;
    }

    /**
     * Rejects the request unless the key was issued by registration or is pre-configured.
     *
     * @param key the {@code X-API-Key} header value, may be null
     * @throws ResponseStatusException with status 401 for a missing, blank or unknown key
     */
    public void requireValid(String key) {
        // Pre-configured keys are checked first, so they never need a database lookup.
        boolean valid = key != null && (configured.contains(key)
                || clients != null && clients.existsByApiKey(key));
        if (!valid) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED, "Invalid or missing API key");
        }
    }
}
