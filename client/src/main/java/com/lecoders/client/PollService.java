package com.lecoders.client;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;

/**
 * The poll service's HTTP API as the client sees it: one method per endpoint in docs/API.md.
 * Each method returns the response body as JSON, or throws {@link ServiceException} with the
 * service's status code and message.
 *
 * <p>The command-line program depends only on this interface, so its tests can replace the
 * real HTTP implementation ({@link PollServiceClient}) with a mock.
 *
 * <p>AI-generated with Claude Code (Opus 5.5); reviewed and tested by Jason Dixon.
 */
public interface PollService {

    /**
     * Registers a client instance: {@code POST /clients}. Needs no API key.
     *
     * @param clientName a name for the client program
     * @return {@code client_id}, {@code client_name} and {@code api_key}
     * @throws ServiceException if the service rejects the request or cannot be reached
     */
    JsonNode register(String clientName) throws ServiceException;

    /**
     * Creates a poll owned by this instance: {@code POST /polls}.
     *
     * @param question the poll's question
     * @param options the answer options, in order; an option's id is its position
     * @param countingMethod {@code plurality}, {@code ranked_choice} or {@code borda}
     * @param closingTime ISO-8601 timestamp with a time zone, or null for no closing time
     * @return {@code poll_id}, {@code option_ids} and {@code closing_time}
     * @throws ServiceException if the service rejects the request or cannot be reached
     */
    JsonNode createPoll(String question, List<String> options, String countingMethod,
            String closingTime) throws ServiceException;

    /**
     * Reads a poll's question, options and status: {@code GET /polls/{pollId}}.
     *
     * @param pollId the poll id
     * @return the poll, including {@code options} with their ids and {@code is_owner}
     * @throws ServiceException if the service rejects the request or cannot be reached
     */
    JsonNode getPoll(long pollId) throws ServiceException;

    /**
     * Casts one voter's ranked ballot: {@code POST /polls/{pollId}/ballots}.
     *
     * @param pollId the poll id
     * @param voterId the person voting
     * @param rankedOptionIds option ids, most preferred first
     * @return {@code ballot_id}
     * @throws ServiceException if the service rejects the ballot or cannot be reached
     */
    JsonNode castBallot(long pollId, String voterId, List<Integer> rankedOptionIds)
            throws ServiceException;

    /**
     * Counts a poll's ballots: {@code GET /polls/{pollId}/results?counting_method=...}.
     *
     * @param pollId the poll id
     * @param countingMethod {@code plurality}, {@code ranked_choice} or {@code borda}
     * @return the winner, ties, per-option counts and, for ranked choice, the rounds
     * @throws ServiceException if the service rejects the request or cannot be reached
     */
    JsonNode getResults(long pollId, String countingMethod) throws ServiceException;

    /**
     * Deletes a poll this instance created, with its ballots: {@code DELETE /polls/{pollId}}.
     *
     * @param pollId the poll id
     * @return {@code poll_id} and {@code ballots_deleted}
     * @throws ServiceException if the service rejects the request or cannot be reached
     */
    JsonNode deletePoll(long pollId) throws ServiceException;
}
