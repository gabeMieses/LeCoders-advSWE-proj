package com.lecoders.poll.storage;

import com.lecoders.poll.Poll;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * A row of the {@code polls} table. Options live in {@code poll_options}, one row per option,
 * kept in order by {@code option_position} because an option's id is its position.
 *
 * <p>AI-generated with Claude (Anthropic); reviewed by Aliasgar Sakarwala (as8199).
 */
@Entity
@Table(name = "polls")
public class PollEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "poll_id_seq")
    @SequenceGenerator(name = "poll_id_seq", sequenceName = "poll_id_seq", allocationSize = 1)
    private Long id;

    @Column(nullable = false, length = 500)
    private String question;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "poll_options", joinColumns = @JoinColumn(name = "poll_id"))
    @OrderColumn(name = "option_position")
    @Column(name = "option_text", nullable = false, length = 100)
    private List<String> options = new ArrayList<>();

    @Column(name = "api_key", nullable = false)
    private String apiKey;

    @Column(name = "counting_method", nullable = false, length = 32)
    private String countingMethod;

    @Column(name = "closing_time")
    private Instant closingTime;

    /** For JPA only. */
    protected PollEntity() {
        // Required by JPA, which creates the object and then fills in its fields.
    }

    /**
     * Creates the row for a new poll. The poll's own id is ignored; the database assigns one.
     *
     * @param poll the poll to store
     */
    public PollEntity(Poll poll) {
        copyFrom(poll);
    }

    /**
     * Replaces every stored field except the id with the given poll's values.
     *
     * @param poll the poll's new values
     */
    public final void copyFrom(Poll poll) {
        question = poll.question();
        options = new ArrayList<>(poll.options());
        apiKey = poll.apiKey();
        countingMethod = poll.countingMethod();
        closingTime = poll.closingTime();
    }

    /**
     * Converts the row back into the record the rest of the service uses.
     *
     * @return the poll, with its database id
     */
    public Poll toPoll() {
        return new Poll(id, question, List.copyOf(options), apiKey, countingMethod, closingTime);
    }
}
