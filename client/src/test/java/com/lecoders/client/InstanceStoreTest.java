package com.lecoders.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.lecoders.client.InstanceStore.Registration;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Class tests for {@link InstanceStore}: save then load round trips, instances stay separate,
 * and bad names or damaged files are rejected.
 *
 * <p>AI-generated with Claude Code (Opus 5.5); reviewed and tested by Jason Dixon.
 */
class InstanceStoreTest {

    @TempDir
    Path tempDir;

    private Path home;
    private InstanceStore store;

    @BeforeEach
    void setUp() {
        home = tempDir.resolve("poll-client");
        store = new InstanceStore(home);
    }

    @Test
    void load_neverRegistered_isEmpty() throws IOException {
        assertThat(store.load("alice")).isEmpty();
    }

    @Test
    void save_thenLoad_returnsSameRegistration() throws IOException {
        Registration saved = new Registration(4, "Election Simulator", "key-a",
                "http://localhost:8080");

        Path file = store.save("alice", saved);

        assertThat(file).isEqualTo(home.resolve("alice.properties")).exists();
        assertThat(store.load("alice")).contains(saved);
    }

    @Test
    void instances_areStoredSeparately() throws IOException {
        store.save("alice", new Registration(1, "Sim", "key-a", "http://a"));
        store.save("bob", new Registration(2, "Sim", "key-b", "http://a"));

        assertThat(store.load("alice").orElseThrow().apiKey()).isEqualTo("key-a");
        assertThat(store.load("bob").orElseThrow().apiKey()).isEqualTo("key-b");
    }

    @Test
    void save_again_replacesEarlierRegistration() throws IOException {
        store.save("alice", new Registration(1, "Sim", "old-key", "http://a"));
        store.save("alice", new Registration(9, "Sim", "new-key", "http://b"));

        Registration loaded = store.load("alice").orElseThrow();
        assertThat(loaded.apiKey()).isEqualTo("new-key");
        assertThat(loaded.serviceUrl()).isEqualTo("http://b");
    }

    @Test
    void save_makesFileOwnerOnly() throws IOException {
        Path file = store.save("alice", new Registration(1, "Sim", "key", "http://a"));

        assertThat(PosixFilePermissions.toString(Files.getPosixFilePermissions(file)))
                .isEqualTo("rw-------");
    }

    @Test
    void isValidName_acceptsSafeNamesOnly() {
        assertThat(InstanceStore.isValidName("alice")).isTrue();
        assertThat(InstanceStore.isValidName("laptop_B-2")).isTrue();
        assertThat(InstanceStore.isValidName("a".repeat(40))).isTrue();
        assertThat(InstanceStore.isValidName("a".repeat(41))).isFalse();
        assertThat(InstanceStore.isValidName("")).isFalse();
        assertThat(InstanceStore.isValidName(null)).isFalse();
        assertThat(InstanceStore.isValidName("../etc")).isFalse();
        assertThat(InstanceStore.isValidName("has space")).isFalse();
    }

    @Test
    void save_invalidName_isRejected() {
        assertThatThrownBy(() -> store.save("../evil", new Registration(1, "S", "k", "u")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void load_fileWithoutKey_isAnError() throws IOException {
        Files.createDirectories(home);
        Files.writeString(home.resolve("alice.properties"), "client_id=1\n");

        assertThatThrownBy(() -> store.load("alice"))
                .isInstanceOf(IOException.class).hasMessageContaining("no api_key");
    }

    @Test
    void load_fileWithBadClientId_isAnError() throws IOException {
        Files.createDirectories(home);
        Files.writeString(home.resolve("alice.properties"), "api_key=k\nclient_id=abc\n");

        assertThatThrownBy(() -> store.load("alice"))
                .isInstanceOf(IOException.class).hasMessageContaining("invalid client_id");
    }

    @Test
    void load_fileWithOnlyKey_usesDefaultsForTheRest() throws IOException {
        Files.createDirectories(home);
        Files.writeString(home.resolve("alice.properties"), "api_key=k\n");

        assertThat(store.load("alice")).contains(new Registration(0, "", "k", ""));
    }
}
