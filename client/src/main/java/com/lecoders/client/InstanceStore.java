package com.lecoders.client;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Optional;
import java.util.Properties;
import java.util.regex.Pattern;

/**
 * Remembers each client instance's registration between runs, one file per instance:
 * {@code <home>/<instance>.properties} holding the API key, client id, name and the service
 * URL it was issued by.
 *
 * <p>Separate files are what let several instances run from one machine, each with its own
 * key (for example {@code --instance alice} and {@code --instance bob}). On systems that
 * support it, each file is readable by its owner only, because the key is a secret.
 *
 * <p>AI-generated with Claude Code (Opus 5.5); reviewed and tested by Jason Dixon.
 */
public class InstanceStore {

    /** Allowed instance names: they become file names, so no paths or odd characters. */
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_-]{1,40}");

    private final Path home;

    /**
     * A saved registration.
     *
     * @param clientId the id the service gave this instance
     * @param clientName the name the instance registered with
     * @param apiKey the instance's API key
     * @param serviceUrl the base URL of the service that issued the key
     */
    public record Registration(long clientId, String clientName, String apiKey,
            String serviceUrl) {
    }

    /**
     * Creates a store in a folder, which is created on the first save.
     *
     * @param home the folder holding the instance files
     */
    public InstanceStore(Path home) {
        this.home = home;
    }

    /**
     * Checks that an instance name can be used as a file name.
     *
     * @param instance the instance name
     * @return true if it is 1 to 40 letters, digits, underscores or hyphens
     */
    public static boolean isValidName(String instance) {
        return instance != null && NAME.matcher(instance).matches();
    }

    /**
     * Saves an instance's registration, replacing any earlier one.
     *
     * @param instance the instance name
     * @param registration what the service returned when the instance registered
     * @return the file it was written to
     * @throws IOException if the file cannot be written
     */
    public Path save(String instance, Registration registration) throws IOException {
        requireValidName(instance);
        Files.createDirectories(home);
        Properties properties = new Properties();
        properties.setProperty("client_id", Long.toString(registration.clientId()));
        properties.setProperty("client_name", registration.clientName());
        properties.setProperty("api_key", registration.apiKey());
        properties.setProperty("service_url", registration.serviceUrl());
        Path file = fileFor(instance);
        try (OutputStream out = Files.newOutputStream(file)) {
            properties.store(out, "Poll client instance '" + instance + "' (keep this key secret)");
        }
        restrictToOwner(file);
        return file;
    }

    /**
     * Loads an instance's registration.
     *
     * @param instance the instance name
     * @return the registration, or empty if the instance has not registered
     * @throws IOException if the file exists but cannot be read or is incomplete
     */
    public Optional<Registration> load(String instance) throws IOException {
        requireValidName(instance);
        Path file = fileFor(instance);
        if (!Files.exists(file)) {
            return Optional.empty();
        }
        Properties properties = new Properties();
        try (InputStream in = Files.newInputStream(file)) {
            properties.load(in);
        }
        String apiKey = properties.getProperty("api_key");
        if (apiKey == null || apiKey.isBlank()) {
            throw new IOException(file + " has no api_key; run register again");
        }
        long clientId;
        try {
            clientId = Long.parseLong(properties.getProperty("client_id", "0"));
        } catch (NumberFormatException e) {
            throw new IOException(file + " has an invalid client_id; run register again", e);
        }
        return Optional.of(new Registration(clientId, properties.getProperty("client_name", ""),
                apiKey, properties.getProperty("service_url", "")));
    }

    /**
     * Returns where an instance's registration is (or would be) stored.
     *
     * @param instance the instance name
     * @return the file path
     */
    public Path fileFor(String instance) {
        return home.resolve(instance + ".properties");
    }

    private static void requireValidName(String instance) {
        if (!isValidName(instance)) {
            throw new IllegalArgumentException("invalid instance name: " + instance);
        }
    }

    private static void restrictToOwner(Path file) throws IOException {
        // Windows file systems have no POSIX permissions; there the file keeps the defaults.
        if (file.getFileSystem().supportedFileAttributeViews().contains("posix")) {
            Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("rw-------"));
        }
    }
}
