# LeCoders poll-service

A Spring Boot REST service for ranked-choice polling. It has **no user interface**: every
feature is reached over HTTP by client programs, which create a poll, submit ranked ballots
on behalf of their users, and ask for results computed by **plurality**, **ranked choice**
(instant runoff) or **Borda count**. Every poll endpoint is authenticated with an API key
that identifies the calling client program instance, which gets its key from `POST /clients`.

Polls, ballots and registered clients are stored in a **database** through Spring Data JPA:
PostgreSQL in the cloud deployment, so data survives restarts and is shared by every running
instance of the service, and an in-memory H2 database by default for local runs and tests
(see [Database](#database)).

- **Repository:** <https://github.com/gabeMieses/LeCoders-advSWE-proj>
- **Iteration:** 2 (Advanced Software Engineering)

---

## Team

Roles below are taken from the git history and the per-task AI usage docs in
`docs/ai-usage/`.

| Member | GitHub | Built |
|---|---|---|
| Gabriel Mieses (gm3132) | [@gabeMieses](https://github.com/gabeMieses) | Project skeleton; `POST /polls` (create poll) and its validation, `Poll`, `PollRepository.save`, create-poll and repository tests (issue #3, PRs #16 and #17); **iteration 2:** poll closing times (`closing_time` on create, ballots refused after it, `closing_time`/`closed` in results, the injectable `Clock` and `MutableClock` test double, closing-time tests, Postman folder 5 and docs; PR #59), tie reporting in results (`tied_option_ids`; PR #62), the PostgreSQL integration tests with Testcontainers (issue #49, PR #68), and the class and internal integration tests (issue #48, PR #72) |
| Jean-Brandon "JB" Diei (jed2221) | [@jbdiei](https://github.com/jbdiei) | `POST /polls/{pollId}/ballots` (cast ballot), `Ballot`, `BallotRepository.saveIfFirstVote`, the shared `MockApiKeys` test helper and cast-ballot tests; **iteration 2:** strict cast-ballot body validation in `CastBallotRequest` with cleaned-up error messages and its partition tests (PR #29), the SpotBugs fix for `CastBallotRequest` (PR #58), cast-ballot partition tests and `docs/test-partitions.md` (issue #44, PR #63), strict create-poll validation in `CreatePollRequest` with create/read poll partition tests (issue #43, PR #64), and the expanded Postman tests: every partition over HTTP, multiple clients, persistence across a restart in CI, and `docs/api-test-partitions.md` (issue #47, PR #70), the iteration 2 third-party disclosure and project board section (issue #52, PR #73), and the cloud deployment to Cloud Run with Cloud SQL: `Dockerfile`, `deploy/` scripts and the Cloud deployment section (issue #38, PR #75) |
| Haoran Guo (hg2816) | [@lek1ma](https://github.com/lek1ma) | `GET /polls/{pollId}/results`, the three counting algorithms, `CountingMethod`, `CountResult`, `RankedBallotStore`, the shared `ApiKeyValidator`, and the results/storage/HTTP tests (issue #6, PRs #19 and #21); **iteration 2:** results partition and boundary tests (`CountingMethodTest`, `ResultsControllerPartitionsTest`, extended `CountingAlgorithmsTest`/`ResultsServiceTest`), results internal integration tests (`ResultsIntegrationTest`) and shared `ResultsTestFixtures` (PR #57), and the results and counting sections of `docs/test-partitions.md` (PR #74) |
| Jason Dixon (jkd2146) | [@jkd2146](https://github.com/jkd2146) | `DELETE /polls/{pollId}`, `PollRepository.deleteById`, `BallotRepository.deleteByPollId`, the unknown-API-key check on cast ballot, and the delete tests (issue #5, PR #18); **iteration 2:** the client program in `client/` (an election simulator, with its own tests and the `client` CI job; issues #39 and #41, PR #67), `docs/E2E-CHECKLIST.md` and its recorded run against the cloud service (issue #42, PRs #67 and #78), and the Multiple client instances section with the multi-instance demo and its two-machine cloud run (issue #40, PRs #69 and #78) |
| Aliasgar Sakarwala (as8199) | [@AliasgarSakarwala](https://github.com/AliasgarSakarwala) | Build tooling: Checkstyle and JaCoCo wiring in `pom.xml`, `config/checkstyle/checkstyle.xml`, the Spring Boot test dependency; the Postman API test collection, this README and `docs/API.md`; **iteration 2:** PMD and SpotBugs with before/after reports and fixes (PR #55), GitHub Actions CI (PR #56), the iteration 2 issue list, client registration with per-client API keys (`POST /clients`, PR #60), reading a poll (`GET /polls/{pollId}`, PR #61), persistent storage with Spring Data JPA (H2 locally, PostgreSQL in the cloud, PR #66), the delete-poll and client-registration test partitions (PR #65), and the static analysis, CI and other README documentation |

---

## Changes from the proposal

| # | Proposal said | The code does | Reason |
|---|---|---|---|
| 1 | Create poll takes an **optional closing time** | Implemented as the optional `closing_time` field: an ISO-8601 timestamp **with a time zone** (e.g. `2026-12-10T18:00:00Z`) that must be **strictly in the future**, else 400. It is echoed back in UTC, or as `null` for a poll that never closes. | The proposal did not fix a format. A time zone is required because a bare date-time is ambiguous between client and server, and a closing time in the past would create a poll that could never receive a ballot. |
| 2 | Cast ballot **rejects closed polls** | Implemented: from the closing time onwards (a ballot arriving at exactly the closing time is refused), every ballot gets **400** `poll <id> closed at <time>; ballots are no longer accepted`, checked after the API key and poll id but before the body. The closing time cannot be changed after creation. | 400 matches the proposal's status list for cast ballot. The service's own clock (UTC) decides, so clients cannot vote late by sending a different time. |
| 3 | Create poll takes question, options and API key | It **also requires `counting_method`**, which must be exactly `plurality`, `ranked_choice` or `borda`. | Lets the client program that creates a poll record how it intends the poll to be counted, so every client voting on it can see that intent. Results do not use the stored value yet (see change 6); whether they should default to it is tracked in issue #37. |
| 4 | — | Options must be **2 to 50, distinct, and non-blank**, each at most 100 characters; the question must be non-blank and at most 500 characters. Duplicates are compared ignoring surrounding spaces and case. Request bodies of `POST /polls`, `POST /polls/{pollId}/ballots` and `POST /clients` must contain only their documented fields, with the documented JSON types. | Added by the create-poll follow-up (PR #17), whose task list included "Blank/Duplicate options not rejected", and tightened in iteration 2 (PRs #29 and #64) after partition testing found inputs that were accepted but should not be, such as `["Tacos", "tacos "]` or a misspelled field silently ignored. |
| 5 | Get results takes poll_id and counting method; returns 200/400/404 | It **also requires a valid API key** and returns **401** without one. | The results work adopted the shared `ApiKeyValidator` during integration, so all four endpoints authenticate the same way. |
| 6 | Get results takes "counting method" | `counting_method` is a **required query parameter with no default**, and is **case-sensitive**. A poll's own stored `counting_method` is never used to pick the method. | The same ballots can produce a different winner under each method (see Scenario B in [docs/API.md](docs/API.md)), so the service never guesses: the client must say which count it wants, and a misspelled or wrong-case method is an error rather than a silent fallback. |
| 7 | Cast ballot returns 201/400/401 | It also returns **404** for an unknown or deleted `pollId`. | The proposal's status list left out 404 for this endpoint. A poll that doesn't exist (or was deleted) is a missing resource, not a malformed request, so it gets 404 instead of 400. |
| 8 | Delete poll returns 200/401 | It also returns **404** for an unknown or already-deleted poll. | Same reason as change 7. It also lets a client tell "already deleted" (404) apart from "not your poll" (401). |
| 9 | — | Results can be read **at any time**, while voting is open or after the poll closes. The response adds `closing_time` and `closed` so a client knows whether the result is final. | Lets clients show live tallies and still tell when a result is final. |
| 10 | — | Any valid API key may **cast ballots on** and **read results of** any poll. Only `DELETE` is restricted to the key that created the poll. | Matches the proposal, which scoped ownership to deletion only. |
| 11 | — | Results can return **500** when stored ballot data is inconsistent with the poll's options. | Inconsistent stored data is a fault in the service, not in the client's request, so `ResultsService` maps that `IllegalArgumentException` to 500 rather than 400. Not reachable through the public API; covered only by a mocked unit test. |
| 12 | API keys are validated (no way to obtain one was specified) | Clients obtain keys by registering with **`POST /clients`**, which returns a unique random key per client **instance**. No keys are committed in the configuration; polls record the creating key and ballots the submitting key. | The proposal never said how a client gets a key. Registration lets any number of instances of the same client program run at once, on different machines, and be told apart by key (an iteration 2 requirement), and it keeps secrets out of the repository. |
| 13 | — | Adds **`GET /polls/{pollId}`**, which returns a poll's question, labelled options, counting method and open/closed status, plus `is_owner` for the caller. | Without it, a client instance that joins a poll another instance created (or loses the create response) cannot show voters what they are choosing between, which the multi-instance client in iteration 2 needs. It never returns the creator's key. |
| 14 | — | **Ties are reported, not broken.** When options share the top score, `winning_option_id` is `null` and the new `tied_option_ids` lists them. In ranked choice a tie for last place is settled by the earlier rounds, and only by the highest option id if they were level in every round. | Before, a tie silently went to the lowest option id, so a 1–1 vote looked like a win. An id says nothing about voters' preferences, so for an election service a tie must be visible to the client. |

---

## Development

### Prerequisites

- Java 17 or newer (`java -version`)
- Maven 3.9+ (`mvn -version`)
- Optional: Docker (Docker Desktop on macOS/Windows), running, for the PostgreSQL integration
  tests. Without it those 14 tests are skipped and the rest of the build still passes; CI
  always has Docker and fails if they are skipped

All libraries and tools (Spring Boot, JUnit 5, Mockito, Checkstyle, JaCoCo) are
declared in `pom.xml` and downloaded automatically by Maven on the first build.

### Commands

Run these from the project root (the folder containing `pom.xml`).

| Command | What it does |
|---|---|
| `mvn spring-boot:run` | Builds and starts the service on <http://localhost:8080> |
| `mvn test` | Runs all unit tests and writes the coverage report |
| `mvn verify` | Runs tests, then **fails** if there is any style violation (Checkstyle), any static analysis finding (PMD, SpotBugs) or branch coverage is below 80% |
| `mvn checkstyle:checkstyle` | Writes a full HTML style report without failing the build |
| `mvn compile pmd:pmd spotbugs:spotbugs` | Writes the PMD and SpotBugs reports (`target/pmd.xml`, `target/spotbugsXml.xml`) without failing the build |

**Run `mvn verify` before opening a pull request.** If it prints `BUILD SUCCESS`,
your code passes the style check, both bug finders and the coverage threshold. CI runs the
same command on every pull request (see [Continuous integration](#continuous-integration-github-actions)).

### Database

Storage uses Spring Data JPA (Hibernate). The service reads its connection settings from
environment variables, so **no database password is ever committed**:

| Variable | Default | Meaning |
|---|---|---|
| `DB_URL` | `jdbc:h2:mem:pollservice;DB_CLOSE_DELAY=-1` | JDBC URL. Use `jdbc:postgresql://<host>:5432/<database>` for PostgreSQL |
| `DB_USER` | `sa` | Database user |
| `DB_PASSWORD` | empty | Database password; in the cloud it comes from a secret, never from the repository |

- **Without any variables** (`mvn spring-boot:run`, CI), the service uses an in-memory H2
  database: nothing to install, but it starts empty every time.
- **To keep data locally between runs**, use an H2 file:
  `DB_URL=jdbc:h2:file:./data/pollservice mvn spring-boot:run`.
- **With PostgreSQL**:
  `DB_URL=jdbc:postgresql://localhost:5432/pollservice DB_USER=poll DB_PASSWORD=... mvn spring-boot:run`.

Hibernate creates the tables on first start and adds new columns later
(`spring.jpa.hibernate.ddl-auto=update`); it never drops data. The tables are `polls` with
`poll_options`, `ballots` with `ballot_rankings`, and `clients`; the mapping is in
`src/main/java/com/lecoders/poll/storage/`. Ids come from database sequences, and a unique
constraint on (`poll_id`, `voter_id`) enforces one ballot per voter per poll even when several
service instances write at once. Tests give every Spring test context its own empty
in-memory H2 database (`src/test/resources/application.properties`), so they need no
database server, except the PostgreSQL integration tests in `postgres/`, which start a real
PostgreSQL 16 in Docker through Testcontainers (see [Unit and integration tests](#unit-and-integration-tests)).

To try the service on PostgreSQL by hand, start one in Docker and point the service at it:

```bash
docker run -d --name poll-db -p 5432:5432 -e POSTGRES_DB=pollservice -e POSTGRES_USER=poll -e POSTGRES_PASSWORD=localpass postgres:16
```

```bash
DB_URL=jdbc:postgresql://localhost:5432/pollservice DB_USER=poll DB_PASSWORD=localpass mvn spring-boot:run
```

`docker stop poll-db` stops it and keeps the data; `docker start poll-db` brings it back.

### Style checking (Checkstyle)

- **Tool:** Checkstyle 10.21.1 via `maven-checkstyle-plugin` 3.6.0
- **Ruleset:** Google Java Style (`google_checks.xml`), modified to use 4-space
  indentation instead of 2
- **Config:** `config/checkstyle/checkstyle.xml`
- **Scope:** both `src/main/java` and `src/test/java`

When a check fails, Maven prints the file, line, column and rule name:

```
[WARN] src/main/java/com/lecoders/PollService.java:42:9: 'if' construct must use '{}'s. [NeedBraces]
```

Look up the rule in brackets at <https://checkstyle.org/checks.html> if the
message is unclear.

Common violations:

- Missing Javadoc on a public class or method (test methods marked `@Test` are exempt)
- `if`/`else`/`for` without braces
- Lines over 100 characters
- Wildcard imports (`import java.util.*;`)
- Field names whose second letter is uppercase (`pId` fails, `pollId` passes)

Indentation is 4 spaces, which matches the default settings of VS Code and
IntelliJ, so no editor changes are needed. If Checkstyle reports an
`Indentation` or `FileTabCharacter` violation, run Format Document on that file.

### Test coverage (JaCoCo)

- **Tool:** JaCoCo 0.8.13 via `jacoco-maven-plugin`
- **Config:** `pom.xml` (the `jacoco-maven-plugin` block). The threshold is the
  `jacoco.branch.minimum` property, currently `0.80` (raised from `0.55` in iteration 2).
- **Report:** after `mvn test`, open `target/site/jacoco/index.html` in a browser.
  The "Missed Branches" column shows which `if`/`switch` paths no test reaches.

### Static analysis (PMD and SpotBugs)

Two bug finders analyse the **service code** (`src/main/java`) without running it. Both are
configured in `pom.xml` and run as part of `mvn verify`, which **fails on any finding**.

| Tool | Version | What it checks | Rule set |
|---|---|---|---|
| **PMD** | PMD 7.17.0 via `maven-pmd-plugin` 3.28.0 | Source code: error-prone patterns, poor design, best-practice violations | PMD's recommended Java rule set, `rulesets/java/quickstart.xml`, minus one rule (below). Config: `config/pmd/ruleset.xml` |
| **SpotBugs** | SpotBugs 4.9.8 via `spotbugs-maven-plugin` 4.9.8.1 | Compiled bytecode: null dereferences, exposed mutable state, concurrency and correctness bugs | All default detectors, `effort=Max`, default `Medium` confidence threshold. Exclusions: `config/spotbugs/exclude.xml` |

**Disabled or excluded checks, and why**

- **PMD `DanglingJavadoc`** (turned off in `config/pmd/ruleset.xml`). PMD 7.17 reports the
  Javadoc on record compact constructors (`Ballot`, `Poll`, `CountResult`, `ResultResponse`) as
  belonging to nothing. That Javadoc is valid Java, and our Checkstyle ruleset *requires* it
  (`MissingJavadocMethod` covers compact constructors), so the two tools contradict each other.
- **SpotBugs `EI_EXPOSE_REP2` in the constructors of `PollController`, `ResultsService`,
  `RepositoryRankedBallotStore`, `ClientController`, `ApiKeyValidator` and the three
  repositories `PollRepository`, `BallotRepository` and `ClientRepository`** (excluded in
  `config/spotbugs/exclude.xml`). SpotBugs warns that these constructors keep a reference to a
  mutable object passed in from outside. Those objects are the Spring-managed repositories
  (including the Spring Data JPA repositories behind them) and clock, which are deliberately
  shared between components; copying them would give each component its own empty data
  store.

**Before and after**

The bug finders were first run on the iteration 1 code, the findings were fixed or justified,
and the tools were run again. Both reports are committed:

| | PMD | SpotBugs | Reports |
|---|---|---|---|
| **Before** | 6 findings | 8 findings | `reports/static-analysis/before/pmd.xml`, `reports/static-analysis/before/spotbugsXml.xml` |
| **After** | 0 findings | 0 findings | `reports/static-analysis/after/pmd.xml`, `reports/static-analysis/after/spotbugsXml.xml` |

| Finding (before) | Tool | Resolution |
|---|---|---|
| `ResultsService.ResultResponse` stored and returned the caller's mutable `counts` map and `rounds` list, so results could be changed after they were computed (`EI_EXPOSE_REP`, `EI_EXPOSE_REP2`, 4 findings) | SpotBugs | **Fixed:** the record's constructor now takes immutable copies (`Map.copyOf`, `List.copyOf`) |
| `CountingAlgorithms.rankedChoice` declared a variable as the implementation type `TreeSet` (`LooseCoupling`) | PMD | **Fixed:** declared as the `NavigableSet` interface |
| Repositories stored by controller/service constructors (`EI_EXPOSE_REP2`, 4 findings) | SpotBugs | False positive, excluded with the reason above |
| Javadoc on record compact constructors (`DanglingJavadoc`, 4 findings) | PMD | False positive, rule disabled with the reason above |
| `PollApplication` has only static methods (`UseUtilityClass`) | PMD | False positive: Spring must instantiate this class. Resolved for good when the class gained the `clock()` bean method |

Because the bug finders now run in CI, new bugs are caught on the pull request that introduces
them. For example, CI flagged two `EI_EXPOSE_REP` findings in the new `CastBallotRequest`, which
were fixed in PR #58 before any further merges.

To re-run them locally: `mvn compile pmd:pmd spotbugs:spotbugs` (reports in `target/`), or
`mvn verify` to run them as a pass/fail check.

### Continuous integration (GitHub Actions)

- **Workflow:** `.github/workflows/CI.yml`
- **When it runs:** on every push to `main` and on every pull request into `main`. Branch
  protection requires the check to pass before a pull request can be merged.
- **What it runs**, in order, on a fresh Ubuntu machine with Java 17:
  1. `mvn -B verify`: compiles, runs every JUnit test (unit, class and integration, including
     the external integration tests against PostgreSQL in Docker), checks branch coverage is
     at least 80% (JaCoCo), and runs Checkstyle, PMD and SpotBugs. Any failure fails the
     build. A follow-up step fails the build if the PostgreSQL tests were skipped
     (AI-generated with Claude Code (Opus 5.5); reviewed and tested by Gabriel Mieses).
  2. Starts the built service and runs the Postman collection against it with Newman
     (`postman/LeCoders-poll-service.postman_collection.json` with
     `postman/local.postman_environment.json`). Then checks persistence: starts the service on
     an H2 database file, runs `postman/persistence-1-write.postman_collection.json`, restarts
     the service on the same file and runs
     `postman/persistence-2-read-after-restart.postman_collection.json`.
  3. Uploads every report as a downloadable artifact named `ci-reports`: JUnit results
     (`target/surefire-reports/`), JaCoCo HTML, Checkstyle, PMD, SpotBugs, Newman JSON/JUnit
     reports and the service log.
- **Where to see results:** the **Checks** tab of any pull request, or the
  [Actions tab](https://github.com/gabeMieses/LeCoders-advSWE-proj/actions). Open a run and
  scroll to **Artifacts** to download `ci-reports`. Each run also writes a short summary on
  its page.
- **Build and test via CI:** push a branch and open a pull request into `main`; the workflow
  starts automatically. To re-run it without new commits, open the run in the Actions tab and
  choose **Re-run jobs**. To reproduce CI locally, run `mvn verify`, then start the service
  (`mvn spring-boot:run`) and run the Newman command in [API tests](#api-tests).

AI-generated with Claude (Anthropic); reviewed by Aliasgar Sakarwala (as8199).

---

## Cloud deployment

The service runs on **Google Cloud Run**, with its data in a **Cloud SQL for PostgreSQL**
database, so it survives restarts and redeploys.

- **Service URL:** <https://poll-service-478099073947.us-east1.run.app>
- **Google Cloud project:** `lecoders-poll-service`, region `us-east1`. Every team member and
  the mentor have the Owner role, so any of them can redeploy or drive the demo.
- **Database:** Cloud SQL instance `poll-db` (PostgreSQL 16, smallest tier `db-f1-micro`),
  database and user `pollservice`.

Anyone can call it, from Postman or the client, with no Google account. The service's own
API keys still protect every poll endpoint: register with `POST /clients` first. For
example, point the client at it with `export POLL_SERVICE_URL=https://poll-service-478099073947.us-east1.run.app`.

**Tested remotely:** the full Postman collection (184 requests, 323 assertions) passes against
the cloud URL with `postman/cloud.postman_environment.json`, and so do both persistence
collections, with Cloud Run switched to a new revision (a fresh container) between part 1
and part 2:

```bash
npx newman@6 run postman/LeCoders-poll-service.postman_collection.json \
  -e postman/cloud.postman_environment.json
```

### How it is deployed

| File | What it does |
|---|---|
| `Dockerfile` | Builds the jar with Maven, then runs it on a Java 17 runtime image, listening on the port Cloud Run gives in `PORT` |
| `deploy/setup-cloud.sh` | One-time setup: turns on the APIs, creates the Cloud SQL instance, database and user, stores a random password in Secret Manager, and lets Cloud Run's service account use both. Safe to re-run |
| `deploy/deploy.sh` | Builds the image from the current checkout with Cloud Build and deploys it to Cloud Run, connected to Cloud SQL |
| `.gcloudignore`, `.dockerignore` | Keep the upload and the image to `pom.xml`, `config/` and `src/` |

To deploy or redeploy (with the [Google Cloud CLI](https://cloud.google.com/sdk/docs/install)
installed):

```bash
gcloud auth login
gcloud config set project lecoders-poll-service
deploy/setup-cloud.sh   # first time only; skips anything that already exists
deploy/deploy.sh        # builds and deploys the current checkout, prints the URL
```

**Settings passed to Cloud Run** (names only; see [Database](#database)):

| Variable | Value |
|---|---|
| `DB_URL` | `jdbc:postgresql:///pollservice?cloudSqlInstance=lecoders-poll-service:us-east1:poll-db&socketFactory=com.google.cloud.sql.postgres.SocketFactory` |
| `DB_USER` | `pollservice` |
| `DB_PASSWORD` | from Secret Manager secret `poll-db-password`; never in the repository or on the command line |
| `SPRING_DATASOURCE_HIKARI_MAXIMUM_POOL_SIZE` | `5` |

The app reaches Cloud SQL through Google's Cloud SQL socket factory
(`postgres-socket-factory`), so the database needs no public allow-list. Cloud Run is capped
at 3 instances with 5 database connections each, which keeps it within the smallest
database tier's connection limit. It scales to zero when idle, so the first request after
a quiet period can take about 15 seconds while a container starts.

AI-generated with Claude Code (Opus 5.5); reviewed and tested by JB Diei (issue #38).

---

## API documentation

The service exposes six endpoints. Each client program instance first registers with `POST /clients` to get its own API key, then sends it in the `X-API-Key` header on every poll endpoint:

| Method | Path | What it does | Auth |
|---|---|---|---|
| `POST` | `/clients` | Registers a client program instance from a `client_name` and returns its `client_id` and a new random `api_key`. Each instance gets its own key, even when several register with the same name | None: this is how a client gets a key |
| `POST` | `/polls` | Creates a poll from a question, at least 2 distinct options, a counting method and an optional `closing_time`; returns the `poll_id`, zero-based `option_ids` and `closing_time` | Any registered API key; that key becomes the poll's owner |
| `GET` | `/polls/{pollId}` | Returns a poll's question, its options with their ids and labels, its counting method, `closing_time`, whether it has `closed`, and whether the caller is its owner (`is_owner`) | Any registered API key |
| `POST` | `/polls/{pollId}/ballots` | Records one voter's ranked option ids on a poll, at most one ballot per `voter_id` per poll, and only before the poll's closing time | Any registered API key, including keys that did not create the poll |
| `GET` | `/polls/{pollId}/results` | Counts the poll's ballots by `plurality`, `ranked_choice` or `borda` (required query parameter) and returns the winner, per-option scores, ranked-choice rounds and whether the poll has closed | Any registered API key |
| `DELETE` | `/polls/{pollId}` | Deletes the poll and every ballot cast on it | **Only the API key that created the poll** |

A poll created with a `closing_time` refuses ballots from that time on; results stay readable and report `closed`. `GET /polls/{pollId}` reads a poll back; there is no endpoint to list polls, and a closing time cannot be changed after creation.

**See [docs/API.md](docs/API.md)** for the full reference: authentication and key
configuration, the exact error body, per-endpoint parameters, validation rules, status
codes and real request/response examples, the order calls must be made in, two end-to-end
usage scenarios, and fifteen worked misuse examples.

---

## Client program

[`client/`](client/) holds the client program: an **election simulator** that registers its
own API key, creates polls, casts simulated or real ranked ballots, and counts the same
ballots by plurality, ranked choice and Borda side by side (`compare`) to show when the
counting method changes the winner. It is a separate Maven project that uses the service
only through the HTTP API above, and several instances can run at once, each with its own key.

```bash
cd client && mvn package
java -jar target/poll-client.jar help
```

**See [client/README.md](client/README.md)** for building, every command with examples,
connecting to the cloud deployment, running several instances, and the client's tests.

---

## Multiple client instances

Any number of instances of the client program can use the service at the same time, on the
same machine or on different machines. The service treats them all the same way: it never
looks at which machine a request comes from, only at the API key in it.

- **Each instance has its own key.** An instance calls `POST /clients` once and gets a new
  random API key (a UUID), stored uniquely in the `clients` table. Two instances registered
  with the same `client_name` still get different keys and different `client_id`s. The client
  program keeps each instance's key in its own file (`~/.poll-client/<instance>.properties`)
  and sends it as `X-API-Key` on every poll request, so the key identifies the instance.
- **Polls record the instance that created them.** `polls.api_key` holds the creator's key.
  `GET /polls/{pollId}` reports `is_owner` by comparing it with the caller's key, and
  `DELETE /polls/{pollId}` is refused with `401` for every other key. Any registered
  instance can read a poll, vote on it and count it.
- **Ballots record the instance that submitted them.** `ballots.api_key` holds the
  submitting instance's key, so it is known which instance cast each ballot.
- **Voters are separate from instances.** `voter_id` identifies the person voting. One
  instance can submit ballots for many voters, and a database unique constraint on
  (`poll_id`, `voter_id`) allows one ballot per voter per poll, whichever instance submits
  it and however many requests arrive at once.

How this is tested:

| What | Where |
|---|---|
| Two instances with the same name get different ids and keys; 500 concurrent registrations all get unique keys | `ClientRepositoryTest` |
| Instances of the same program are told apart, only the creator deletes, ballots record the submitting instance, never-issued keys are rejected | `RegisteredClientFlowTest` |
| 20 simultaneous votes by the same voter store exactly one ballot, in memory and on PostgreSQL | `BallotRepositoryTest`, `PostgresStorageTest` |
| Three client instances, each with its own key folder, cast 600 ballots in parallel through the client program and see identical results; only the creator deletes | [docs/multi-instance-demo/](docs/multi-instance-demo/README.md): a repeatable script, its recorded output, and the steps and log for the two-machine run against the cloud |

---

## Testing

### Unit and integration tests

- **Framework:** JUnit 5 (Jupiter), including `@ParameterizedTest` with `@EnumSource`
- **Mocking:** Mockito — `@Mock` with `MockitoExtension` in plain unit tests, and
  `@MockitoBean` to replace repositories in Spring tests
- **Assertions:** AssertJ (`assertThat`), plus MockMvc's `jsonPath` and `status` matchers
- **HTTP:** `@SpringBootTest` with MockMvc (`@AutoConfigureMockMvc`) for controller tests,
  and with `TestRestTemplate` on a random port for real end-to-end HTTP; both run the whole
  application with its own in-memory database
- **Database:** `@RepositoryTest` (`support/RepositoryTest.java`, built on `@DataJpaTest`)
  runs repository tests against a real H2 database without wrapping each test in a
  transaction, so every call commits as in production; tests that need ids to start at 1 add
  `@DirtiesContext` to get an empty database per test
- **External integration (PostgreSQL):** the two classes in `postgres/` run against a real
  PostgreSQL 16 that [Testcontainers](https://java.testcontainers.org/) starts in Docker for
  the test run (`@Testcontainers`, with `@ServiceConnection` pointing Spring at it). Each
  class's header comment says what it integrates with. They are skipped when Docker is not
  running (`disabledWithoutDocker`); CI has Docker and a workflow step fails the build if they
  were skipped. Testcontainers is pinned to 1.21.4 in `pom.xml` because the 1.21.3 that
  Spring Boot manages cannot talk to Docker Engine 29 or later
- **Location:** `src/test/java/com/lecoders/poll/`, in packages that mirror the feature they
  cover (`poll`, `ballot`, `client`, `delete`, `read`, `results`, `storage`, `postgres`, `support`)
- **Test configuration:** `src/test/resources/application.properties` sets the API keys tests
  use and gives every Spring test context its own empty in-memory database; `support/MockApiKeys.java` holds the header name and the fake keys shared across tests

**Run them:**

```bash
mvn test     # tests plus the coverage report
mvn verify   # tests, then Checkstyle and the branch-coverage gate
```

The test classes are listed below; for every input of every unit and endpoint,
[docs/test-partitions.md](docs/test-partitions.md) lists its equivalence partitions and
boundaries and the tests that cover each one. The suite has **563 tests**.

| Test class | Tests | What it covers |
|---|---|---|
| `poll/CreatePollControllerTest` | 27 | `POST /polls` over MockMvc: 201 with `poll_id` and zero-based `option_ids`, all three counting methods, both client keys, and every 400/401 validation path (missing/blank question, missing/one/blank/`null`/duplicate options, missing/blank/unsupported counting method); iteration 2 adds the strict-body cases end to end (options differing only by padding or case, numeric question or options, 0, 50 and 51 options, an over-long question, a camelCase field name, a wrong-case method, padded values stored trimmed, an empty body) |
| `poll/CreatePollRequestTest` | 69 | Unit tests of `CreatePollRequest.parse`, grouped with `@Nested` classes by input (body, `question`, `options`, each option, `counting_method`, `closing_time`): valid and invalid partitions with boundaries, e.g. a question of 500 and 501 characters, 2, 3 and 50 options accepted and 0, 1 and 51 rejected, options of 100 and 101 characters, duplicates ignoring padding and case, each supported method and wrong-case or padded ones, non-string values and unknown fields |
| `poll/PollRepositoryTest` | 8 | `PollRepository` against a real database (empty for each test): `save` assigns ids from 1 and keeps fields, saving a poll with its id updates it (an unknown id is rejected), 50 options keep their order, and `deleteById` removes only the target poll and reports whether it existed |
| `ballot/CastBallotControllerTest` | 34 | `POST /polls/{pollId}/ballots` over MockMvc: full and partial rankings, voting with another client's key, 401 cases, 404 for an unknown poll, and the 400 cases (missing/blank `voter_id`, missing/empty ranking, out-of-range/negative/`null`/duplicate option ids, repeat voter), plus that a rejected ballot does not block a later valid one; iteration 2 adds the strict-body cases (unknown fields, wrong JSON types, non-object bodies) end to end |
| `ballot/BallotRepositoryTest` | 10 | `BallotRepository` against a real database (empty for each test): `saveIfFirstVote` id assignment and one-vote-per-poll enforcement (including 20 simultaneous votes by one voter, of which exactly one is saved), the same voter on different polls, ranking order and submitting key stored, and `deleteByPollId` removing only that poll's ballots and forgetting its voters |
| `delete/DeletePollControllerTest` | 8 | `DELETE /polls/{pollId}` with both repositories replaced by Mockito mocks: the 200 response body, that the poll is deleted *before* its ballots, 401 for a non-owner/missing/blank/unknown key, 404 for an unknown poll, 400 for a non-numeric id, and that rejected calls delete nothing |
| `integration/DeletePollFlowTest` | 4 | Delete against the real repositories and database: `ballots_deleted` counts, and that after deletion casting a ballot and deleting again both 404 while a non-owner's failed delete leaves the poll usable |
| `delete/DeletePollPartitionsTest` | 13 | `DELETE /polls/{pollId}` boundaries through the whole application (only the clock replaced), grouped with `@Nested` classes: poll ids 0, -1 and the largest `long` (404) and fraction, overflow and blank (400); the owner's key with surrounding spaces or in another case (401, poll kept); an unknown key on an unknown poll (401, not 404); polls with 0, 1 and 25 ballots; and a closed poll (owner can still delete, others cannot) |
| `results/CountingAlgorithmsTest` | 39 | `CountingAlgorithms` as pure functions: hand-calculated plurality, Borda and multi-round ranked-choice elections, exhausted ballots, immediate majorities, tie handling, and rejection of invalid options, rankings and methods; iteration 2 adds partition and boundary cases (majority just below, at and above half, a three-way first-round tie, a tie for last place, exhausted ballots, two-option polls, one-ballot and partial rankings, empty polls, each invalid option and ranking partition) and checks every method against the shared `ResultsTestFixtures` elections |
| `results/ResultsServiceTest` | 34 | `ResultsService` with a mocked repository and ballot store: method validated before storage is touched, 404 for an unknown poll, the requested method honoured over the stored one, and corrupt stored data mapped to 500; iteration 2 adds partitions of the method input (invalid methods never touch storage), absent poll ids, empty polls and corrupt stored rankings |
| `integration/ResultsHttpTest` | 8 | Full-stack HTTP: create, cast and count over a real port for all three methods, ranked-choice rounds, an empty poll, 400/401/404 handling, that rejected ballots do not change results, and that deleting one poll does not affect another |
| `results/StorageAndAuthTest` | 3 | Storage and auth invariants: ballot snapshots are immutable and isolated per poll, a caller cannot mutate a saved poll's option order, and an empty key list denies everyone |
| `integration/DataSurvivesRestartTest` | 3 | Persistence across a restart: starts the whole application (without its web server) on an H2 database **file**, writes data, shuts down and starts again on the same file. Polls (question, option order, closing time, owner), ballots (rankings, submitting key), client keys and results are all still there; the one-vote rule still applies; new ids continue after the old ones; deleted polls stay deleted |
| `read/PollViewTest` | 15 | Unit tests of `PollView.of`, which turns a stored poll into the `GET /polls/{pollId}` response: options numbered 0 to n-1 for 2 (minimum) and 10 options, no closing time vs. one reported in UTC, the clock 1 ms before, exactly at and 1 ms after closing, the creator's key vs. other, null, empty, wrong-case and padded keys for `is_owner`, and an options list that cannot be changed afterwards |
| `read/ReadPollControllerTest` | 24 | `GET /polls/{pollId}` through the whole application with only the clock replaced (`MutableClock`), grouped with `@Nested` classes by input. Poll id: existing, unknown (999999, 0, -1, the largest `long`), deleted, and not a `long` (letters, fraction, overflow, blank). API key: missing, blank, unknown (also on an unknown poll, so 401 wins over 404), another client (`is_owner` false, creator's key never returned). Closing time: shown in UTC; open 1 ms before, closed at and after. With other endpoints: option ids read back are the ones ballots and results use, reads are repeatable and change nothing, `POST`/`PUT` get 405 |
| `poll/PollClosingTimeTest` | 8 | Unit tests of `Poll.isClosedAt` (no closing time; 1 day and 1 ms before, exactly at, 1 ms and 1 day after the closing time) and of `PollRepository.save` keeping the closing time |
| `poll/ClosingTimeControllerTest` | 27 | `closing_time` on `POST /polls` (absent, `null`, UTC, other offset, fractional seconds; 1 ms before, at and after now; nine malformed values; a JSON object; key checked first) and ballots on polls with no closing time, 1 ms before, at and after it, with real repositories and a `MutableClock` test double |
| `results/ResultsClosingTimeTest` | 5 | Internal integration of `ResultsService` with the real repositories: `closing_time` and `closed` in results before, at and after closing, for a poll that never closes, and ballots cast before closing still counted |
| `integration/ClosingTimeHttpTest` | 2 | Full-stack HTTP over a real port with only the clock replaced: a poll accepts a ballot, closes, refuses the next one, and reports final results; a poll without a closing time stays open |
| `ballot/CastBallotRequestTest` | 47 | Unit tests of `CastBallotRequest.parse`, grouped with `@Nested` classes by input (body shape, `voter_id`, `ranked_option_ids`): valid and invalid partitions with boundaries, e.g. option ids at both ends of the range and out of range, `voter_id` of 1 character, exactly 100, 101, and over 100 only because of padding, fractional and non-numeric option ids, non-string `voter_id`, non-array rankings and non-object bodies |
| `results/CountingMethodTest` | 13 | Partitions of the `counting_method` wire value: the three exact valid names, and missing, empty, wrong-case, whitespace-padded and unknown values |
| `results/ResultsControllerPartitionsTest` | 18 | `GET /polls/{pollId}/results` input partitions through Spring MVC with the real service and repositories (no test doubles): ten invalid `counting_method` values on an existing poll (400), non-numeric and overflowing poll ids (400), and representable but unknown poll ids (404) |
| `integration/ResultsIntegrationTest` | 5 | Internal integration of the real repositories and database, ballot store and `ResultsService` (no test doubles): reuses the hand-calculated elections from `ResultsTestFixtures` that the unit tests check, and checks deletion, isolation between polls, and that new ballots do not change earlier results |
| `results/TieHandlingTest` | 17 | Ties in `CountingAlgorithms`: no ballots (no winner, no tie), a clear winner with lower places tied, two- and three-way ties for first in plurality, a Borda tie on points while plurality has a winner, ranked-choice ties in round 1 and in the final round, last-place ties settled by the most recent earlier round that differs, and the highest-id fallback when they were level in every round |
| `integration/TieResultsHttpTest` | 3 | Ties through the whole application and the results JSON: `winning_option_id` is `null` and `tied_option_ids` lists the tied options for plurality and ranked choice, a third ballot breaks the tie, and an empty poll has `[]` |
| `client/RegisterClientRequestTest` | 28 | Unit tests of `RegisterClientRequest.parse`, grouped with `@Nested` classes by input (body, `client_name`): non-object bodies, unknown fields, missing/`null`/blank/non-string names, trimming, non-ASCII names, and the length boundaries 1, 100, 101 and 100-only-after-trimming |
| `client/ClientRepositoryTest` | 11 | Class tests of `ClientRepository`: increasing ids, random UUID keys, the same name registered twice as two instances, exact and case-sensitive key lookup, null/blank/unknown keys, and 500 concurrent registrations all getting unique ids and keys |
| `client/ApiKeyValidatorTest` | 11 | Class tests of `ApiKeyValidator` with a real `ClientRepository`: registered keys (including ones registered after the validator was built), pre-configured keys alongside them, and missing, blank, never-issued and old demo keys rejected with 401 |
| `client/ClientRegistrationControllerTest` | 22 | `POST /clients` over MockMvc: 201 with id, trimmed name and UUID key, two instances with the same name, a stray `X-API-Key` ignored, 100/101-character names, every invalid body (nothing stored), malformed or missing JSON (400), no content type (415), `GET`/`DELETE` (405) |
| `integration/RegisteredClientFlowTest` | 6 | Internal integration of registration with every poll endpoint in the full application **with no pre-configured keys**: create, vote, results and delete with registered keys; instances of the same program told apart (only the creator deletes); ballots record the submitting instance; never-issued keys rejected on every endpoint; the committed `application.properties` contains no API keys |
| `poll/PollControllerClassTest` | 5 | **Class test** of `PollController`: its four endpoint methods called directly, in sequence, on the real repositories and a `MutableClock`: create → read (owner and other client) → vote → refused delete by another client → delete → read, vote and delete all 404; a rejected ballot does not use up the vote; two polls stay separate; a poll closing between calls; an invalid key refused by every method with nothing changed |
| `results/ResultsServiceClassTest` | 4 | **Class test** of `ResultsService` with the real repositories (no mocks): results called again after each new ballot (empty → winner → tie → winner) with earlier answers unchanged; plurality, ranked choice and Borda on the same ballots; `closed` following the clock between calls; removing ballots and then the poll seen by the next call (404) |
| `integration/CreateThenReadPollIntegrationTest` | 2 | **Internal integration** `POST /polls` → `PollController` → `PollRepository` → database → `GET /polls/{pollId}`: the stored row checked between the two calls (options in order, owner key, method, closing time converted to UTC), then read back the same to the owner and another client; a rejected create stores nothing |
| `integration/DeletePollIntegrationTest` | 16 | **Internal integration** `DELETE` → `PollController` → poll and ballot repositories → database: afterwards results (all three methods), read, cast and a second delete return 404, both repositories are empty for the poll, and other polls keep their results. Also **reuses every `DeletePollControllerTest` scenario with the real repositories** in place of its mocks, checking the stored data instead of mock calls |
| `postgres/PostgresStorageTest` | 12 | **External integration with PostgreSQL** (Testcontainers): the repositories and JPA mapping against a real PostgreSQL 16. Fifty options and a ranking read back in their original order; the longest allowed question and option and non-ASCII text stored unchanged; closing times kept to the microsecond (finer values are rounded by PostgreSQL); a second vote refused, including by the database's own unique constraint when the repository's check is bypassed; 20 simultaneous votes by one voter storing exactly one; voter ids case-sensitive; deleting a poll removing only its ballots, with ids never reused; registered client keys stored and looked up |
| `postgres/PostgresRestartTest` | 2 | **External integration with PostgreSQL** (Testcontainers): the whole service started, used over real HTTP, stopped and started again against the same database. The client key, poll, options, closing time, ballots, results and one-vote rule all survive the restart; new poll ids continue the sequence; a delete stays deleted after another restart; a never-issued key is refused |

**Class and internal integration tests ([#48](https://github.com/gabeMieses/LeCoders-advSWE-proj/issues/48)).**
Every test class starts with a `// Test level:` comment saying whether it is a unit, class,
endpoint, internal integration or external integration test, and what it integrates. Internal
integration tests (real beans, no mocks) live in
[`src/test/java/com/lecoders/poll/integration`](src/test/java/com/lecoders/poll/integration).
Each assembly is covered by:

| Assembly | Tests |
|---|---|
| controller → repository → database (create then read a poll) | `integration/CreateThenReadPollIntegrationTest`, `read/ReadPollControllerTest` |
| cast ballot → ballot store → results service (vote then count) | `integration/ResultsIntegrationTest`, `integration/ResultsHttpTest`, `integration/TieResultsHttpTest`, `integration/ClosingTimeHttpTest` |
| registration → API key validator → every endpoint | `integration/RegisteredClientFlowTest` |
| delete → poll and ballot repositories → results/read return 404 | `integration/DeletePollIntegrationTest`, `integration/DeletePollFlowTest` |
| whole application → database file, across a restart | `integration/DataSurvivesRestartTest` |

Class tests of the classes with several non-trivial methods: `poll/PollControllerClassTest`,
`results/ResultsServiceClassTest` (and `ResultsServiceTest` with mocked storage),
`results/CountingAlgorithmsTest`, `poll/PollRepositoryTest`, `ballot/BallotRepositoryTest`,
`client/ClientRepositoryTest` and `client/ApiKeyValidatorTest`.

`support/MutableClock` is the shared test double for time: a `Clock` that tests set and advance
by hand, so closing-time boundaries are checked to the millisecond without sleeping.

### API tests

- **Tool:** Postman (collection format v2.1)
- **Collection:** `postman/LeCoders-poll-service.postman_collection.json`
- **Environment:** `postman/local.postman_environment.json`, which only sets `baseUrl` to
  `http://localhost:8080`. Folder 0 registers two client instances with `POST /clients` and
  stores their keys in the `apiKey` and `otherApiKey` collection variables, so the collection
  needs no pre-configured keys and runs against any instance of the service
- **Coverage:** folder 0 for client registration, one folder per poll endpoint, folder 5 for
  closing times, folder 6 for reading a poll and folder 7 for several clients sharing polls —
  184 requests and 323 assertions covering each success path, every misuse case documented in
  [docs/API.md](docs/API.md), and the input partitions listed in
  [docs/api-test-partitions.md](docs/api-test-partitions.md). Two more collections,
  `postman/persistence-1-write.postman_collection.json` and
  `postman/persistence-2-read-after-restart.postman_collection.json`, check that data survives
  a service restart (run by CI, see above). Folder 5 creates a poll that closes 3 seconds later and waits for
  it to close, so a full run takes about 5 seconds
- **How to run:** start the service with `mvn spring-boot:run`, then either import both
  files in the Postman app (**File → Import**), select the *poll-service local* environment
  and use **Run collection**, or run it headless with
  [Newman](https://www.npmjs.com/package/newman):

  ```bash
  npx newman run postman/LeCoders-poll-service.postman_collection.json \
    -e postman/local.postman_environment.json --reporters cli,json \
    --reporter-json-export reports/postman/newman-report.json
  ```

  The last run's machine-readable output is committed at
  `reports/postman/newman-report.json`.

Run the collection **top to bottom against a freshly restarted service**. The create-poll
folder stores each new `poll_id` in a collection variable that later folders depend on, the
results assertions expect exactly the ballots cast earlier in the run, and the delete folder
removes a poll permanently, so individual requests do not pass in isolation or on a second
run against the same server.

### Client tests and end-to-end checklist

The client program has its own unit tests (JUnit 5, Mockito, a fake HTTP server), run by
`mvn verify` in `client/` and by the `client` CI job; see
[client/README.md](client/README.md#testing-and-tools). The client and the service are tested
together by hand with [docs/E2E-CHECKLIST.md](docs/E2E-CHECKLIST.md): 36 steps run through
the client's command line against a running service, with exact commands, expected output,
a fixed election whose winners were worked out by hand, and a record of each run.

---

## Reports

`target/` is git-ignored, so each report is copied out of it into `reports/` after a clean
run of the full build.

| Report | Committed path | Regenerate with |
|---|---|---|
| Checkstyle, HTML | `reports/checkstyle/checkstyle.html` | `mvn checkstyle:checkstyle`, then copy `target/reports/checkstyle.html` |
| Checkstyle, XML | `reports/checkstyle/checkstyle-result.xml` | the same run; copy `target/checkstyle-result.xml` |
| JaCoCo coverage | `reports/jacoco/index.html` (plus `jacoco.xml` and `jacoco.csv` beside it) | `mvn verify`, then copy the whole `target/site/jacoco/` directory |
| Newman API tests | `reports/postman/newman-report.json` | the Newman command in [API tests](#api-tests) above |
| PMD, before / after fixes | `reports/static-analysis/before/pmd.xml`, `reports/static-analysis/after/pmd.xml` | `mvn compile pmd:pmd`, then copy `target/pmd.xml` |
| SpotBugs, before / after fixes | `reports/static-analysis/before/spotbugsXml.xml`, `reports/static-analysis/after/spotbugsXml.xml` | `mvn compile spotbugs:spotbugs`, then copy `target/spotbugsXml.xml` |
| CI runs | Downloadable `ci-reports` artifact on each run in the [Actions tab](https://github.com/gabeMieses/LeCoders-advSWE-proj/actions) | Runs automatically on every push and pull request to `main` |

The latest local `mvn clean verify` run (7 December 2026) reported:

- **563 tests, 0 failures** and `BUILD SUCCESS`
- **0 Checkstyle violations** across `src/main/java` and `src/test/java`
- **0 PMD and 0 SpotBugs findings** (`mvn verify` fails on any)
- **Branch coverage 217 of 218 = 99.54%**, against the 80% gate in `pom.xml`
  (lines 425/427 = 99.53%, instructions 2090/2095 = 99.76%)

Open `reports/jacoco/index.html` in a browser for the per-class breakdown. CI produces the
same reports on every pull request (download `ci-reports` from the run).

---

## Third-party code

- **`config/checkstyle/checkstyle.xml`** is adapted from Checkstyle 10.21.1's
  `google_checks.xml`
  ([source](https://github.com/checkstyle/checkstyle/blob/checkstyle-10.21.1/src/main/resources/google_checks.xml)),
  licensed **LGPL-2.1** by the Checkstyle project (authors Max Vetrenko, Mauryan Kansara,
  Ruslan Diachenko, Roman Ivanov). The only change is the `Indentation` module, set to
  4 spaces instead of 2. The attribution is repeated in the file header.

- **`client/`** uses the same `config/checkstyle/checkstyle.xml` (referenced from
  `client/pom.xml`, not copied).

No other copied or vendored third-party code was found in this repository. Everything else
under `src/` and `client/src/` was written for this project. Iteration 2 was checked for
copied code (issue #52): the client, the GitHub Actions workflow, the PostgreSQL
Testcontainers tests, the multi-instance demo script, the Postman collections and the PMD and
SpotBugs configuration were all written for this project (with AI help, see
[AI usage](#ai-usage)), and none of them contain code from outside sources.
`config/pmd/ruleset.xml` only refers to PMD's built-in `rulesets/java/quickstart.xml` by name
and turns one rule off; no PMD rules are copied into it.

**All libraries are fetched by Maven from Maven Central at build time and none are vendored**
— there is no `lib/` directory and no committed `.jar` files. The dependencies are:

- **Service:** the Spring Boot 3.5.6 starters (`spring-boot-starter-web`,
  `spring-boot-starter-data-jpa` and `spring-boot-starter-test`, the last supplying JUnit 5,
  Mockito, AssertJ, JSONPath and MockMvc), the PostgreSQL and H2 JDBC drivers, and
  Testcontainers 1.21.4 (`spring-boot-testcontainers`, `junit-jupiter`, `postgresql`) for the
  PostgreSQL integration tests.
- **Cloud deployment:** Google's Cloud SQL socket factory 1.28.4
  (`com.google.cloud.sql:postgres-socket-factory`), used only when `DB_URL` names a Cloud SQL
  instance, and the `maven:3.9-eclipse-temurin-17` and `eclipse-temurin:17-jre` Docker base
  images that the `Dockerfile` builds on.
- **Client:** Jackson Databind 2.19.2, JUnit 5.12.2, AssertJ 3.27.3, Mockito 5.17.0, and the
  Maven Shade plugin to build the runnable jar.
- **Both:** Checkstyle 10.21.1, JaCoCo 0.8.13, PMD and SpotBugs, pulled in by their Maven
  plugins.

**Tools downloaded only while testing or in CI**, also not committed:

- the `postgres:16-alpine` Docker image, started by Testcontainers;
- the official GitHub Actions `actions/checkout`, `actions/setup-java`, `actions/setup-node`
  and `actions/upload-artifact` (all `v4`), used by `.github/workflows/CI.yml`;
- Newman 6, the Postman command-line runner, run with `npx` in CI.

---

## Project management

- **Tracking tool:** GitHub Issues and a GitHub Projects board, used instead of the Jira named
  in the proposal. Each task is an issue assigned to its owner and labelled by type
  (`endpoint`, `testing`, `tooling`, `docs`, `client`, `cloud`, `bug`) and iteration
  (`iteration-1`, `iteration-2`).
- **Project board:** [Ticket Tracker](https://github.com/users/gabeMieses/projects/1), with
  every iteration 2 issue (#30 to #54) in a Backlog, Ready, In progress, In review or Done
  column, updated as work moved through pull requests. The board is private to the team;
  the course reviewers have read access to it.
- **Issues:** <https://github.com/gabeMieses/LeCoders-advSWE-proj/issues>
- **Pull requests:** <https://github.com/gabeMieses/LeCoders-advSWE-proj/pulls>

Iteration 1 was tracked as one issue per endpoint, each delivered in its own branch and pull
request and reviewed by another team member before merging: issue #3 create poll (PRs #16,
#17), issue #5 delete poll (PR #18), issue #6 results and counting (PRs #19, #21), plus the
cast-ballot and build-tooling branches.

Iteration 2 was planned as issues #30 to #54, one per rubric item (static analysis, CI,
persistent storage, client registration, client program, cloud deployment, each testing
area, documentation and the release tag), all on the project board. Each issue was delivered
in its own branch and pull request, closed by that pull request's "Closes #N" line, and
reviewed by another team member before merging.

---

## AI usage

| Tool | Used for | Example prompts | Tokens |
|---|---|---|---|
| **Claude Code** (Anthropic), model Claude Opus 5.5, CLI — Gabriel Mieses | Project skeleton (`PollApplication`, `pom.xml` coordinates and web starter); `POST /polls` with `CreatePollRequest`, `COUNTING_METHODS` and the original API-key check; `Poll`; `PollRepository.save`; `application.properties` for both main and test; `CreatePollControllerTest`; the three `save` tests in `PollRepositoryTest` | *"Inside of PollController.java, make an HTTP endpoint that creates polls. I want the inputs to require a question, options for the question, an api key, and a counting method specified… Record the Poll object inside of Poll.java so future endpoints can reuse the definition. Also store newly created polls, placing the logic inside of PollRepository.java."* and *"Given my PR's follow-ups (Validate the API key actually exists/ should be accepted, Validate the counting method is supported, Blank/Duplicate options not rejected, Return back the correct success message (with option ids)), I want you to implement for these, reuse as much code as possible, be concise. Don't touch any other work"* | **14,865,859** total for the whole Claude Code session (252 input, 97,047 output, 299,053 cache write, 14,469,507 cache read). The two create-poll prompts account for 7,874,532 of it |
| **Claude Code** (Anthropic), model Claude Opus 5.5, VS Code extension — Jason Dixon | `deletePoll` and the extracted API-key helper in `PollController`; `PollRepository.deleteById`; `BallotRepository.deleteByPollId` and `voteKey`; `DeletePollControllerTest`; `DeletePollFlowTest`; the `deleteById` and `deleteByPollId` repository tests; the unknown-key check on cast ballot | *"Here is the current project, I don't want you to write code yet, but look at our current status and if you can, check for the task assigned to me on git and let's plan what to do"* (with our proposal attached), *"there was a new commit, look at it first"*, *"Yeah let's begin the implementation for what was assigned to me please, also remember that I do not want you to allocate yourself as a contributor on here. Let's try and have this into separate commits"*, *"Alright let's go ahead and continue on"* and *"what should be my PR description"* | **3,487,930** total (62 input, 29,989 output, 224,150 cache write, 3,233,729 cache read) |
| **Claude Code** (Anthropic), model Claude Opus 5.5 — JB Diei | `castBallot`, `CastBallotRequest` and `validateRanking` in `PollController`; the original `Ballot` record; `BallotRepository` and `saveIfFirstVote`; `PollRepository.findById`; `MockApiKeys`; `CastBallotControllerTest` and the `saveIfFirstVote` tests | *"just fill in the casting ballots fuction stuff, the other ones are meant fo rother team members"* and *"yes create tests, and create a specifc test folder with just ballot stuff. and make a separte file or folder or whatever would be optimal with mock api keys"* | **3,880,206** total (100 input, 41,273 output, 160,679 cache write, 3,678,154 cache read) |
| **Claude Code** (Anthropic), model Claude Opus 5.5, VS Code extension — JB Diei (iteration 2) | `CastBallotRequest` and `CreatePollRequest` (strict body parsing), their use in `PollController` and `handleUnreadableBody`; `CastBallotRequestTest`, `CreatePollRequestTest` and the added tests in `CastBallotControllerTest` and `CreatePollControllerTest`; the cast-ballot and create/read poll sections of `docs/test-partitions.md`; the added Postman requests, folder 7, the two persistence collections and their CI step; `docs/api-test-partitions.md`; the iteration 2 Third-party code and Project management updates; the cloud deployment (`Dockerfile`, `.dockerignore`, `.gcloudignore`, `deploy/setup-cloud.sh`, `deploy/deploy.sh`, the socket factory in `pom.xml`, `postman/cloud.postman_environment.json`, the Cloud deployment section) | *"during our demo, there were some edge cases regarding my endpoint such as different naiming schemes that I didn't check for, and other error handling"*, *"go ahead and start on steps 1-3"*, *"lets work on 47"* and *"are you able to do the services then the rest"* (cloud deployment) | **48,038,264** total for the iteration 2 work in the session (586 input, 213,837 output, 797,934 cache write, 47,025,907 cache read; see `jbdiei-iteration2.md`) |
| **OpenAI Codex** desktop, model recorded as `gpt-6-astra` — Haoran Guo | The whole `results` package (`CountingAlgorithms`, `CountingMethod`, `CountResult`, `ResultsService`, `ResultsController`, `RankedBallotStore`, `RepositoryRankedBallotStore`); the shared `ApiKeyValidator`; defensive copies in `Poll` and `Ballot`; snapshot reads and `synchronized` changes in `BallotRepository`; shared-key wiring and option-id adaptation in `PollController`; `CountingAlgorithmsTest`, `ResultsServiceTest`, `ResultsHttpTest`, `StorageAndAuthTest` | Summarized in `Haoran-ai-usage.md` rather than quoted: inspect the assignment, issue and teammates' code; build on existing team decisions and propose rules where requirements were incomplete; adapt to the shared repository and resolve conflicts with the delete endpoint | **30,054,290** total (457,750 input not cached, 29,514,752 cached input, 81,788 output) |
| OpenAI Codex in ChatGPT Work Mode — Haoran Guo (iteration 2) | Results/counting partition and boundary tests and results-side internal integration (PR #57); the Results and counting section of docs/test-partitions.md (PR #74); this disclosure and README entry. Details: [Haoran-iteration-2-results.md](docs/ai-usage/Haoran-iteration-2-results.md) | "Can you help me implement this locally first?", "Tell me which files and lines you changed so I can inspect them", "Please check the document against the code and results one last time" (English translations; context and original Chinese in the linked disclosure) | Not available: no verified December session token breakdown was accessible. Iteration-1 totals are not reused; see the disclosure for the limitation. |
| **Claude** (Anthropic), model Claude Opus 5.5, claude.ai — Aliasgar Sakarwala | Requirements breakdown and the iteration 1 issue script; the Checkstyle and JaCoCo configuration and `config/checkstyle/checkstyle.xml` (applied in the repo by the Cursor Agent); the README Development section; the prompts given to the Cursor Agent | *"Here is what we need to do for the first iteration of this project, read it and understand"*, *"What is this pom.xml file and why is it important to what we are doing right now? Please teach me as you go on aswell"* and *"For the documenation and README, give me a prompt I can give to my AI that is working with the project …"* | **~13,500,000** total (~13.1M cache read over 71 replies, ~0.27M new input, ~70K output; see `as8199-Ai-usage.md`) |
| **Cursor Agent**, model Claude Opus 5 — Aliasgar Sakarwala | The Checkstyle, JaCoCo and test-dependency wiring in `pom.xml`; the Checkstyle violations fixed in `PollApplication`; this README and `docs/API.md`; the Postman collection and environment under `postman/`; `server.error.include-message=always`; the Checkstyle, JaCoCo and Newman reports under `reports/` | *"I want to add some new additions to the current pom xml file, for it to look like … Is this good? if so make the changes"*, *"Fix all the checkstyle errrors being caused"*, *"Document ONLY what the code actually does. Exact paths, HTTP methods, header names, JSON field names (exact spelling/casing), status codes and error messages must come from the code."* and *"One folder per endpoint. Cover the success path and every misuse case in docs/API.md. Each request has pm.test scripts asserting status code and key response fields."* | Not recorded: Cursor did not expose a session token total (see `as8199-Ai-usage.md`) |
| **Claude** (Anthropic), model Claude Opus 5.5, claude.ai agent session — Aliasgar Sakarwala (iteration 2) | PMD and SpotBugs (`config/pmd/`, `config/spotbugs/`, `pom.xml`) and the fixes in `ResultsService` and `CountingAlgorithms`; the `build-and-test` CI job; client registration (`Client`, `ClientController`, `ClientRepository`, `RegisterClientRequest`, `ApiKeyValidator` changes); `PollView` and `readPoll`; persistent storage (`storage/` package, `PollRepository`, `BallotRepository`, datasource settings, `DataSurvivesRestartTest`, `RepositoryTest`); the tests in `client/`, `read/` and `DeletePollPartitionsTest`; Postman folders 0 and 6; the matching README, `docs/API.md` and `docs/test-partitions.md` sections | *"Why are you asking so many commands, can you not just modify the code yourself"* and *"OKay start with it, but do not add commits, once it is commiting time, tell me what you have added so that I can keep in track, what neesd to be committed and the commit messages …"* | Not recorded in full: the usage log was lost when the cloud workspace reset; only the final part was metered (788,684). The total is well above the iteration 1 session's ~13.5M (see `as8199-Ai-usage.md`) |
| **Claude Code** (Anthropic), model Claude Opus 5.5, CLI — Gabriel Mieses (iteration 2) | Poll closing times: `closing_time` in `Poll`, `PollRepository.save`, `PollController` (create and cast), `ResultsService` and the `Clock` bean in `PollApplication`; `MutableClock`, `PollClosingTimeTest`, `ClosingTimeControllerTest`, `ResultsClosingTimeTest`, `ClosingTimeHttpTest`; Postman folder 5; the closing-time parts of `docs/API.md` and this README | *"so the code doesn't have closing times? If so, maybe i should work to do that, before the client"* and *"in this new branch i just put you on, implement the closing times please. Be sure to document AI usage, and figure out the estimated tokens yourself"* | **12,318,065** measured, about **14,420,000** estimated in total for the task (see `gm3132-closing-times.md`) |
| **Claude Code** (Anthropic), model Claude Opus 5.5, CLI — Gabriel Mieses (iteration 2) | Tie handling: `tied_option_ids` and the tie rules in `CountingAlgorithms`, `CountResult` and `ResultsService`; `TieHandlingTest`, `TieResultsHttpTest` and the updated tie expectations in `CountingAlgorithmsTest` and `ResultsIntegrationTest`; the Postman tie checks; the Ties section of `docs/API.md` and change 14 in this README | *"Fix the tie logic"*, after a codebase review | **7,181,740** measured, about **8,300,000** estimated in total for the task (see `gm3132-ties.md`) |
| **Claude Code** (Anthropic), model Claude Opus 5.5, CLI — Gabriel Mieses (iteration 2) | PostgreSQL integration tests (#49): `PostgresStorageTest` and `PostgresRestartTest`, the Testcontainers dependencies and version pin in `pom.xml`, the CI step that fails if they are skipped, and their README text | Asked how to use a real database, then to write the tests issue #49 asks for | **8,714,645** measured, about **9,700,000** estimated in total for the task (see `gm3132-postgres-tests.md`) |
| **Claude Code** (Anthropic), model Claude Opus 5.5, CLI — Gabriel Mieses (iteration 2) | Class and internal integration tests (#48): `PollControllerClassTest`, `ResultsServiceClassTest`, `CreateThenReadPollIntegrationTest`, `DeletePollIntegrationTest`, the move of the integration tests into `integration/`, the `// Test level:` comment on every test class, and the README and partitions-doc text | Asked whether issue #48 was done and safe to do, then to do it | **10,288,571** measured, about **11,400,000** estimated in total for the task (see `gm3132-class-integration-tests.md`) |
| **Claude Code** (Anthropic), model Claude Opus 5.5, VS Code extension — Jason Dixon (iteration 2) | The whole client program in `client/` (all 10 classes, 7 test files, `pom.xml`, SpotBugs exclusions); the `client` CI job; `client/README.md`; `docs/E2E-CHECKLIST.md`; the Client program sections of this README | Summarized in `jkd2146-client-program.md` rather than quoted: catch up on the team's iteration 2 plan and open issues, propose a plan before writing code, then implement the chosen issues (#39, #41, #42) as separate commits | **15,454,776** total for the iteration 2 part of the session (136 input, 102,038 output, 413,064 cache write, 14,939,538 cache read; see `jkd2146-client-program.md`) |

Per-task write-ups, including each author's own recorded session token totals, are in
`docs/ai-usage/`: `gm3132-create-poll.md`, `gm3132-closing-times.md`, `gm3132-ties.md`, `gm3132-postgres-tests.md`, `gm3132-class-integration-tests.md`, `jbdiei-cast-ballot.md`, `jbdiei-iteration2.md`, `jkd2146-delete-poll.md`, `jkd2146-client-program.md`,
`Haoran-ai-usage.md` and `as8199-Ai-usage.md`. The counts above are each author's **whole session**, not just the
task named in the row, and they are not directly comparable: the Claude Code totals count
cache reads (which dominate them) while the Codex total counts cached input separately.

### Marking of AI-generated code

AI-generated or AI-debugged code is marked in the source with a Javadoc line or comment
naming the tool and the reviewer, in one of these forms:

- `AI-generated with Claude Code (Opus 5.5); reviewed and tested by <name>.`
- `AI-generated with OpenAI Codex; integration tested by Haoran (@lek1ma).`
- `AI-generated with Cursor Agent (Claude Opus 5); reviewed and tested by Aliasgar Sakarwala.`
  (XML comments in `pom.xml` and `config/checkstyle/checkstyle.xml`)
- `AI-generated with Claude (Anthropic); reviewed by Aliasgar Sakarwala (as8199).`
  (the PMD, SpotBugs and database blocks in `pom.xml`, `config/pmd/ruleset.xml`,
  `config/spotbugs/exclude.xml`, `.github/workflows/CI.yml`, the `ResultsService.ResultResponse`
  constructor, client registration, `PollView` and reading a poll, the `storage/` package and
  the repositories built on it, their tests, and the Static analysis and Continuous integration
  sections of this README)

Every file listed as AI-generated in `docs/ai-usage/` carries one of these markers, naming
the tool that produced it.
