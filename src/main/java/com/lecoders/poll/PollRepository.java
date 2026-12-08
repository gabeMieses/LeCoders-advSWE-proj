package com.lecoders.poll;

import com.lecoders.poll.storage.PollEntity;
import com.lecoders.poll.storage.PollJpaRepository;
import java.util.Optional;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * Database-backed store for polls (table {@code polls}, options in {@code poll_options}).
 *
 * <p>Originally an in-memory map; moved to the database in iteration 2 so polls survive a
 * restart and can be shared by several service instances. Database storage AI-generated with
 * Claude (Anthropic); reviewed by Aliasgar Sakarwala (as8199).
 */
@Repository
public class PollRepository {

    private final PollJpaRepository polls;

    /**
     * Creates the repository.
     *
     * @param polls Spring Data access to the {@code polls} table
     */
    public PollRepository(PollJpaRepository polls) {
        this.polls = polls;
    }

    /**
     * Saves a poll. A poll without an id is inserted and the database assigns its id; a poll
     * with an id replaces the stored values of that poll.
     *
     * <p>AI-generated with Claude Code (Opus 5.5); reviewed and tested by Gabriel Mieses.
     * Keeping the closing time when an id is assigned AI-generated with Claude Code (Opus 5.5);
     * reviewed and tested by Gabriel Mieses.
     *
     * @param poll the poll to save
     * @return the saved poll with its id set
     * @throws IllegalArgumentException if the poll has an id that no stored poll has
     */
    @Transactional
    public Poll save(Poll poll) {
        if (poll.id() == null) {
            return polls.save(new PollEntity(poll)).toPoll();
        }
        PollEntity stored = polls.findById(poll.id()).orElseThrow(() ->
                new IllegalArgumentException("no poll with id " + poll.id()));
        stored.copyFrom(poll);
        return polls.save(stored).toPoll();
    }

    /**
     * Looks up a poll by id.
     *
     * <p>Original in-memory lookup AI-generated with Claude Code (Opus 5.5); reviewed and
     * tested by JB Diei. Database version by the storage change above.
     *
     * @param id the poll id
     * @return the poll, or empty if no poll has that id
     */
    @Transactional(readOnly = true)
    public Optional<Poll> findById(long id) {
        return polls.findById(id).map(PollEntity::toPoll);
    }

    /**
     * Removes a poll and its options.
     *
     * <p>AI-generated with Claude Code (Opus 5.5); reviewed and tested by Jason Dixon.
     *
     * @param id the poll id
     * @return true if a poll with that id existed and was removed
     */
    @Transactional
    public boolean deleteById(long id) {
        if (!polls.existsById(id)) {
            return false;
        }
        polls.deleteById(id);
        return true;
    }
}
