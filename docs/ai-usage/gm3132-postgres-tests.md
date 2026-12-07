# AI usage: PostgreSQL integration tests (Gabriel Mieses, gm3132)

Task: issue #49, "External integration tests: real database" (iteration 2). Storage already
ran through Spring Data JPA, but every test used in-memory H2, so nothing showed that the
service works on PostgreSQL, the database the cloud deployment uses.

## Tool

| | |
|---|---|
| Tool | Claude Code (Anthropic), CLI |
| Model | Claude Opus 5.5 (`claude-opus-5-5`) |
| Where we got it | <https://claude.com/claude-code>, signed in with a personal Claude account |
| Date used | 2026-12-07 |

## Primary prompts

1. Planning:

   > So we don't havea database yet? How would I (you) go about doing that?

   > so the ticket needs tests?

2. Implementation:

   > yes, make the branch and write the tests

## How I used it

1. **Planning.** Claude explained that the database layer already existed, with H2 by
   default and PostgreSQL through `DB_URL`, and walked me through running the service on a
   local PostgreSQL in Docker. It then read issue #49 and listed what the tests had to
   cover.
2. **Setup.**
   - Claude added `spring-boot-testcontainers`, `org.testcontainers:junit-jupiter` and
     `org.testcontainers:postgresql` at test scope.
   - The first trial test could not reach Docker. Testcontainers 1.21.3, the version Spring
     Boot manages, uses a Docker API version that Docker Engine 29 rejects with "Status
     400". Claude pinned 1.21.4, which fixes it, and the trial then started PostgreSQL. The
     trial test was deleted afterwards.
3. **Tests.**
   - `PostgresStorageTest` (12 tests) covers what the issue lists, and more:
     - option and ranking order;
     - the unique (poll_id, voter_id) constraint, including with the repository's own check
       bypassed;
     - 20 simultaneous votes by one voter;
     - deleting a poll and its ballots;
     - client keys;
     - maximum-length and non-ASCII text;
     - closing-time precision: PostgreSQL keeps microseconds, so nanoseconds are rounded.
   - `PostgresRestartTest` (2 tests) starts the whole service three times against one
     database and checks over HTTP that keys, polls, ballots and results survive restarts.
   - Its first run failed with 401 after the restart. Claude found the cause in the test,
     not the service: `SpringApplicationBuilder.properties()` sets lowest-priority defaults,
     so the test configuration's `ddl-auto=create-drop` dropped the tables on shutdown.
     Passing the settings as command-line arguments fixed it. The failure also showed that
     the test really detects lost data.
4. **Skipping and CI.**
   - Both classes use `@Testcontainers(disabledWithoutDocker = true)`, so a teammate without
     Docker can still build. Claude checked this by pointing Testcontainers at a missing
     socket: all 14 tests were skipped and the build passed.
   - So that a skip cannot pass unnoticed in CI, Claude added a workflow step that fails if
     either report shows skipped tests. It ran that step's script locally against both the
     skipped and the real reports: it failed and passed respectively.
5. **Result.**
   - `mvn clean verify`: 536 tests pass, including all 14 PostgreSQL tests with none
     skipped. Checkstyle, PMD and SpotBugs report 0 findings, and branch coverage is
     217/218.
   - Claude also updated the README: prerequisites, the Database section with the local
     PostgreSQL commands, the testing tools, the test table, the CI description and the
     run results.

## AI-generated code

All code and tests below were AI-generated, then reviewed and tested by me, and marked with
"AI-generated with Claude Code (Opus 5.5); reviewed and tested by Gabriel Mieses."

| File | What was generated |
|---|---|
| `src/test/java/com/lecoders/poll/postgres/PostgresStorageTest.java` | whole file (12 tests) |
| `src/test/java/com/lecoders/poll/postgres/PostgresRestartTest.java` | whole file (2 tests) |
| `pom.xml` | the three Testcontainers test dependencies and the `testcontainers.version` 1.21.4 override |
| `.github/workflows/CI.yml` | the "Check the PostgreSQL integration tests ran" step and the header comment change |
| `README.md` | the Docker prerequisite, the PostgreSQL text in Database, the external-integration bullet in the testing tools, the two test rows, the CI step, the run results, this doc's row |

This doc was also drafted with Claude.

## Tokens used

Counted from Claude Code's session log (`f7ea20d8-….jsonl`): the `usage` of every assistant
message, each message counted once. Most of each total is cache reads: every reply re-reads
the conversation so far.

| Work | Output | Total |
|---|---|---|
| Planning: the database explanation, the local PostgreSQL steps, reading issue #49 | 4,974 | 1,828,505 |
| Implementation, measured: dependencies, tests, CI step, README, up to starting this doc | 24,734 | 6,886,140 |
| Implementation, estimated: this doc, the final checks and the summary (about 4 more replies at about 260,000 each) | about 4,000 | about 1,000,000 |
| **Whole task** | **about 34,000** | **about 9,700,000** |
