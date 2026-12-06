package com.lecoders.poll.storage;

import com.lecoders.poll.Client;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;

/**
 * A row of the {@code clients} table: one registered client program instance. API keys are
 * unique, so two instances can never end up with the same key.
 *
 * <p>AI-generated with Claude (Anthropic); reviewed by Aliasgar Sakarwala (as8199).
 */
@Entity
@Table(name = "clients")
public class ClientEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "client_id_seq")
    @SequenceGenerator(name = "client_id_seq", sequenceName = "client_id_seq",
            allocationSize = 1)
    private Long id;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(name = "api_key", nullable = false, unique = true, length = 36)
    private String apiKey;

    /** For JPA only. */
    protected ClientEntity() {
        // Required by JPA, which creates the object and then fills in its fields.
    }

    /**
     * Creates the row for a new client instance.
     *
     * @param name the client's name, already validated and trimmed
     * @param apiKey the client's new API key
     */
    public ClientEntity(String name, String apiKey) {
        this.name = name;
        this.apiKey = apiKey;
    }

    /**
     * Converts the row back into the record the rest of the service uses.
     *
     * @return the client, with its database id
     */
    public Client toClient() {
        return new Client(id, name, apiKey);
    }
}
