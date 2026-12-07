# poll-client: election simulator

A command-line client program for the LeCoders poll service. It runs simulated elections:
create a poll, have simulated voters cast ranked ballots, then count the same ballots with
**plurality**, **ranked choice** and **Borda** side by side to see whether the counting
method changes the winner. Real voters' ballots can be cast one at a time too.

The client is **independent of the service**. It is a separate Maven project, imports
nothing from the service's code (`com.lecoders.poll`), and talks to it only over HTTP
using the endpoints documented in [docs/API.md](../docs/API.md). It would work unchanged
against any other service implementing the same API.

| Command | Endpoint(s) it calls |
|---|---|
| `register` | `POST /clients` |
| `create` | `POST /polls` |
| `show` | `GET /polls/{pollId}` |
| `vote` | `POST /polls/{pollId}/ballots` |
| `simulate` | `GET /polls/{pollId}`, then `POST /polls/{pollId}/ballots` once per simulated voter |
| `results` | `GET /polls/{pollId}`, `GET /polls/{pollId}/results` |
| `compare` | `GET /polls/{pollId}`, `GET /polls/{pollId}/results` once per counting method |
| `delete` | `DELETE /polls/{pollId}` |
| `whoami` | none (reads the saved registration) |

---

## Build

Prerequisites: **Java 17 or newer** and **Maven 3.9+**. The only library is Jackson (JSON),
which Maven downloads; HTTP uses the JDK's built-in `java.net.http.HttpClient`.

```bash
cd client
mvn package            # builds target/poll-client.jar (tests run first)
mvn verify             # also runs the coverage gate, Checkstyle, PMD and SpotBugs
```

`target/poll-client.jar` contains everything it needs. Run it with:

```bash
java -jar target/poll-client.jar help
```

The examples below use a shell alias so the commands read like the help text:

```bash
alias poll-client="java -jar $(pwd)/target/poll-client.jar"
```

---

## Connecting to a service

The client calls the service at, in order of precedence:

1. the `--url URL` option,
2. the `POLL_SERVICE_URL` environment variable,
3. `http://localhost:8080`.

To use a **local** service, start it from the repository root with `mvn spring-boot:run`
and leave the URL alone.

To use the **cloud** deployment, point the client at its public URL:

```bash
export POLL_SERVICE_URL=https://<cloud-run-service-url>
poll-client register
```

