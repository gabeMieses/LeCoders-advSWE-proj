package com.lecoders.client;

import static com.lecoders.client.PollViewTest.json;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.lecoders.client.InstanceStore.Registration;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Unit tests for {@link PollClientCli} with the poll service replaced by a Mockito mock: each
 * command calls the right {@link PollService} method with the right arguments, prints the
 * outcome, and returns the right exit code. Instance keys go to a temporary folder.
 *
 * <p>AI-generated with Claude Code (Opus 5.5); reviewed and tested by Jason Dixon.
 */
@ExtendWith(MockitoExtension.class)
class PollClientCliTest {

    static final String POLL_JSON = """
            {"poll_id":5,"question":"Next map?","options":[
              {"option_id":0,"text":"Dust"},{"option_id":1,"text":"Inferno"},
              {"option_id":2,"text":"Nuke"}],
             "counting_method":"ranked_choice","closing_time":null,"closed":false,
             "is_owner":true}""";

    @TempDir
    Path home;

    @Mock
    PollService service;

    /** Every (url, apiKey) pair the CLI connected with, in order. */
    final List<String> connections = new ArrayList<>();

    private final ByteArrayOutputStream outBytes = new ByteArrayOutputStream();
    private final ByteArrayOutputStream errBytes = new ByteArrayOutputStream();
    private PollClientCli cli;

    @BeforeEach
    void setUp() {
        cli = cliWithEnv(Map.of());
    }

    PollClientCli cliWithEnv(Map<String, String> env) {
        return new PollClientCli(env, home,
                new PrintStream(outBytes, true, StandardCharsets.UTF_8),
                new PrintStream(errBytes, true, StandardCharsets.UTF_8),
                (url, key) -> {
                    connections.add(url + " " + key);
                    return service;
                });
    }

    String out() {
        return outBytes.toString(StandardCharsets.UTF_8);
    }

    String err() {
        return errBytes.toString(StandardCharsets.UTF_8);
    }

    void registerInstance(String instance, String key) throws IOException {
        new InstanceStore(home).save(instance,
                new Registration(1, "Sim", key, PollClientCli.DEFAULT_URL));
    }

    @Nested
    class Register {

        @Test
        void savesKeyAndPrintsClientId() throws Exception {
            when(service.register("Election Simulator")).thenReturn(json(
                    "{\"client_id\":4,\"client_name\":\"Election Simulator\",\"api_key\":\"k4\"}"));

            int code = cli.run("--instance", "alice", "register");

            assertThat(code).isEqualTo(PollClientCli.OK);
            assertThat(connections).containsExactly("http://localhost:8080 null");
            assertThat(new InstanceStore(home).load("alice").orElseThrow().apiKey())
                    .isEqualTo("k4");
            assertThat(out()).contains("Registered instance 'alice' as client 4");
        }

        @Test
        void usesNameOptionAndUrlFromEnvironment() throws Exception {
            when(service.register("Laptop B")).thenReturn(json(
                    "{\"client_id\":2,\"client_name\":\"Laptop B\",\"api_key\":\"kb\"}"));

            int code = cliWithEnv(Map.of("POLL_SERVICE_URL", "https://cloud.example"))
                    .run("register", "--name", "Laptop B");

            assertThat(code).isEqualTo(PollClientCli.OK);
            assertThat(connections).containsExactly("https://cloud.example null");
            assertThat(new InstanceStore(home).load("default").orElseThrow().serviceUrl())
                    .isEqualTo("https://cloud.example");
        }

        @Test
        void homeFromEnvironment_isUsedForKeyFile(@TempDir Path otherHome) throws Exception {
            when(service.register(any())).thenReturn(json(
                    "{\"client_id\":2,\"client_name\":\"S\",\"api_key\":\"kb\"}"));

            cliWithEnv(Map.of("POLL_CLIENT_HOME", otherHome.toString())).run("register");

            assertThat(new InstanceStore(otherHome).load("default")).isPresent();
        }

        @Test
        void serviceRejects_returnsFailedAndSavesNothing() throws Exception {
            when(service.register("Election Simulator"))
                    .thenThrow(new ServiceException(400, "client_name is required"));

            int code = cli.run("register");

            assertThat(code).isEqualTo(PollClientCli.FAILED);
            assertThat(err()).contains("Error 400: client_name is required");
            assertThat(new InstanceStore(home).load("default")).isEmpty();
        }
    }

    @Nested
    class CommandsNeedingRegistration {

        @BeforeEach
        void register() throws IOException {
            registerInstance("default", "key-default");
        }

        @Test
        void whoami_showsRegistration() {
            int code = cli.run("whoami");

            assertThat(code).isEqualTo(PollClientCli.OK);
            assertThat(out()).contains("Instance 'default' is client 1 (Sim)")
                    .contains("Calls go to http://localhost:8080");
        }

