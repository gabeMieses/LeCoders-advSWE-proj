package com.lecoders.poll.storage;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;

/**
 * Spring Data access to the {@code ballots} table. Spring generates each query from the
 * method name.
 *
 * <p>AI-generated with Claude (Anthropic); reviewed by Aliasgar Sakarwala (as8199).
 */
public interface BallotJpaRepository extends JpaRepository<BallotEntity, Long> {

    /**
     * Tells whether a voter already has a ballot on a poll.
     *
     * @param pollId the poll's id
     * @param voterId the voter's id
     * @return true if a ballot exists for this pair
     */
    boolean existsByPollIdAndVoterId(long pollId, String voterId);

    /**
     * Returns a poll's ballots in the order they were cast.
     *
     * @param pollId the poll's id
     * @return the ballots, oldest first
     */
    List<BallotEntity> findByPollIdOrderByIdAsc(long pollId);

    /**
     * Deletes every ballot on a poll, with their rankings. Each ballot is removed as an
     * entity (not with a bulk query) so its rows in {@code ballot_rankings} go with it.
     *
     * @param pollId the poll's id
     * @return the ballots that were deleted
     */
    @Transactional
    List<BallotEntity> deleteByPollId(long pollId);
}
