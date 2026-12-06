package com.lecoders.poll.storage;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Spring Data access to the {@code polls} table.
 *
 * <p>AI-generated with Claude (Anthropic); reviewed by Aliasgar Sakarwala (as8199).
 */
public interface PollJpaRepository extends JpaRepository<PollEntity, Long> {
}
