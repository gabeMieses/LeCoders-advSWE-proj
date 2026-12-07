package com.lecoders.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.lecoders.client.InstanceStore.Registration;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BiFunction;

/**
 * The election simulator's command-line interface: parses a command, calls the poll service
 * through {@link PollService}, and prints the outcome.
 *
 * <p>Every run acts as one client instance, chosen with {@code --instance} (default
 * {@code default}). An instance registers once with {@code register}; its key is kept by
 * {@link InstanceStore} and sent on every later command. The service URL comes from
 * {@code --url}, else the {@code POLL_SERVICE_URL} environment variable, else
 * {@code http://localhost:8080}.
 *
 * <p>{@link #run} returns the process exit code: {@link #OK}, {@link #FAILED} when the service
 * rejected a request or could not be reached, or {@link #USAGE} for a bad command line.
 *
 * <p>AI-generated with Claude Code (Opus 5.5); reviewed and tested by Jason Dixon.
 */
public class PollClientCli {

    /** Exit code: the command succeeded. */
    public static final int OK = 0;
    /** Exit code: the service rejected the request, could not be reached, or local state failed. */
    public static final int FAILED = 1;
    /** Exit code: the command line was invalid; nothing was sent. */
    public static final int USAGE = 2;

    static final String DEFAULT_URL = "http://localhost:8080";
    static final String DEFAULT_INSTANCE = "default";
    static final String DEFAULT_CLIENT_NAME = "Election Simulator";
    static final String DEFAULT_METHOD = "ranked_choice";
    static final List<String> COUNTING_METHODS = List.of("plurality", "ranked_choice", "borda");

    static final int MAX_SIMULATED_BALLOTS = 10_000;

    private static final Set<String> GLOBAL_OPTIONS = Set.of("instance", "url");

    private final Map<String, String> env;
    private final Path defaultHome;
    private final PrintStream out;
    private final PrintStream err;
    private final BiFunction<String, String, PollService> connector;

    /**
     * Creates the command-line interface.
     *
     * @param env environment variables ({@code POLL_SERVICE_URL}, {@code POLL_CLIENT_HOME})
     * @param defaultHome where instance files go when {@code POLL_CLIENT_HOME} is not set
     * @param out where results are printed
     * @param err where errors and warnings are printed
     * @param connector makes a {@link PollService} for a base URL and API key (key may be null)
     */
    public PollClientCli(Map<String, String> env, Path defaultHome, PrintStream out,
            PrintStream err, BiFunction<String, String, PollService> connector) {
        this.env = Map.copyOf(env);
        this.defaultHome = defaultHome;
        this.out = out;
        this.err = err;
        this.connector = connector;
    }

    /**
     * Runs one command.
     *
     * @param args the command line, such as {@code create "Lunch?" Tacos Pizza}
     * @return the exit code
     */
    public int run(String... args) {
        try {
            return dispatch(CommandLine.parse(args));
        } catch (UsageException e) {
            err.println("Error: " + e.getMessage());
            err.println("Run 'poll-client help' to see every command.");
            return USAGE;
        } catch (ServiceException e) {
            // "Error 400: message", or "Error: message" when the service never answered.
            String status = e.status() == ServiceException.NO_RESPONSE ? "" : " " + e.status();
            err.println("Error" + status + ": " + e.getMessage());
            return FAILED;
        } catch (IOException e) {
            err.println("Error: " + e.getMessage());
            return FAILED;
        }
    }

    private int dispatch(CommandLine line) throws UsageException, ServiceException, IOException {
        switch (line.command()) {
            case "", "help" -> {
                printHelp();
                return line.command().isEmpty() ? USAGE : OK;
            }
            case "register" -> register(line);
            case "whoami" -> whoami(line);
            case "create" -> create(line);
            case "show" -> show(line);
            case "vote" -> vote(line);
            case "results" -> results(line);
            case "delete" -> delete(line);
            case "simulate" -> {
                return simulate(line);
            }
            case "compare" -> compare(line);
            default -> throw new UsageException("unknown command '" + line.command() + "'");
        }
        return OK;
    }

    // ---- commands ---------------------------------------------------------------------------

