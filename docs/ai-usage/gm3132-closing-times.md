# AI usage: Poll closing times (Gabriel Mieses, gm3132)

Task: the proposal's optional poll **closing time**, and refusing ballots once a poll has
closed (iteration 2). Before this, both were listed under "Not implemented yet" in the
README, and `PollController.castBallot` held a `TODO` for them.

## Tool

| | |
|---|---|
| Tool | Claude Code (Anthropic), CLI |
| Model | Claude Opus 5.5 (`claude-opus-5-5`) |
| Where we got it | <https://claude.com/claude-code>, signed in with a personal Claude account |
| Date used | 2026-12-04, in the same session as the election simulator client |

## Primary prompts

1. Planning:

   > so the code doesn't have closing times? If so, maybe i should work to do that, before the client

2. Implementation:

   > in this new branch i just put you on, implement the closing times please. Be sure to document AI usage, and figure out the estimated tokens yourself

## How I used it

1. **Planning.** Claude confirmed that closing times were missing and proposed a design:
   - an optional `closing_time` on create;
   - refusing ballots once a poll has closed;
   - `closed` in results;
   - an injectable `Clock` so tests can set the time exactly.

   It listed the decisions to make: what happens exactly at the closing time, and which
   status code to return.
2. **Decisions** (proposed by Claude, accepted by me):
   - `closing_time` is an ISO-8601 timestamp **with a time zone**, strictly in the future;
   - a poll is closed **from** its closing time, so a ballot at exactly that instant is
     refused;
   - a closed poll returns **400**, matching the proposal's status list for cast ballot;
   - the closed check runs after the API key and poll id checks but before the body;
   - results stay readable and add `closing_time` and `closed`.
3. **Code.** Claude changed:
   - `Poll`: the new field, a 5-argument constructor so teammates' code and tests still
     compile, and `isClosedAt`;
   - `PollRepository.save`, which would otherwise have dropped the closing time when
     assigning an id;
   - `PollController`: parsing on create, the check on cast, and a `LinkedHashMap` response
     because `Map.of` cannot hold the `null` of a poll without a closing time;
   - `ResultsService`;
   - `PollApplication`: the `Clock` bean. This also made the old PMD `UseUtilityClass`
     suppression unnecessary, so it was removed.

   All 237 existing tests still passed unchanged.
4. **Tests.** Claude added the `MutableClock` test double and four test classes, 42 tests in
   all. They cover every valid and invalid `closing_time` partition and the closing boundary
   at 1 ms before, exactly at, and 1 ms after. The first run had 14 failures, all from tests
   reading the error `message`. The test `application.properties` does not turn on
   `server.error.include-message`, so Claude switched to the `status().reason(...)` style the
   other tests use.

   Final result:
   - `mvn verify`: 279 tests pass, with 0 Checkstyle, PMD and SpotBugs findings, and branch
     coverage of 141/144 (97.9%);
   - Newman: 82 requests and 156 assertions pass against a freshly started service.
5. **Docs and API tests.**
   - `docs/API.md`: Claude updated the create, cast and results references, every example
     response (real output captured from a running service), the call-order rules, and added
     misuse examples 13 and 14.
   - Postman: Claude replaced the old "unknown `closing_time` is ignored" request with folder
     5, "Closing times", which waits for a poll to close. Its first attempt re-formatted the
     whole collection file, so it restored the file and redid the change as small text edits
     to keep the diff readable.
   - `README.md`: Claude updated changes 1, 2 and 9, the test table and this doc's row.

## AI-generated code

All code and tests below were AI-generated, then reviewed and tested by me. Each one is
marked in the source with a comment or Javadoc line: "AI-generated with Claude Code (Opus
5.5); reviewed and tested by Gabriel Mieses."

| File | What was generated |
|---|---|
| `src/main/java/com/lecoders/poll/Poll.java` | `closingTime`, the 5-argument constructor, `isClosedAt` |
| `src/main/java/com/lecoders/poll/PollRepository.java` | keeping `closingTime` in `save` |
| `src/main/java/com/lecoders/poll/PollController.java` | `closing_time` in `CreatePollRequest`, the `Clock` constructor parameter, `parseClosingTime`, the create response, the closed-poll check in `castBallot` |
| `src/main/java/com/lecoders/poll/PollApplication.java` | the `clock()` bean (and removal of the now-unneeded PMD suppression) |
| `src/main/java/com/lecoders/poll/results/ResultsService.java` | the `Clock` constructor, `closing_time` and `closed` in `ResultResponse` |
| `src/test/java/com/lecoders/poll/support/MutableClock.java` | whole file |
| `src/test/java/com/lecoders/poll/poll/PollClosingTimeTest.java` | whole file (8 tests) |
| `src/test/java/com/lecoders/poll/poll/ClosingTimeControllerTest.java` | whole file (27 tests) |
| `src/test/java/com/lecoders/poll/results/ResultsClosingTimeTest.java` | whole file (5 tests) |
| `src/test/java/com/lecoders/poll/results/ClosingTimeHttpTest.java` | whole file (2 tests) |
| `postman/LeCoders-poll-service.postman_collection.json` | folder 5, its three collection variables, one sentence of the description; removal of "201 unknown closing_time field is ignored" |
| `docs/API.md` | the closing-time text, examples 13 and 14, and the added fields in every example response |
| `README.md` | changes 1, 2 and 9, the endpoint summary, the closing-time test rows, the API tests line, this doc's row |

This doc was also drafted with Claude.

## Tokens used

Counted from Claude Code's session log (`f7ea20d8-….jsonl`): the `usage` of every assistant
message from the implementation prompt onwards, each message counted once. Most of each total
is cache reads: every reply re-reads the conversation so far, which by this point included
the whole earlier client work.

### Per prompt

| Work | Output | Total |
|---|---|---|
| Prompt 1: planning (whether closing times exist, and the design) | 1,247 | 268,322 |
| Prompt 2, measured: code, tests, API docs, Postman, README, up to starting this doc | 49,796 | 12,049,743 |
| Prompt 2, estimated: this doc, the final `mvn verify` and the summary (about 6 more replies at about 350,000 each) | about 5,000 | about 2,100,000 |

### Whole task

| Token type | Measured | Estimated final |
|---|---|---|
| Input (not cached) | 74 | about 90 |
| Output | 51,043 | about 56,000 |
| Cache write | 88,500 | about 100,000 |
| Cache read | 12,178,448 | about 14,260,000 |
| **Total** | **12,318,065** | **about 14,420,000** |
