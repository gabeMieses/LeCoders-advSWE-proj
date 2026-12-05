package com.lecoders.poll;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.stereotype.Repository;

/**
 * In-memory store for ballots.
 */
@Repository
public class BallotRepository {

    private final Map<Long, Ballot> ballots = new ConcurrentHashMap<>();
    private final Set<String> voted = ConcurrentHashMap.newKeySet();
    private final AtomicLong nextId = new AtomicLong(1);

    /**
     * Saves a new ballot unless its voter has already voted on the same poll.
     *
     * <p>Synchronization change AI-generated with OpenAI Codex;
     * integration tested by Haoran (@lek1ma). Original save logic is a team contribution.
     *
     * <p>Keeping the submitting client's key AI-generated with Claude (Anthropic); reviewed by
     * Aliasgar Sakarwala (as8199).
     *
     * @param ballot the ballot to save; its id is ignored
     * @return the saved ballot with its id set, or empty if the voter already voted
     */
    public synchronized Optional<Ballot> saveIfFirstVote(Ballot ballot) {
        if (!voted.add(voteKey(ballot.pollId(), ballot.voterId()))) {
            return Optional.empty();
        }
        Ballot saved = new Ballot(nextId.getAndIncrement(), ballot.pollId(), ballot.voterId(),
                ballot.rankedOptionIds(), ballot.apiKey());
        ballots.put(saved.id(), saved);
        return Optional.of(saved);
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
    public synchronized int deleteByPollId(long pollId) {
        int removed = 0;
        for (Ballot ballot : ballots.values()) {
            if (ballot.pollId() == pollId && ballots.remove(ballot.id(), ballot)) {
                voted.remove(voteKey(pollId, ballot.voterId()));
                removed++;
            }
        }
        return removed;
    }

    /**
     * Atomically snapshots the same ballots accepted by POST.
     *
     * <p>AI-generated with OpenAI Codex; integration tested by Haoran (@lek1ma).
     */
    public synchronized List<Ballot> findByPollId(long pollId) {
        return ballots.values().stream().filter(ballot -> ballot.pollId() == pollId)
                .sorted(Comparator.comparing(Ballot::id)).toList();
    }

    // AI-generated with Claude Code (Opus 5.5); reviewed and tested by Jason Dixon.
    private static String voteKey(long pollId, String voterId) {
        return pollId + ":" + voterId;
    }
}
