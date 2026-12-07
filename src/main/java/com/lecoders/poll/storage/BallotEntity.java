package com.lecoders.poll.storage;

import com.lecoders.poll.Ballot;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.util.ArrayList;
import java.util.List;

/**
 * A row of the {@code ballots} table. The ranking lives in {@code ballot_rankings}, one row
 * per ranked option, kept in preference order by {@code rank_position}.
 *
 * <p>The unique constraint on ({@code poll_id}, {@code voter_id}) is what enforces one ballot
 * per voter per poll, even when several service instances write to the same database at
 * once. {@code poll_id} is indexed but is not a foreign key: deleting a poll deletes its
 * ballots explicitly.
 *
 * <p>AI-generated with Claude (Anthropic); reviewed by Aliasgar Sakarwala (as8199).
 */
@Entity
@Table(name = "ballots",
        uniqueConstraints = @UniqueConstraint(name = "uk_ballots_poll_voter",
                columnNames = {"poll_id", "voter_id"}),
        indexes = @Index(name = "ix_ballots_poll", columnList = "poll_id"))
public class BallotEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "ballot_id_seq")
    @SequenceGenerator(name = "ballot_id_seq", sequenceName = "ballot_id_seq",
            allocationSize = 1)
    private Long id;

    @Column(name = "poll_id", nullable = false)
    private long pollId;

    @Column(name = "voter_id", nullable = false, length = 100)
    private String voterId;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "ballot_rankings", joinColumns = @JoinColumn(name = "ballot_id"))
    @OrderColumn(name = "rank_position")
    @Column(name = "option_id", nullable = false)
    private List<Integer> rankedOptionIds = new ArrayList<>();

    @Column(name = "api_key")
    private String apiKey;

    /** For JPA only. */
    protected BallotEntity() {
        // Required by JPA, which creates the object and then fills in its fields.
    }

    /**
     * Creates the row for a new ballot. The ballot's own id is ignored; the database assigns
     * one.
     *
     * @param ballot the ballot to store
     */
    public BallotEntity(Ballot ballot) {
        pollId = ballot.pollId();
        voterId = ballot.voterId();
        rankedOptionIds = new ArrayList<>(ballot.rankedOptionIds());
        apiKey = ballot.apiKey();
    }

    /**
     * Converts the row back into the record the rest of the service uses.
     *
     * @return the ballot, with its database id
     */
    public Ballot toBallot() {
        return new Ballot(id, pollId, voterId, List.copyOf(rankedOptionIds), apiKey);
    }
}