    private void register(CommandLine line) throws UsageException, ServiceException, IOException {
        line.requireOnlyOptions(with("name"));
        line.requireArgumentCount(0, 0, "register [--name NAME]");
        String instance = instance(line);
        String url = serviceUrl(line);
        JsonNode response = connector.apply(url, null)
                .register(line.option("name", DEFAULT_CLIENT_NAME));
        Registration registration = new Registration(response.path("client_id").asLong(),
                response.path("client_name").asText(), response.path("api_key").asText(), url);
        Path file = store().save(instance, registration);
        out.printf("Registered instance '%s' as client %d (%s) with %s%n", instance,
                registration.clientId(), registration.clientName(), url);
        out.println("API key saved to " + file);
    }

    private void whoami(CommandLine line) throws UsageException, IOException {
        line.requireOnlyOptions(GLOBAL_OPTIONS);
        line.requireArgumentCount(0, 0, "whoami");
        String instance = instance(line);
        Registration registration = requireRegistration(instance);
        out.printf("Instance '%s' is client %d (%s), registered with %s%n", instance,
                registration.clientId(), registration.clientName(), registration.serviceUrl());
        out.println("Calls go to " + serviceUrl(line));
    }

    private void create(CommandLine line) throws UsageException, ServiceException, IOException {
        line.requireOnlyOptions(with("method", "closes"));
        line.requireArgumentCount(3, Integer.MAX_VALUE,
                "create [--method METHOD] [--closes TIME] QUESTION OPTION OPTION [OPTION...]");
        List<String> args = line.arguments();
        String method = line.option("method", DEFAULT_METHOD);
        JsonNode created = service(line).createPoll(args.get(0), args.subList(1, args.size()),
                method, line.option("closes", null));
        out.printf("Created poll %d: %s%n", created.path("poll_id").asLong(), args.get(0));
        JsonNode ids = created.path("option_ids");
        for (int i = 0; i < ids.size(); i++) {
            out.printf("  %d  %s%n", ids.get(i).asInt(), args.get(i + 1));
        }
        out.printf("Counting method: %s, closes: %s%n", method,
                closingText(created.path("closing_time")));
    }

    private void show(CommandLine line) throws UsageException, ServiceException, IOException {
        line.requireOnlyOptions(GLOBAL_OPTIONS);
        line.requireArgumentCount(1, 1, "show POLL_ID");
        JsonNode poll = service(line).getPoll(pollId(line.arguments().get(0)));
        out.printf("Poll %d: %s%n", poll.path("poll_id").asLong(), poll.path("question").asText());
        for (JsonNode option : poll.path("options")) {
            out.printf("  %d  %s%n", option.path("option_id").asInt(),
                    option.path("text").asText());
        }
        out.printf("Counting method: %s, closes: %s, status: %s%n",
                poll.path("counting_method").asText(), closingText(poll.path("closing_time")),
                poll.path("closed").asBoolean() ? "closed" : "open");
        out.println(poll.path("is_owner").asBoolean()
                ? "This instance created the poll and may delete it."
                : "Another instance created this poll; only it may delete it.");
    }

    private void vote(CommandLine line) throws UsageException, ServiceException, IOException {
        line.requireOnlyOptions(GLOBAL_OPTIONS);
        line.requireArgumentCount(3, Integer.MAX_VALUE,
                "vote POLL_ID VOTER_ID OPTION_ID [OPTION_ID...]   (most preferred first)");
        List<String> args = line.arguments();
        long pollId = pollId(args.get(0));
        List<Integer> ranking = new ArrayList<>();
        for (String optionId : args.subList(2, args.size())) {
            ranking.add(optionId(optionId));
        }
        JsonNode ballot = service(line).castBallot(pollId, args.get(1), ranking);
        out.printf("Ballot %d recorded for voter %s on poll %d: %s%n",
                ballot.path("ballot_id").asLong(), args.get(1), pollId, ranking);
    }