        @Test
        void create_sendsQuestionOptionsDefaultMethodAndPrintsIds() throws Exception {
            when(service.createPoll("Next map?", List.of("Dust", "Inferno"), "ranked_choice",
                    null)).thenReturn(json("{\"poll_id\":5,\"option_ids\":[0,1],"
                    + "\"closing_time\":null}"));

            int code = cli.run("create", "Next map?", "Dust", "Inferno");

            assertThat(code).isEqualTo(PollClientCli.OK);
            assertThat(connections).containsExactly("http://localhost:8080 key-default");
            assertThat(out()).contains("Created poll 5: Next map?").contains("  0  Dust")
                    .contains("  1  Inferno").contains("closes: never");
        }

        @Test
        void create_passesMethodAndClosingTime() throws Exception {
            when(service.createPoll("Q?", List.of("A", "B"), "borda", "2030-01-01T00:00:00Z"))
                    .thenReturn(json("{\"poll_id\":6,\"option_ids\":[0,1],"
                            + "\"closing_time\":\"2030-01-01T00:00:00Z\"}"));

            int code = cli.run("create", "--method", "borda", "--closes",
                    "2030-01-01T00:00:00Z", "Q?", "A", "B");

            assertThat(code).isEqualTo(PollClientCli.OK);
            assertThat(out()).contains("Counting method: borda, closes: 2030-01-01T00:00:00Z");
        }

        @Test
        void create_tooFewOptions_isUsageErrorAndSendsNothing() {
            int code = cli.run("create", "Q?", "OnlyOne");

            assertThat(code).isEqualTo(PollClientCli.USAGE);
            assertThat(err()).contains("usage: create");
            verifyNoInteractions(service);
        }

        @Test
        void show_printsOptionsStatusAndOwnership() throws Exception {
            when(service.getPoll(5)).thenReturn(json(POLL_JSON));

            int code = cli.run("show", "5");

            assertThat(code).isEqualTo(PollClientCli.OK);
            assertThat(out()).contains("Poll 5: Next map?").contains("  2  Nuke")
                    .contains("status: open").contains("This instance created the poll");
        }

        @Test
        void show_pollOfAnotherInstanceThatIsClosed() throws Exception {
            when(service.getPoll(5)).thenReturn(json(POLL_JSON
                    .replace("\"closed\":false", "\"closed\":true")
                    .replace("\"closing_time\":null", "\"closing_time\":\"2026-01-01T00:00:00Z\"")
                    .replace("\"is_owner\":true", "\"is_owner\":false")));

            cli.run("show", "5");

            assertThat(out()).contains("closes: 2026-01-01T00:00:00Z, status: closed")
                    .contains("Another instance created this poll");
        }

        @Test
        void show_nonNumericId_isUsageError() {
            int code = cli.run("show", "abc");

            assertThat(code).isEqualTo(PollClientCli.USAGE);
            assertThat(err()).contains("poll id must be a whole number: abc");
            verifyNoInteractions(service);
        }

        @Test
        void vote_sendsRankingInOrder() throws Exception {
            when(service.castBallot(5, "alice", List.of(2, 0))).thenReturn(json(
                    "{\"ballot_id\":9}"));

            int code = cli.run("vote", "5", "alice", "2", "0");

            assertThat(code).isEqualTo(PollClientCli.OK);
            assertThat(out()).contains("Ballot 9 recorded for voter alice on poll 5: [2, 0]");
        }

        @Test
        void vote_nonNumericOption_isUsageError() {
            int code = cli.run("vote", "5", "alice", "1.5");

            assertThat(code).isEqualTo(PollClientCli.USAGE);
            assertThat(err()).contains("option id must be a whole number: 1.5");
            verifyNoInteractions(service);
        }

        @Test
        void vote_rejectedByService_printsStatusAndMessage() throws Exception {
            when(service.castBallot(5, "alice", List.of(0))).thenThrow(new ServiceException(400,
                    "voter alice has already voted on this poll"));

            int code = cli.run("vote", "5", "alice", "0");

            assertThat(code).isEqualTo(PollClientCli.FAILED);
            assertThat(err()).contains("Error 400: voter alice has already voted on this poll");
        }

