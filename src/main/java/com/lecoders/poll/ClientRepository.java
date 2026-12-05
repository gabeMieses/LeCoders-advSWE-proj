package com.lecoders.poll;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.stereotype.Repository;

/**
 * In-memory store for registered client instances, looked up by API key.
 *
 * <p>AI-generated with Claude (Anthropic); reviewed by Aliasgar Sakarwala (as8199).
 */
@Repository
public class ClientRepository {

    private final Map<String, Client> clientsByKey = new ConcurrentHashMap<>();
    private final AtomicLong nextId = new AtomicLong(1);

    /**
     * Registers a new client instance with a fresh, random API key. Registering the same name
     * twice creates two separate clients with different ids and keys.
     *
     * @param name the client's name, already validated and trimmed
     * @return the registered client, including its new API key
     */
    public Client register(String name) {
        while (true) {
            // UUID.randomUUID() uses a cryptographically strong random generator, so keys
            // cannot be guessed; the loop only guards against an astronomically unlikely
            // duplicate key.
            String apiKey = UUID.randomUUID().toString();
            Client client = new Client(nextId.getAndIncrement(), name, apiKey);
            if (clientsByKey.putIfAbsent(apiKey, client) == null) {
                return client;
            }
        }
    }

    /**
     * Looks up the client that owns an API key.
     *
     * @param apiKey the key sent by a caller, may be null
     * @return the client, or empty if the key is null or was never issued
     */
    public Optional<Client> findByApiKey(String apiKey) {
        return apiKey == null ? Optional.empty() : Optional.ofNullable(clientsByKey.get(apiKey));
    }

    /**
     * Tells whether an API key was issued by {@link #register}.
     *
     * @param apiKey the key sent by a caller, may be null
     * @return true if a registered client owns this key
     */
    public boolean existsByApiKey(String apiKey) {
        return apiKey != null && clientsByKey.containsKey(apiKey);
    }

    /**
     * Counts the registered clients.
     *
     * @return the number of client instances registered since the service started
     */
    public int count() {
        return clientsByKey.size();
    }
}
