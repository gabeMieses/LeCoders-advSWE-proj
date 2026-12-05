package com.lecoders.poll;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Registration endpoint that gives every client program instance its own API key.
 *
 * <p>This is how the service tells apart several instances of the same client running at
 * once, on the same or different machines: each instance registers on startup, keeps the
 * key it receives, and sends it in the {@code X-API-Key} header on every later request.
 * Polls record the key that created them (only that key may delete the poll) and ballots
 * record the key that submitted them.
 *
 * <p>AI-generated with Claude (Anthropic); reviewed by Aliasgar Sakarwala (as8199).
 */
@RestController
public class ClientController {

    private final ClientRepository clients;

    /**
     * Creates the controller.
     *
     * @param clients repository that stores registered clients and their keys
     */
    public ClientController(ClientRepository clients) {
        this.clients = clients;
    }

    /**
     * Registers a client instance. No API key is needed: this is how a client gets one.
     *
     * @param body JSON object with the client's {@code client_name}
     * @return the new client's id, its trimmed name and its API key
     */
    @PostMapping("/clients")
    @ResponseStatus(HttpStatus.CREATED)
    public RegisteredClient register(@RequestBody JsonNode body) {
        RegisterClientRequest request = RegisterClientRequest.parse(body);
        Client client = clients.register(request.clientName());
        return new RegisteredClient(client.id(), client.name(), client.apiKey());
    }

    /**
     * Turns a missing or unparseable JSON body into a 400 response with a clear message,
     * matching the poll endpoints.
     *
     * @param response the HTTP response to write the error to
     * @throws IOException if the error response cannot be written
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public void handleUnreadableBody(HttpServletResponse response) throws IOException {
        response.sendError(HttpStatus.BAD_REQUEST.value(),
                "request body is missing or is not valid JSON");
    }

    /**
     * The {@code POST /clients} response body.
     *
     * @param clientId the new client's id
     * @param clientName the client's name, trimmed
     * @param apiKey the client's API key; send it as {@code X-API-Key} on every request
     */
    public record RegisteredClient(
            @JsonProperty("client_id") long clientId,
            @JsonProperty("client_name") String clientName,
            @JsonProperty("api_key") String apiKey) {
    }
}