    private void results(CommandLine line) throws UsageException, ServiceException, IOException {
        line.requireOnlyOptions(GLOBAL_OPTIONS);
        line.requireArgumentCount(1, 2, "results POLL_ID [plurality|ranked_choice|borda]");
        long pollId = pollId(line.arguments().get(0));
        PollService service = service(line);
        JsonNode poll = service.getPoll(pollId);
        String method = line.arguments().size() == 2 ? line.arguments().get(1)
                : poll.path("counting_method").asText(DEFAULT_METHOD);
        JsonNode result = service.getResults(pollId, method);
        printResult(PollView.of(poll), result);
    }

    private void delete(CommandLine line) throws UsageException, ServiceException, IOException {
        line.requireOnlyOptions(GLOBAL_OPTIONS);
        line.requireArgumentCount(1, 1, "delete POLL_ID");
        JsonNode deleted = service(line).deletePoll(pollId(line.arguments().get(0)));
        out.printf("Deleted poll %d and its %d ballot(s).%n", deleted.path("poll_id").asLong(),
                deleted.path("ballots_deleted").asInt());
    }

    /**
     * Casts {@code COUNT} random ballots from simulated voters. Returns {@link #FAILED} if any
     * ballot was rejected, and stops early if the service cannot be reached.
     */
    private int simulate(CommandLine line) throws UsageException, ServiceException, IOException {
        line.requireOnlyOptions(with("seed", "weights", "max-rank", "voter-prefix"));
        line.requireArgumentCount(2, 2, "simulate POLL_ID COUNT [--seed N] [--weights W,W,...]"
                + " [--max-rank K] [--voter-prefix P]");
        long pollId = pollId(line.arguments().get(0));
        int count = positiveInt(line.arguments().get(1), "COUNT");
        if (count > MAX_SIMULATED_BALLOTS) {
            throw new UsageException("COUNT must be at most " + MAX_SIMULATED_BALLOTS);
        }
        String seedText = line.option("seed", null);
        long seed = seedText == null ? ThreadLocalRandom.current().nextLong()
                : longValue(seedText, "--seed");
        // A fresh prefix per run, so running simulate twice never reuses a voter id.
        String runId = Long.toHexString(ThreadLocalRandom.current().nextLong() & 0xffffffL);
        String prefix = line.option("voter-prefix", "sim-" + runId + "-");

        PollService service = service(line);
        JsonNode pollJson = service.getPoll(pollId);
        if (pollJson.path("closed").asBoolean()) {
            // Refused here, before sending anything, so there is no HTTP status to show.
            err.println("Error: poll " + pollId + " is closed; no ballots can be cast");
            return FAILED;
        }
        PollView poll = PollView.of(pollJson);
        int optionCount = poll.optionIds().size();
        int maxRank = positiveInt(line.option("max-rank", Integer.toString(optionCount)),
                "--max-rank");
        BallotGenerator generator = new BallotGenerator(seed);
        String weightsText = line.option("weights", null);
        List<Double> weights = weightsText == null ? generator.randomWeights(optionCount)
                : weights(weightsText, optionCount);

        out.printf("Simulating %d voter(s) on poll %d (seed %d, voter ids %s1..%s%d)%n", count,
                pollId, seed, prefix, prefix, count);
        for (int optionId : poll.optionIds()) {
            out.printf("  %-28s popularity %.2f%n", poll.name(optionId), weights.get(optionId));
        }
        int accepted = 0;
        List<String> rejections = new ArrayList<>();
        for (int i = 1; i <= count; i++) {
            try {
                service.castBallot(pollId, prefix + i, generator.ranking(weights, maxRank));
                accepted++;
            } catch (ServiceException e) {
                if (e.status() == ServiceException.NO_RESPONSE) {
                    throw e;
                }
                rejections.add(prefix + i + ": " + e.describe());
            }
        }
        out.printf("Cast %d ballot(s): %d accepted, %d rejected.%n", count, accepted,
                rejections.size());
        rejections.stream().limit(5).forEach(reason -> err.println("  rejected " + reason));
        return rejections.isEmpty() ? OK : FAILED;
    }

