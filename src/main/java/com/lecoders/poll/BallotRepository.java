package com.lecoders.poll;

import com.lecoders.poll.storage.BallotEntity;
import com.lecoders.poll.storage.BallotJpaRepository;
import java.util.List;
import java.util.Optional;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * Database-backed store for ballots (table {@code ballots}, rankings in
 * {@code ballot_rankings}).
 *
 * <p>Originally an in-memory map; moved to the database in iteration 2 so ballots survive a
 * restart and the one-vote rule holds across several service instances, enforced by a unique
 * constraint on (poll, voter). Database storage AI-generated with Claude (Anthropic); reviewed
 * by Aliasgar Sakarwala (as8199).
 */
@Repository
public class BallotRepository {

    private final BallotJpaRepository ballots;

    /**
     * Creates the repository.
     *
     * @param ballots Spring Data access to the {@code ballots} table
     */
    public BallotRepository(BallotJpaRepository ballots) {
        this.ballots = ballots;
    }

    /**
     * Saves a new ballot unless its voter has already voted on the same poll.
     *
     * <p>Original save-if-first-vote logic AI-generated with Claude Code (Opus 5.5); reviewed
     * and tested by JB Diei.
     *
     * <p>Synchronization change AI-generated with OpenAI Codex;
     * integration tested by Haoran (@lek1ma).
     *
     * <p>Keeping the submitting client's key AI-generated with Claude (Anthropic); reviewed by
     * Aliasgar Sakarwala (as8199).
     *
     * @param ballot the ballot to save; its id is ignored
     * @return the saved ballot with its id set, or empty if the voter already voted
     */
    public Optional<Ballot> saveIfFirstVote(Ballot ballot) {
        if (ballots.existsByPollIdAndVoterId(ballot.pollId(), ballot.voterId())) {
            return Optional.empty();
        }
        try {
            return Optional.of(ballots.saveAndFlush(new BallotEntity(ballot)).toBallot());
        } catch (DataIntegrityViolationException alreadyVoted) {
            // Another request saved a ballot for the same voter and poll between the check
            // above and this insert; the unique constraint rejected this one.
            return Optional.empty();
        }
    }

    /**
     * Removes every ballot cast on a poll, and forgets which voters voted on it.
     *
     * <p>AI-generated with Claude Code (Opus 5.5); reviewed and tested by Jason Dixon.
     *
     * <p>Synchronization change AI-generated with OpenAI Codex;
     * integration tested by Haoran (@lek1ma).
     *
     * @param pollId id of the poll whose ballots are removed
     * @return the number of ballots removed
     */
    public int deleteByPollId(long pollId) {
        return ballots.deleteByPollId(pollId).size();
    }

    /**
     * Returns a poll's ballots, oldest first: the same ballots accepted by POST.
     *
     * <p>AI-generated with OpenAI Codex; integration tested by Haoran (@lek1ma).
     *
     * @param pollId id of the poll
     * @return the poll's ballots in the order they were cast
     */
    @Transactional(readOnly = true)
    public List<Ballot> findByPollId(long pollId) {
        return ballots.findByPollIdOrderByIdAsc(pollId).stream()
                .map(BallotEntity::toBallot).toList();
    }
}
