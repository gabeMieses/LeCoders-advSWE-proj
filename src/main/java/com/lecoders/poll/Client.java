package com.lecoders.poll;

/**
 * A registered client program instance. Every instance that calls {@code POST /clients} gets
 * its own id and API key, so the service can tell instances of the same program apart.
 *
 * <p>AI-generated with Claude (Anthropic); reviewed by Aliasgar Sakarwala (as8199).
 *
 * @param id unique client id, assigned in registration order
 * @param name the name the client gave itself when registering, trimmed
 * @param apiKey the client's secret API key, sent in the {@code X-API-Key} header
 */
public record Client(long id, String name, String apiKey) {
}
