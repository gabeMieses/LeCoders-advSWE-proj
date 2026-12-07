/**
 * Database mapping for the poll service: one JPA entity per table and one Spring Data
 * repository per entity. The rest of the service never uses these types directly; it goes
 * through {@code PollRepository}, {@code BallotRepository} and {@code ClientRepository}, which
 * convert between these entities and the {@code Poll}, {@code Ballot} and {@code Client}
 * records.
 *
 * <p>Tables: {@code polls} with {@code poll_options}; {@code ballots} with
 * {@code ballot_rankings}; {@code clients}. Ids come from database sequences, so several
 * instances of the service can share one database safely.
 *
 * <p>AI-generated with Claude (Anthropic); reviewed by Aliasgar Sakarwala (as8199).
 */
package com.lecoders.poll.storage;