        @Test
        void results_defaultsToPollsMethodAndShowsRounds() throws Exception {
            when(service.getPoll(5)).thenReturn(json(POLL_JSON));
            when(service.getResults(5, "ranked_choice")).thenReturn(json("""
                    {"poll_id":5,"counting_method":"ranked_choice","winning_option_id":1,
                     "tied_option_ids":[],"counts":{"0":2,"1":3},"total_ballots":5,
                     "rounds":[
                       {"round":1,"counts":{"0":2,"1":2,"2":1},"eliminated_option_id":2},
                       {"round":2,"counts":{"0":2,"1":3},"eliminated_option_id":null}],
                     "closed":false}"""));

            int code = cli.run("results", "5");

            assertThat(code).isEqualTo(PollClientCli.OK);
            assertThat(out()).contains("Counted by ranked_choice: 5 ballot(s), voting still open")
                    .contains("Winner: Inferno (1)")
                    .containsPattern("Nuke \\(2\\) +eliminated")
                    .containsPattern("Inferno \\(1\\) +3 votes")
                    .contains("Round 1: Dust (0) 2, Inferno (1) 2, Nuke (2) 1; eliminated Nuke (2)")
                    .contains("Round 2: Dust (0) 2, Inferno (1) 3; no elimination");
        }

        @Test
        void results_withMethodArgument_showsBordaPoints() throws Exception {
            when(service.getPoll(5)).thenReturn(json(POLL_JSON));
            when(service.getResults(5, "borda")).thenReturn(json("""
                    {"counting_method":"borda","winning_option_id":null,"tied_option_ids":[0,1],
                     "counts":{"0":4,"1":4,"2":1},"total_ballots":3,"rounds":[],
                     "closed":true}"""));

            cli.run("results", "5", "borda");

            assertThat(out()).contains("poll closed (final)")
                    .contains("Winner: tie: Dust (0), Inferno (1)")
                    .containsPattern("Dust \\(0\\) +4 points")
                    .containsPattern("Nuke \\(2\\) +1 point\\n");
        }

        @Test
        void delete_printsBallotCount() throws Exception {
            when(service.deletePoll(5)).thenReturn(json("{\"poll_id\":5,\"ballots_deleted\":3}"));

            int code = cli.run("delete", "5");

            assertThat(code).isEqualTo(PollClientCli.OK);
            assertThat(out()).contains("Deleted poll 5 and its 3 ballot(s).");
        }

        @Test
        void delete_notOwner_printsServiceRefusal() throws Exception {
            when(service.deletePoll(5)).thenThrow(new ServiceException(401,
                    "only the client program that created the poll may delete it"));

            int code = cli.run("delete", "5");

            assertThat(code).isEqualTo(PollClientCli.FAILED);
            assertThat(err()).contains(
                    "Error 401: only the client program that created the poll may delete it");
        }

        @Test
        void otherServiceUrl_warnsThatKeyMayNotWork() throws Exception {
            when(service.deletePoll(5)).thenReturn(json("{\"poll_id\":5,\"ballots_deleted\":0}"));

            cli.run("--url", "https://cloud.example", "delete", "5");

            assertThat(connections).containsExactly("https://cloud.example key-default");
            assertThat(err()).contains("registered with http://localhost:8080 but is calling "
                    + "https://cloud.example");
        }

        @Test
        void differentInstance_usesItsOwnKey() throws Exception {
            registerInstance("bob", "key-bob");
            when(service.getPoll(5)).thenReturn(json(POLL_JSON));

            cli.run("--instance", "bob", "show", "5");

            assertThat(connections).containsExactly("http://localhost:8080 key-bob");
        }
    }

    @Nested
    class Errors {

        @Test
        void notRegistered_explainsHowToRegister() {
            int code = cli.run("--instance", "carol", "show", "5");

            assertThat(code).isEqualTo(PollClientCli.FAILED);
            assertThat(err()).contains("instance 'carol' has not registered yet")
                    .contains("poll-client --instance carol register");
            verifyNoInteractions(service);
        }

        @Test
        void invalidInstanceName_isUsageError() {
            int code = cli.run("--instance", "../x", "whoami");

            assertThat(code).isEqualTo(PollClientCli.USAGE);
            assertThat(err()).contains("--instance must be 1 to 40 letters");
        }

        @Test
        void unknownCommand_isUsageError() {
            int code = cli.run("frobnicate");

            assertThat(code).isEqualTo(PollClientCli.USAGE);
            assertThat(err()).contains("unknown command 'frobnicate'")
                    .contains("Run 'poll-client help'");
        }

        @Test
        void unknownOption_isUsageError() throws Exception {
            int code = cli.run("delete", "5", "--force", "yes");

            assertThat(code).isEqualTo(PollClientCli.USAGE);
            assertThat(err()).contains("unknown option --force for command 'delete'");
            verify(service, never()).deletePoll(anyLong());
        }

        @Test
        void help_printsCommandsAndSucceeds() {
            assertThat(cli.run("help")).isEqualTo(PollClientCli.OK);
            assertThat(out()).contains("Commands:").contains("register").contains("delete");
        }

        @Test
        void noCommand_printsHelpAsUsageError() {
            assertThat(cli.run()).isEqualTo(PollClientCli.USAGE);
            assertThat(out()).contains("Usage: poll-client");
        }
    }
}
