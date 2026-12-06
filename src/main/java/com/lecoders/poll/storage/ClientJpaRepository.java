package com.lecoders.poll.storage;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Spring Data access to the {@code clients} table. Spring generates each query from the
 * method name.
 *
 * <p>AI-generated with Claude (Anthropic); reviewed by Aliasgar Sakarwala (as8199).
 */
public interface ClientJpaRepository extends JpaRepository<ClientEntity, Long> {

    /**
     * Finds the client that owns an API key.
     *
     * @param apiKey the key to look up
     * @return the client, or empty if no client has this key
     */
    Optional<ClientEntity> findByApiKey(String apiKey);

    /**
     * Tells whether any client owns an API key.
     *
     * @param apiKey the key to look up
     * @return true if a client has this key
     */
    boolean existsByApiKey(String apiKey);
}
