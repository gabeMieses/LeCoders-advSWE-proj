# AI usage: Tie handling in results (Gabriel Mieses, gm3132)

Task: stop reporting ties as wins (iteration 2). Before this, when options shared the top
score, `CountingAlgorithms` gave the win to the lowest option id. A 1–1 plurality vote came
back as `"winning_option_id": 0`, and nothing told the client that it was really a tie.
Ranked choice broke a tie for last place by eliminating the highest id, even when an
earlier round showed which tied option was weaker.

## Tool

| | |
|---|---|
| Tool | Claude Code (Anthropic), CLI |
| Model | Claude Opus 5.5 (`claude-opus-5-5`) |
| Where we got it | <https://claude.com/claude-code>, signed in with a personal Claude account |
| Date used | 2026-12-05 |

## Primary prompts

1. Review that found the problem:

   > look again at the codebase, what more needs to be done, besides documentation and uploading to cloud? Make sure the system is robust, and test for edge cases, and unexpected behavior, and anything else that might be good to have for the core functionality of the service

2. Implementation:

   > made a new branch that you're on now. Fix the tie logic

## How I used it

1. **Review.** Claude started the service and sent it edge-case requests. With one vote
   each for two options, the results named option 0 the winner. This was one of the
   findings in its review.
2. **Decisions** (proposed by Claude, accepted by me):
   - **Tie for the win:** `winning_option_id` is `null`, and a new field,
     `tied_option_ids`, lists the tied options in ascending id order. It is `[]` when there
     is a winner, and also when there are no ballots, since "no votes" is not a tie.
   - **Ranked choice, every remaining option level:** counting stops in that round with a
     tie, instead of eliminating one option by id. This covers 2–2 between the last two and
     2–2–2 in round 1.
   - **Ranked choice, tie for last place:** some option still has to go. The earlier rounds
     decide, most recent first: the tied option with fewer votes in the latest round where
     they differed is eliminated. Only if they were level in every round is the highest
     id eliminated, as before.
   - Claude explained why it rejected two alternatives:
     - Eliminating every option tied for last at once can remove options whose combined
       votes would have won.
     - Trying every possible elimination order takes exponential time.
3. **Code.**
   - `CountingAlgorithms`: added `leaders`, `lastPlace` and `fewest`, which replace
     `winner`. Ranked choice detects the "everyone level" tie.
   - `CountResult` and `ResultsService.ResultResponse`: new `tied_option_ids` field, copied
     to an unmodifiable list.
   - Claude removed a check for zero active ballots, after showing it can no longer happen:
     a remaining option always keeps the ballots that put it ahead.
4. **Tests.**
   - Running the existing suite first, 8 tests failed. Every one encoded the old "lowest id
     wins" rule, for example a 2–2–2 split where option 0 "won". Claude changed only those
     expectations, and changed the ballots in
     `exhaustedVotesLeaveMajorityDenominatorAndTotalStaysFixed` so it still tests what its
     name says. Each changed test carries the AI marker.
   - It added `TieHandlingTest` (17 tests) and `TieResultsHttpTest` (3). Two of its own
     tests were wrong at first:
     - One clear-winner example was in fact a Borda tie.
     - A Borda example had tied first choices too, so it didn't show what its name claimed.

     Claude fixed both. JaCoCo then showed one branch of `lastPlace` was untested: a tie
     settled by a recent round before the oldest round is reached. Claude added a four-round
     election that covers it.
   - Final result:
     - `mvn clean verify`: 377 tests pass, with 0 Checkstyle, PMD and SpotBugs findings,
       and branch coverage of 184/186 (98.9%);
     - Newman: 97 requests and 182 assertions pass against a freshly started service with
       no preset keys, as in CI.
5. **Docs and API tests.**
   - `docs/API.md`: rewrote the Ties section, added `tied_option_ids` to the results field
     table and to all 8 example responses, and changed the walkthrough's 2–2 plurality
     example from "option 0 wins" to a tie.
   - Postman: two requests that expected option 0 to win a tie now expect `null` and
     `[0, 1]`. Two more requests now check `tied_option_ids: []`.
   - `README.md`: change 14, the two new test classes and the latest run results.

## AI-generated code

All code and tests below were AI-generated, then reviewed and tested by me. Each one is
marked with the line "AI-generated with Claude Code (Opus 5.5); reviewed and tested by
Gabriel Mieses."

| File | What was generated |
|---|---|
| `src/main/java/com/lecoders/poll/results/CountingAlgorithms.java` | tie handling: `leaders`, `lastPlace`, `fewest`, the ranked-choice stop on a level tie, the class Javadoc on ties |
| `src/main/java/com/lecoders/poll/results/CountResult.java` | the `tied_option_ids` component and its copy |
| `src/main/java/com/lecoders/poll/results/ResultsService.java` | `tied_option_ids` in `ResultResponse` and its Javadoc |
| `src/test/java/com/lecoders/poll/results/TieHandlingTest.java` | whole file (17 tests) |
| `src/test/java/com/lecoders/poll/results/TieResultsHttpTest.java` | whole file (3 tests) |
| `src/test/java/com/lecoders/poll/results/CountingAlgorithmsTest.java` | the changed expectations in 5 tests, marked one by one |
| `src/test/java/com/lecoders/poll/results/ResultsIntegrationTest.java` | the changed tie expectation |
| `postman/LeCoders-poll-service.postman_collection.json` | the tie assertions in 4 requests, and one renamed request |
| `docs/API.md` | the Ties section, `tied_option_ids` in the field table and examples, the tied walkthrough example |
| `README.md` | change 14, the tie test rows, the run results, this doc's row |

This doc was also drafted with Claude.

## Tokens used

Counted from Claude Code's session log (`f7ea20d8-….jsonl`): the `usage` of every assistant
message, each message counted once. Most of each total is cache reads: every reply re-reads
the conversation so far.

| Work | Output | Total |
|---|---|---|
| Prompt 1: the review that found the tie problem (whole review, not just ties) | 10,291 | 1,025,713 |
| Prompt 2, measured: code, tests, API docs, Postman, README, up to starting this doc | 44,273 | 6,156,027 |
| Prompt 2, estimated: this doc, the final `mvn verify`, refreshed reports and the summary (about 5 more replies at about 220,000 each) | about 6,000 | about 1,100,000 |
| **Whole task** | **about 61,000** | **about 8,300,000** |