    /** Counts the poll with all three methods and says whether the winner changes. */
    private void compare(CommandLine line) throws UsageException, ServiceException, IOException {
        line.requireOnlyOptions(GLOBAL_OPTIONS);
        line.requireArgumentCount(1, 1, "compare POLL_ID");
        long pollId = pollId(line.arguments().get(0));
        PollService service = service(line);
        PollView poll = PollView.of(service.getPoll(pollId));
        Map<String, JsonNode> results = new LinkedHashMap<>();
        for (String method : COUNTING_METHODS) {
            results.put(method, service.getResults(pollId, method));
        }

        JsonNode any = results.get(COUNTING_METHODS.get(0));
        out.printf("Poll %d: %s%n", poll.pollId(), poll.question());
        out.printf("%d ballot(s), %s%n", any.path("total_ballots").asInt(),
                any.path("closed").asBoolean() ? "poll closed (final)" : "voting still open");
        out.printf("  %-15s %-30s %s%n", "METHOD", "WINNER", "SCORES");
        for (Map.Entry<String, JsonNode> entry : results.entrySet()) {
            out.printf("  %-15s %-30s %s%n", entry.getKey(), poll.outcome(entry.getValue()),
                    scores(poll, entry.getValue()));
        }

        if (any.path("total_ballots").asInt() == 0) {
            out.println("No ballots yet, so there is nothing to compare.");
            return;
        }
        Set<List<Integer>> distinctWinners = new HashSet<>();
        results.values().forEach(result -> distinctWinners.add(PollView.winners(result)));
        out.println(distinctWinners.size() == 1
                ? "All three methods agree: " + poll.outcome(any) + "."
                : "The counting method changes the outcome.");
    }

    private static String scores(PollView poll, JsonNode result) {
        String text = roundCounts(poll, result.path("counts"));
        int rounds = result.path("rounds").size();
        return rounds > 1 ? text + " (after " + rounds + " rounds)" : text;
    }

    // ---- output -----------------------------------------------------------------------------

    private void printResult(PollView poll, JsonNode result) {
        String method = result.path("counting_method").asText();
        out.printf("Poll %d: %s%n", poll.pollId(), poll.question());
        out.printf("Counted by %s: %d ballot(s), %s%n", method,
                result.path("total_ballots").asInt(),
                result.path("closed").asBoolean() ? "poll closed (final)" : "voting still open");
        out.println("Winner: " + poll.outcome(result));
        String unit = "borda".equals(method) ? "point" : "vote";
        JsonNode counts = result.path("counts");
        for (int optionId : poll.optionIds()) {
            JsonNode count = counts.path(Integer.toString(optionId));
            out.printf("  %-28s %s%n", poll.name(optionId),
                    count.isNumber() ? amount(count.asInt(), unit) : "eliminated");
        }
        for (JsonNode round : result.path("rounds")) {
            JsonNode eliminated = round.path("eliminated_option_id");
            out.printf("  Round %d: %s; %s%n", round.path("round").asInt(),
                    roundCounts(poll, round.path("counts")),
                    eliminated.isIntegralNumber() ? "eliminated " + poll.name(eliminated.asInt())
                            : "no elimination");
        }
    }

    private static String roundCounts(PollView poll, JsonNode counts) {
        List<String> parts = new ArrayList<>();
        for (int optionId : poll.optionIds()) {
            JsonNode count = counts.path(Integer.toString(optionId));
            if (count.isNumber()) {
                parts.add(poll.name(optionId) + " " + count.asInt());
            }
        }
        return String.join(", ", parts);
    }

    private static String amount(int count, String unit) {
        return count + " " + unit + (count == 1 ? "" : "s");
    }

    private static String closingText(JsonNode closingTime) {
        return closingTime.isTextual() ? closingTime.asText() : "never";
    }