The deployed URL is listed in the main README's cloud deployment section once the service is
deployed (issue #38). An API key works only with the service that issued it. If a saved key
was issued by a different URL than the one being called, the client prints a warning, and
the fix is to run `register` again against the new URL.

---

## Client instances and API keys

Every run of the client acts as one **instance**, chosen with `--instance NAME`
(default `default`). An instance registers once with `register`; the service gives it its own
API key, which the client stores in `~/.poll-client/NAME.properties` (or under
`$POLL_CLIENT_HOME` if set), readable only by the file's owner. Every later command sends
that key in the `X-API-Key` header.

- **Several instances on one machine:** use different names, e.g. `--instance alice` and
  `--instance bob`. Each has its own file and key.
- **Instances on different machines:** each machine registers its own instance. They do not
  share keys; they share **poll ids**. One instance creates a poll and tells the others its
  id; any registered instance can then `show` it, vote on it and count it.
- **Who owns a poll:** the instance whose key created it. Only that instance can `delete` it;
  any other instance gets `401`.
- **Voters vs. instances:** the `VOTER_ID` in `vote`, and the generated ids in `simulate`,
  identify people. They are separate from the instance key, so one instance can submit
  ballots for many voters, and each voter can vote once per poll.

---

## Commands

Global options, allowed with every command: `--instance NAME`, `--url URL`. Options may go
before or after the command. A `--` ends options, for a question that starts with `--`.

### `register [--name NAME]`

Registers this instance and saves its key. `NAME` defaults to `Election Simulator`; names
don't have to be unique.

```console
$ poll-client --instance alice register
Registered instance 'alice' as client 1 (Election Simulator) with http://localhost:8080
API key saved to /Users/me/.poll-client/alice.properties
```

Registering an instance again replaces its saved key with a new one.

### `whoami`

Shows the saved registration and which URL calls go to.

### `create [--method METHOD] [--closes TIME] QUESTION OPTION OPTION [OPTION...]`

Creates a poll owned by this instance. Quote arguments that contain spaces.

- `METHOD`: `plurality`, `ranked_choice` (default) or `borda`. The service stores it as the
  poll's intended method; `results` uses it when no method is given.
- `TIME`: when the poll stops accepting ballots, ISO-8601 with a time zone, e.g.
  `2026-12-10T18:00:00Z`. Leave it out for a poll that never closes.

```console
$ poll-client --instance alice create --method borda "Next map?" Dust Inferno Nuke
Created poll 1: Next map?
  0  Dust
  1  Inferno
  2  Nuke
Counting method: borda, closes: never
```

The numbers are the **option ids** that `vote` takes.

### `show POLL_ID`

Shows a poll's question, option ids, method, closing time, whether it is open, and whether
this instance created it. Use it on a poll another instance created to learn its options.

```console
$ poll-client --instance bob show 1
Poll 1: Next map?
  0  Dust
  1  Inferno
  2  Nuke
Counting method: borda, closes: never, status: open
Another instance created this poll; only it may delete it.
```

### `vote POLL_ID VOTER_ID OPTION_ID [OPTION_ID...]`

Casts one ranked ballot, most preferred option first. A ballot may rank only some options.

```console
$ poll-client --instance bob vote 1 v2 1 0
Ballot 2 recorded for voter v2 on poll 1: [1, 0]
```

### `simulate POLL_ID COUNT [--seed N] [--weights W,W,...] [--max-rank K] [--voter-prefix P]`

Casts `COUNT` (1 to 10,000) random ranked ballots from simulated voters.

- Each option has a **popularity**; popular options tend to be ranked higher, but every
  ordering can happen (the Plackett-Luce model). Without `--weights`, popularities are drawn
  at random between 1 and 5. `--weights 5,3,1` gives one number per option, in option-id
  order.
- `--seed N` makes the run repeatable: the same seed gives the same popularities and
  ballots. The seed used is always printed.
- `--max-rank K` makes every ballot rank only its top `K` options (partial ballots), which
  exercises exhausted ballots in ranked-choice counting.
- Voter ids are `sim-<random>-1` to `sim-<random>-COUNT`, with a fresh random part per run, so
  running `simulate` twice adds more voters. `--voter-prefix P` fixes the prefix; reusing one
  on the same poll makes the service reject those voters as having already voted.

```console
$ poll-client --instance alice simulate 2 25 --seed 7
Simulating 25 voter(s) on poll 2 (seed 7, voter ids sim-f0dd3e-1..sim-f0dd3e-25)
  Pepperoni (0)                popularity 3.92
  Mushroom (1)                 popularity 4.00
  Pineapple (2)                popularity 2.39
  Olives (3)                   popularity 4.59
Cast 25 ballot(s): 25 accepted, 0 rejected.
```

The command fails (exit code 1) if any ballot was rejected, and prints the first five
reasons. It stops at once if the service cannot be reached, and casts nothing on a closed poll.

### `results POLL_ID [METHOD]`

Counts the ballots with one method (default: the poll's own method) and shows every option's
votes or points. For ranked choice it also shows each round and which option was eliminated.

### `compare POLL_ID`

Counts the same ballots with all three methods and says whether the method changes the
outcome. This is the main output of a simulated election:

```console
$ poll-client compare 2
Poll 2: Best pizza topping?
50 ballot(s), voting still open
  METHOD          WINNER                         SCORES
  plurality       Mushroom (1)                   Pepperoni (0) 8, Mushroom (1) 20, Pineapple (2) 8, Olives (3) 14
  ranked_choice   Mushroom (1)                   Mushroom (1) 26, Olives (3) 24 (after 3 rounds)
  borda           Olives (3)                     Pepperoni (0) 74, Mushroom (1) 86, Pineapple (2) 52, Olives (3) 88
The counting method changes the outcome.
```

Ties are shown as `tie: ...`. A tie and a single winner count as different outcomes.

### `delete POLL_ID`

Deletes a poll this instance created, with all its ballots. Any other instance gets
`Error 401: only the client program that created the poll may delete it`.

---

## Errors and exit codes

When the service rejects a request, the client prints its status code and `message`, for
example `Error 400: voter v2 has already voted on this poll`, and nothing is changed.

| Exit code | Meaning |
|---|---|
| 0 | The command succeeded |
| 1 | The service rejected the request or could not be reached, a simulated ballot was rejected, or the instance has not registered |
| 2 | The command line was wrong (unknown command or option, missing argument, a poll or option id that is not a whole number). Nothing was sent |

---

## A full session on two instances

Run this on one machine with two instance names, or on two machines (skip the
`--instance` options and run each half on its own machine):

```bash
poll-client --instance alice register
poll-client --instance bob register
poll-client --instance alice create "Best pizza topping?" Pepperoni Mushroom Pineapple Olives
poll-client --instance alice simulate 1 25 --seed 7      # alice's simulated voters
poll-client --instance bob show 1                        # bob learns the options from the id
poll-client --instance bob simulate 1 25 --seed 7        # bob's voters (different voter ids)
poll-client --instance bob vote 1 jason 3 1              # one real ballot
poll-client --instance bob compare 1                     # both instances see the same counts
poll-client --instance bob delete 1                      # refused: 401, alice owns the poll
poll-client --instance alice delete 1                    # deleted, with all 51 ballots
```

The step-by-step end-to-end test, with exact inputs and expected outputs, is in
[docs/E2E-CHECKLIST.md](../docs/E2E-CHECKLIST.md).

---

## Testing and tools

| | |
|---|---|
| Test runner | JUnit 5 (`mvn test`), via Maven Surefire |
| Mocking | Mockito: `PollClientCliTest` replaces the HTTP layer (`PollService`) with a mock |
| HTTP test double | `FakePollServer`: a real local HTTP server (the JDK's `com.sun.net.httpserver`) that records requests and returns queued responses, used by `PollServiceClientTest` |
| Assertions | AssertJ |
| Coverage | JaCoCo; `mvn verify` fails below **80% branch coverage**. Report: `target/site/jacoco/index.html` |
| Style | Checkstyle with the service's ruleset, `../config/checkstyle/checkstyle.xml` (Google style, 4-space indent), main and test code |
| Static analysis | PMD with `../config/pmd/ruleset.xml` and SpotBugs (max effort), exclusions with reasons in `config/spotbugs/exclude.xml` |
| CI | The `client` job in `.github/workflows/CI.yml` runs `mvn verify` here on every push and pull request |

| Test class | What it covers |
|---|---|
| `PollServiceClientTest` | Each endpoint's HTTP method, path, query, `X-API-Key` header and JSON body; error responses turned into status + message; unreachable service |
| `PollClientCliTest` | Every command against a mocked service: arguments passed, output printed, exit codes, usage errors sending nothing, per-instance keys, URL precedence and warnings |
| `InstanceStoreTest` | Saving and loading keys per instance, owner-only file permissions, invalid instance names, damaged files |
| `BallotGeneratorTest` | Ballots are valid rankings, partial ballots, same seed gives same ballots, popular options win more first places, invalid weights rejected |
| `CommandLineTest` | Option and argument parsing |
| `PollViewTest` | Option labels and describing winners, ties and empty polls |

---

## Code layout

| Class | Role |
|---|---|
| `PollClientMain` | `main`: wires the real HTTP client, `System.out` and the home folder into the CLI |
| `PollClientCli` | Parses a command, calls the service, prints the outcome |
| `PollService` / `PollServiceClient` | One method per endpoint / its implementation over `java.net.http` |
| `ServiceException` | A failed call: status code and the service's message |
| `InstanceStore` | Per-instance key files |
| `BallotGenerator` | Weighted random ballots for `simulate` |
| `PollView` | Option labels; describing winners and ties |
| `CommandLine`, `UsageException` | Argument parsing and its errors |

All of the client's code and tests were generated with Claude Code (Opus 5.5) and reviewed
and tested by Jason Dixon; each file is marked in its header comment. See
[docs/ai-usage/jkd2146-client-program.md](../docs/ai-usage/jkd2146-client-program.md).
