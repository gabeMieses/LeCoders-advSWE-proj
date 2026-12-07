package com.lecoders.client;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;

/**
 * {@link PollService} over HTTP, using the JDK's {@link HttpClient} and Jackson for JSON.
 *
 * <p>Every request except registration carries the instance's key in the {@code X-API-Key}
 * header. A 2xx response is returned as parsed JSON; any other status becomes a
 * {@link ServiceException} holding the status and the service's {@code message} field.
 *
 * <p>AI-generated with Claude Code (Opus 5.5); reviewed and tested by Jason Dixon.
 */
public class PollServiceClient implements PollService {

    /** Request header that carries a client instance's API key. */
    public static final String API_KEY_HEADER = "X-API-Key";

    private static final Duration TIMEOUT = Duration.ofSeconds(15);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final HttpClient http;
    private final String baseUrl;
    private final String apiKey;

    /**
     * Creates a client for one service and one client instance.
     *
     * @param baseUrl the service's base URL, such as {@code http://localhost:8080}
     * @param apiKey this instance's API key, or null before it has registered
     */
    public PollServiceClient(String baseUrl, String apiKey) {
        this.http = HttpClient.newBuilder().connectTimeout(TIMEOUT).build();
        this.baseUrl = stripTrailingSlashes(baseUrl);
        this.apiKey = apiKey;
    }

    @Override
    public JsonNode register(String clientName) throws ServiceException {
        ObjectNode body = JSON.createObjectNode().put("client_name", clientName);
        return send("POST", "/clients", body);
    }

    @Override
    public JsonNode createPoll(String question, List<String> options, String countingMethod,
            String closingTime) throws ServiceException {
        ObjectNode body = JSON.createObjectNode()
                .put("question", question)
                .put("counting_method", countingMethod);
        ArrayNode optionArray = body.putArray("options");
        options.forEach(optionArray::add);
        if (closingTime != null) {
            body.put("closing_time", closingTime);
        }
        return send("POST", "/polls", body);
    }

    @Override
    public JsonNode getPoll(long pollId) throws ServiceException {
        return send("GET", "/polls/" + pollId, null);
    }

    @Override
    public JsonNode castBallot(long pollId, String voterId, List<Integer> rankedOptionIds)
            throws ServiceException {
        ObjectNode body = JSON.createObjectNode().put("voter_id", voterId);
        ArrayNode ranking = body.putArray("ranked_option_ids");
        rankedOptionIds.forEach(ranking::add);
        return send("POST", "/polls/" + pollId + "/ballots", body);
    }

    @Override
    public JsonNode getResults(long pollId, String countingMethod) throws ServiceException {
        String method = URLEncoder.encode(countingMethod, StandardCharsets.UTF_8);
        return send("GET", "/polls/" + pollId + "/results?counting_method=" + method, null);
    }

    @Override
    public JsonNode deletePoll(long pollId) throws ServiceException {
        return send("DELETE", "/polls/" + pollId, null);
    }

    /**
     * Sends one request and turns the response into JSON or a {@link ServiceException}.
     *
     * @param method the HTTP method
     * @param path the path and query, starting with {@code /}
     * @param body the JSON body, or null for none
     * @return the parsed response body ({@code null} JSON node if it was empty)
     * @throws ServiceException on a non-2xx status or when the service cannot be reached
     */
    private JsonNode send(String method, String path, JsonNode body) throws ServiceException {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(baseUrl + path))
                .timeout(TIMEOUT)
                .header("Accept", "application/json");
        if (apiKey != null) {
            request.header(API_KEY_HEADER, apiKey);
        }
        if (body == null) {
            request.method(method, HttpRequest.BodyPublishers.noBody());
        } else {
            request.header("Content-Type", "application/json")
                    .method(method, HttpRequest.BodyPublishers.ofString(body.toString(),
                            StandardCharsets.UTF_8));
        }

        HttpResponse<String> response;
        try {
            response = http.send(request.build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new ServiceException(ServiceException.NO_RESPONSE,
                    "could not reach the poll service at " + baseUrl + " (" + e + ")", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ServiceException(ServiceException.NO_RESPONSE,
                    "interrupted while calling the poll service", e);
        }

        int status = response.statusCode();
        JsonNode json = parseOrNull(response.body());
        if (status >= 200 && status < 300) {
            return json == null ? JSON.nullNode() : json;
        }
        throw new ServiceException(status, errorMessage(json, response.body()));
    }

    /**
     * Picks the most useful error text: the service's {@code message} field, else its
     * {@code error} field, else the raw body, else a generic description.
     */
    private static String errorMessage(JsonNode json, String rawBody) {
        if (json != null && json.hasNonNull("message") && !json.get("message").asText().isBlank()) {
            return json.get("message").asText();
        }
        if (json != null && json.hasNonNull("error")) {
            return json.get("error").asText();
        }
        return rawBody == null || rawBody.isBlank() ? "request failed" : rawBody.strip();
    }

    private static JsonNode parseOrNull(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        try {
            return JSON.readTree(text);
        } catch (JsonProcessingException notJson) {
            return null;
        }
    }

    private static String stripTrailingSlashes(String url) {
        String trimmed = url.strip();
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed;
    }
}