    private void printHelp() {
        out.println("""
                poll-client: election simulator for the LeCoders poll service

                Usage: poll-client [--instance NAME] [--url URL] COMMAND [ARGS...]

                Commands:
                  register [--name NAME]          register this instance and save its API key
                  whoami                          show this instance's registration
                  create [--method M] [--closes TIME] QUESTION OPTION OPTION [OPTION...]
                                                  create a poll (M: plurality, ranked_choice,
                                                  borda; TIME: ISO-8601 with zone)
                  show POLL_ID                    show a poll's question, options and status
                  vote POLL_ID VOTER_ID OPTION_ID [OPTION_ID...]
                                                  cast one ranked ballot, most preferred first
                  results POLL_ID [METHOD]        count the ballots with one method
                  simulate POLL_ID COUNT [--seed N] [--weights W,W,...] [--max-rank K]
                                                  cast COUNT random ballots from simulated
                                                  voters; W = popularity per option
                  compare POLL_ID                 count with all three methods and show
                                                  whether the winner changes
                  delete POLL_ID                  delete a poll this instance created
                  help                            show this help

                Options:
                  --instance NAME   which client instance to act as (default: default)
                  --url URL         service base URL (default: $POLL_SERVICE_URL, else
                                    http://localhost:8080)

                Instance keys are stored in $POLL_CLIENT_HOME (default: ~/.poll-client).""");
    }

    // ---- helpers ----------------------------------------------------------------------------

    private PollService service(CommandLine line) throws UsageException, IOException {
        String instance = instance(line);
        Registration registration = requireRegistration(instance);
        String url = serviceUrl(line);
        if (!registration.serviceUrl().isEmpty() && !registration.serviceUrl().equals(url)) {
            err.printf("Warning: instance '%s' registered with %s but is calling %s;"
                    + " if requests fail with 401, register again.%n",
                    instance, registration.serviceUrl(), url);
        }
        return connector.apply(url, registration.apiKey());
    }

    private Registration requireRegistration(String instance) throws IOException {
        Optional<Registration> registration = store().load(instance);
        if (registration.isEmpty()) {
            throw new IOException("instance '" + instance + "' has not registered yet. Run: "
                    + "poll-client --instance " + instance + " register");
        }
        return registration.get();
    }

    private InstanceStore store() {
        String home = env.get("POLL_CLIENT_HOME");
        return new InstanceStore(home == null || home.isBlank() ? defaultHome : Path.of(home));
    }

    private static String instance(CommandLine line) throws UsageException {
        String instance = line.option("instance", DEFAULT_INSTANCE);
        if (!InstanceStore.isValidName(instance)) {
            throw new UsageException("--instance must be 1 to 40 letters, digits, _ or -");
        }
        return instance;
    }

    private String serviceUrl(CommandLine line) {
        String fromEnv = env.get("POLL_SERVICE_URL");
        return line.option("url",
                fromEnv == null || fromEnv.isBlank() ? DEFAULT_URL : fromEnv.strip());
    }

    private static long pollId(String text) throws UsageException {
        try {
            return Long.parseLong(text);
        } catch (NumberFormatException e) {
            throw new UsageException("poll id must be a whole number: " + text, e);
        }
    }

    private static int optionId(String text) throws UsageException {
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException e) {
            throw new UsageException("option id must be a whole number: " + text, e);
        }
    }

    private static int positiveInt(String text, String what) throws UsageException {
        try {
            int value = Integer.parseInt(text);
            if (value < 1) {
                throw new UsageException(what + " must be at least 1: " + text);
            }
            return value;
        } catch (NumberFormatException e) {
            throw new UsageException(what + " must be a whole number: " + text, e);
        }
    }

    private static long longValue(String text, String what) throws UsageException {
        try {
            return Long.parseLong(text);
        } catch (NumberFormatException e) {
            throw new UsageException(what + " must be a whole number: " + text, e);
        }
    }

    private static List<Double> weights(String text, int optionCount) throws UsageException {
        String[] parts = text.split(",", -1);
        if (parts.length != optionCount) {
            throw new UsageException("--weights needs one number per option (" + optionCount
                    + "), got: " + text);
        }
        List<Double> weights = new ArrayList<>();
        for (String part : parts) {
            double weight;
            try {
                weight = Double.parseDouble(part.strip());
            } catch (NumberFormatException e) {
                throw new UsageException("--weights must be numbers: " + text, e);
            }
            if (!Double.isFinite(weight) || weight <= 0) {
                throw new UsageException("--weights must be positive: " + text);
            }
            weights.add(weight);
        }
        return weights;
    }

    private static Set<String> with(String... commandOptions) {
        Set<String> allowed = new HashSet<>(GLOBAL_OPTIONS);
        allowed.addAll(List.of(commandOptions));
        return allowed;
    }
}
