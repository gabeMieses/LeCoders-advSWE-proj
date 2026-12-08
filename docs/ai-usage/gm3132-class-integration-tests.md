# AI usage: class tests and internal integration tests (Gabriel Mieses, gm3132)

Task: issue #48, "Class tests and internal integration tests" (iteration 2). Many class and
integration tests already existed from earlier issues, but they were spread across seven
packages, most did not say what they integrate, and a few pieces the issue lists were
missing.

## Tool

| | |
|---|---|
| Tool | Claude Code (Anthropic), CLI |
| Model | Claude Opus 5.5 (`claude-opus-5-5`) |
| Where we got it | <https://claude.com/claude-code>, signed in with a personal Claude account |
| Date used | 2026-12-07 |

## Primary prompts

1. Planning: a screenshot of issue #48, then:

   > so there's an issue with doing this?

2. Implementation:

   > So its fine to do the ticket? If so, make a new branch, and do it

## How I used it

1. **Audit.** Claude listed every test class with its test count, type (unit, `@WebMvcTest`,
   `@RepositoryTest`, `@SpringBootTest`) and header, and mapped them to the issue's list.
   Already covered: `CountingAlgorithms`, `ApiKeyValidator`, the client and repository
   classes, create-then-read, vote-then-count and registration-to-every-endpoint. Missing:
   - a class test of `PollController` across its methods;
   - a class test of `ResultsService` with real objects (the existing one mocks storage);
   - results returning 404 after a delete;
   - the issue's example of rerunning the `DeletePollControllerTest` scenarios on real
     repositories;
   - the `integration` package and the header labels.
2. **Safety check.** Before moving teammates' files, Claude checked that every remote branch
   was already merged, so the move could not cause conflicts for unfinished work.
3. **Package.** Seven integration tests were moved into `integration/` with `git mv`, so
   their history follows them. `ResultsTestFixtures` became public so the moved
   `ResultsIntegrationTest` can still share its elections.
4. **New tests (27).**
   - `PollControllerClassTest` (5): the controller's four methods called directly in
     sequence on the real repositories.
   - `ResultsServiceClassTest` (4): results called again as ballots are added and removed.
   - `CreateThenReadPollIntegrationTest` (2): checks the stored row between create and read.
   - `DeletePollIntegrationTest` (16): results, read, cast and delete all 404 after a delete,
     plus every `DeletePollControllerTest` scenario reused with real repositories.
5. **Labels.** Every test class got a `// Test level:` comment above its Javadoc saying
   whether it is a unit, class, endpoint, internal or external integration test and what it
   integrates. The README gained an assembly-to-tests table, and `docs/test-partitions.md`
   the new delete tests.
6. **Problems found by the full build.**
   - One teammate test, `StorageAndAuthTest`, failed. It expects poll 1 to start with no
     ballots, and the move made `ResultsIntegrationTest`, which shares its cached Spring
     context, run before it. Claude added `@DirtiesContext(AFTER_CLASS)` to
     `ResultsIntegrationTest` and to both new class tests, so none of them leaves data for
     later classes.
   - 15 Checkstyle findings in the new code (Javadoc on the now-public fixture methods,
     indentation, one long line, variable distance) were fixed.
7. **Result.** `mvn clean verify`: 563 tests, 0 failures, 0 skipped (the PostgreSQL tests ran
   against Docker), 0 Checkstyle, PMD and SpotBugs findings, coverage gate passed.

## AI-generated code

All code and tests below were AI-generated, then reviewed and tested by me, and marked with
"AI-generated with Claude Code (Opus 5.5); reviewed and tested by Gabriel Mieses."

| File | What was generated |
|---|---|
| `src/test/java/com/lecoders/poll/poll/PollControllerClassTest.java` | whole file (5 tests) |
| `src/test/java/com/lecoders/poll/results/ResultsServiceClassTest.java` | whole file (4 tests) |
| `src/test/java/com/lecoders/poll/integration/CreateThenReadPollIntegrationTest.java` | whole file (2 tests) |
| `src/test/java/com/lecoders/poll/integration/DeletePollIntegrationTest.java` | whole file (16 tests) |
| every other test class | the `// Test level:` comment only; for the seven moved classes also the package line and imports, and in `ResultsIntegrationTest` the `@DirtiesContext` line |
| `src/test/java/com/lecoders/poll/results/ResultsTestFixtures.java` | `public` modifiers and their Javadoc |
| `README.md`, `docs/test-partitions.md` | moved paths, the new test rows, the assembly table, the test count, this doc's row |

This doc was also drafted with Claude.

## Tokens used

Counted from Claude Code's session log (`f7ea20d8-….jsonl`): the `usage` of every assistant
message, each message counted once. Most of each total is cache reads: every reply re-reads
the conversation so far.

| Work | Output | Total |
|---|---|---|
| Planning: auditing the tests against issue #48 and checking for unmerged branches | 5,627 | 2,264,596 |
| Implementation, measured: moves, new tests, labels, docs, fixes, up to starting this doc | 37,168 | 8,023,975 |
| Implementation, estimated: this doc, the final checks and the summary (about 4 more replies at about 280,000 each) | about 4,000 | about 1,100,000 |
| **Whole task** | **about 47,000** | **about 11,400,000** |
