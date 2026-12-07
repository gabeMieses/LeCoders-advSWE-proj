package com.lecoders.poll;

import com.lecoders.poll.storage.ClientEntity;
import com.lecoders.poll.storage.ClientJpaRepository;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * Database-backed store for registered client instances (table {@code clients}), looked up
 * by API key. Keys survive a restart, so client instances do not have to register again.
 *
 * <p>AI-generated with Claude (Anthropic); reviewed by Aliasgar Sakarwala (as8199).
 */
@Repository
public class ClientRepository {

    private final ClientJpaRepository clients;

    /**
     * Creates the repository.
     *
     * @param clients Spring Data access to the {@code clients} table
     */
    public ClientRepository(ClientJpaRepository clients) {
        this.clients = clients;
    }

    /**
     * Registers a new client instance with a fresh, random API key. Registering the same name
     * twice creates two separate clients with different ids and keys.
     *
     * @param name the client's name, already validated and trimmed
     * @return the registered client, including its new API key
     */
    public Client register(String name) {
        // UUID.randomUUID() uses a cryptographically strong random generator, so keys cannot
        // be guessed. The loop, and the unique constraint on api_key behind it, only guard
        // against an astronomically unlikely duplicate key.
        String apiKey;
        do {
            apiKey = UUID.randomUUID().toString();
        } while (clients.existsByApiKey(apiKey));
        return clients.saveAndFlush(new ClientEntity(name, apiKey)).toClient();
    }

    /**
     * Looks up the client that owns an API key.
     *
     * @param apiKey the key sent by a caller, may be null
     * @return the client, or empty if the key is null or was never issued
     */
    @Transactional(readOnly = true)
    public Optional<Client> findByApiKey(String apiKey) {
        return apiKey == null ? Optional.empty()
                : clients.findByApiKey(apiKey).map(ClientEntity::toClient);
    }

    /**
     * Tells whether an API key was issued by {@link #register}.
     *
     * @param apiKey the key sent by a caller, may be null
     * @return true if a registered client owns this key
     */
    @Transactional(readOnly = true)
    public boolean existsByApiKey(String apiKey) {
        return apiKey != null && clients.existsByApiKey(apiKey);
    }

    /**
     * Counts the registered clients.
     *
     * @return the number of client instances stored in the database
     */
    @Transactional(readOnly = true)
    public int count() {
        return Math.toIntExact(clients.count());
    }
}
