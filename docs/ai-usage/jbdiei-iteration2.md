# AI usage: Iteration 2 (JB Diei, jed2221)

Tasks: fix the cast-ballot edge cases found in the iteration 1 demo (PR #29), fix the
SpotBugs failure that followed (PR #58), equivalence partitions for cast ballot (issue #44,
PR #63) and for create and read poll (issue #43, PR #64), the expanded Postman API tests
(issue #47, PR #70), and this doc (issue #53). Iteration 1 is in
[jbdiei-cast-ballot.md](jbdiei-cast-ballot.md).

## Tool

| | |
|---|---|
| Tool | Claude Code (Anthropic), VS Code extension |
| Model | Claude Opus 5.5 (`claude-opus-5-5`) |
| Where we got it | <https://claude.com/claude-code>, signed in with a personal Claude account |
| Dates used | 2026-12-03 to 2026-12-08, one long session |

## Primary prompts

1. Planning, with the iteration 2 assignment PDF attached:

   > these are the next steps for remainder of the assignment. what would be a good first steps given my role and things to fix so far. during our demo, there were some edge cases regarding my endpoint such as different naiming schemes that I didn't check for, and other error handling

2. When Claude started probing the whole service, I narrowed it:

   > make sure to mainly check the one that I had responsibvility for which was the casting ballot

3. Implementation: *"go ahead and start on steps 1-3"*
4. CI fix: *"my merge failed CI because"*, followed by a teammate's note that `CastBallotRequest` needed a constructor that copies the list.
5. Partitions: *"are you able to see issue #44 that is assigned to me"*, then *"yes do those"*;
   *"alright lets work on issue #43 now. Since my work has not been merged yet into main, is it still smart to work on it off of this branch ?"*
6. API tests:

   > lets work on 47. I don't want to do 50 yet because there are still more things to add, thus will decrease the branch coverage right ? want to wait till that is all taken care of to properlyget the right repoty

7. Each task ended with *"yes commit and open a PR"*.

## How I used it

1. **Demo edge cases (PR #29).** Claude sent real requests to a running service to find
   what the iteration 1 cast-ballot endpoint got wrong. It found that:
   - camelCase keys like `voterId` were silently ignored;
   - padded voter ids counted as new voters;
   - fractional, string and very large option ids were accepted or caused 500s;
   - error messages exposed Java class names.

   It then wrote `CastBallotRequest.parse`, which reads the body field by field: unknown
   fields are rejected and named, there is no type conversion, `voter_id` is trimmed and at
   most 100 characters, and each problem has its own 400 message. A small exception
   handler gives a clean message for empty or broken JSON. I chose the rules (trim voter
   ids, keep them case-sensitive, 100-character limit, reject instead of ignore unknown
   fields).
2. **SpotBugs fix (PR #58).** After #29 merged, main's CI failed on SpotBugs
   `EI_EXPOSE_REP`. A teammate pointed out the fix; Claude added the record constructor that
   copies the ranking and a test that the list cannot be changed.
3. **Cast ballot partitions (issue #44, PR #63).** Claude listed every input's partitions
   and boundaries, found the ones without a test (deleted poll, non-numeric poll id, option
   ids at 0 and n − 1, a ranking longer than the option count, a voter who voted on a
   different poll), added them, and started `docs/test-partitions.md` with one table per
   input.
4. **Create and read poll partitions (issue #43, PR #64).** Partitioning create poll showed
   real bugs: options differing only by case or padding counted as different, numbers were
   accepted as text, there were no length or count limits, and misspelled fields were
   ignored. Claude asked whether to only document them or to fix them; I chose to fix and
   test them. It moved the validation into `CreatePollRequest` (same style as
   `CastBallotRequest`), added unit and controller tests, the "Create poll and read poll"
   section of `docs/test-partitions.md`, and updated `docs/API.md`. I decided to base the
   branch on the unmerged #63 branch and retarget it to main after #63 merged.
5. **Postman API tests (issue #47, PR #70).** Claude checked the actual error messages
   against a running service, then wrote a script (not committed) that added to the existing
   collection without changing the original requests:
   - 60 requests for every remaining partition and boundary of create poll, cast ballot and
     delete poll;
   - folder 7, 12 requests with two clients sharing a poll;
   - two persistence collections: write data, restart the service on an H2 file
     database, read it back.

   It added the persistence run to CI, refreshed the reports in `reports/postman/` and
   wrote `docs/api-test-partitions.md`. Its first run had one failure, a bug in its own
   script, which it fixed. It also found that a key with surrounding spaces behaves
   differently over real HTTP than in MockMvc, and documented that instead of testing it.
6. **Git help.** Pulling main into my branch, whether to cancel a PR after a teammate
   merged first (no: merge main in and push), one branch per fix, and stacked PRs.
7. **This doc (issue #53).** Claude counted the tokens below from the session log and
   marked three iteration 1 pieces that were never marked in the source:
   `saveIfFirstVote`, `findById` and `MockApiKeys`.

Every change was checked with `mvn verify` (tests, JaCoCo, Checkstyle, PMD and SpotBugs)
before committing, and each PR passed CI.

## AI-generated code

All code, tests and docs below were AI-generated, then reviewed and tested by me. Each is
marked in the source with a comment or Javadoc line: "AI-generated with Claude Code (Opus
5.5); reviewed and tested by JB Diei."

| File | What was generated | PR |
|---|---|---|
| `src/main/java/com/lecoders/poll/CastBallotRequest.java` | whole file | #29, #58 |
| `src/main/java/com/lecoders/poll/CreatePollRequest.java` | whole file | #64 |
| `src/main/java/com/lecoders/poll/PollController.java` | `castBallot` and `createPoll` changed to use the two parsers; `handleUnreadableBody` | #29, #64 |
| `src/test/java/com/lecoders/poll/ballot/CastBallotRequestTest.java` | whole file | #29, #58 |
| `src/test/java/com/lecoders/poll/ballot/CastBallotControllerTest.java` | demo edge-case tests, `createThreeOptionPoll` and the issue #44 tests | #29, #63 |
| `src/test/java/com/lecoders/poll/poll/CreatePollRequestTest.java` | whole file | #64 |
| `src/test/java/com/lecoders/poll/poll/CreatePollControllerTest.java` | the issue #43 tests and `withOptionCount` | #64 |
| `docs/test-partitions.md` | intro and the "Cast ballot and closing time" and "Create poll and read poll" sections | #63, #64 |
| `docs/API.md` | cast-ballot and create-poll body rules and 400 rows | #29, #64 |
| `postman/LeCoders-poll-service.postman_collection.json` | the requests added at the end of folders 1, 2 and 4, and folder 7 | #70 |
| `postman/persistence-1-write…`, `postman/persistence-2-read-after-restart…` | whole files | #70 |
| `.github/workflows/CI.yml` | the "API tests across a service restart" step | #70 |
| `docs/api-test-partitions.md` | whole file | #70 |

## Tokens used

Counted from Claude Code's session log, which records the tokens of every reply. Most of
each total is cache reads: every reply re-reads the conversation so far. The same session
also held an unrelated course assignment in November (1,109,141 tokens), which is not
counted here.

### Per task

| Task | Output | Total |
|---|---|---|
| Planning and demo edge cases (PR #29) | 32,681 | 4,493,578 |
| SpotBugs fix (PR #58) | 5,910 | 2,141,826 |
| Cast ballot partitions (PR #63) | 16,823 | 3,777,936 |
| Create and read poll partitions (PR #64) | 41,386 | 8,505,124 |
| Postman API tests (PR #70) | 41,829 | 3,776,894 |
| Git help and branch questions | 2,161 | 928,952 |
| Status checks and picking the next issue | 5,986 | 989,579 |
| This doc (#53) | 12,297 | 2,211,377 |

### Whole iteration 2

Counted up to when this doc was written.

| Token type | Count |
|---|---|
| Input (not cached) | 346 |
| Output | 159,073 |
| Cache write | 713,493 |
| Cache read | 25,952,354 |
| **Total** | **26,825,266** |
