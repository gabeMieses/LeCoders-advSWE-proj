# AI usage: Iteration 2 (JB Diei, jed2221)

Tasks: fix the cast-ballot edge cases found in the iteration 1 demo (PR #29), fix the
SpotBugs failure that followed (PR #58), equivalence partitions for cast ballot (issue #44,
PR #63) and for create and read poll (issue #43, PR #64), the expanded Postman API tests
(issue #47, PR #70), the third-party disclosure and project board (issue #52, PR #73), the
cloud deployment to Google Cloud Run and Cloud SQL (issue #38, PR #75), and this doc
(issue #53). Iteration 1 is in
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

7. Third-party code and board: *"lets work on 52 now"*. When Claude suggested asking for the
   board to be made public, I corrected it:

   > we have all the reviewers as read roles on the board, so it is all good, the assignment doesnt directly call for public

8. Cloud deployment: *"for the GCP, I was given a code for credits but I do not know how to apply it"*, then:

   > are you able to do the services then the rest, I believe I added everyone

9. Each task ended with *"yes commit and open a PR"*.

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
7. **Third-party code and project board (issue #52, PR #73).** Claude searched the
   iteration 2 code (client, CI workflow, Testcontainers tests, demo script, Postman
   collections, PMD and SpotBugs config) for copied code and source links and found none. It
   updated the README's Third-party code section with the libraries and CI tools that were
   missing from it. It found that the README wrongly said there was no project board,
   checked the board after I gave the GitHub CLI project access, linked it in the README, and
   moved my cards to the right columns. I decided the board stays private, since the
   reviewers already have read access.
8. **Cloud deployment (issue #38, PR #75).** Claude explained how to redeem the education
   credit code and whether entering a card was safe, then:
   - installed the Google Cloud CLI and checked that the project was billed to the education
     credits, not my card;
   - turned on the needed APIs and created the Cloud SQL PostgreSQL 16 instance on the
     smallest tier, after asking me first because it costs money each month;
   - wrote the `Dockerfile` and two deploy scripts. `deploy/setup-cloud.sh` makes the
     database, user and a random password that is stored only in Secret Manager and never
     shown; `deploy/deploy.sh` builds with Cloud Build and deploys to Cloud Run;
   - added Google's Cloud SQL socket factory to `pom.xml` so the service reaches the
     database without a public allow-list;
   - deployed, confirmed from the logs that the service used Cloud SQL and not the
     in-memory database, and ran the full Postman collection against the public URL;
   - ran the persistence collections with Cloud Run switched to a fresh container in
     between, to show the data survives;
   - wrote the README's Cloud deployment section and the cloud Postman environment.

   I created the Google Cloud project, redeemed the credits, and gave the team and our
   mentor access to it myself.
9. **This doc (issue #53).** Claude counted the tokens below from the session log and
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
| `README.md` | the iteration 2 parts of Third-party code and Project management | #73 |
| `Dockerfile`, `.dockerignore`, `.gcloudignore` | whole files | #75 |
| `deploy/setup-cloud.sh`, `deploy/deploy.sh` | whole files | #75 |
| `pom.xml` | the Cloud SQL socket factory dependency | #75 |
| `postman/cloud.postman_environment.json` | whole file | #75 |
| `README.md` | the Cloud deployment section | #75 |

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
| Third-party code and project board (PR #73) | 13,670 | 5,474,232 |
| Cloud deployment (PR #75) | 21,722 | 9,078,763 |
| Git help and branch questions | 2,161 | 928,952 |
| Status checks, checking teammates' work and picking the next issue | 14,628 | 4,588,694 |
| This doc (#53), first version and the update for #52 and #38 | 23,027 | 5,272,265 |

### Whole iteration 2

Counted up to when this doc was written.

| Token type | Count |
|---|---|
| Input (not cached) | 586 |
| Output | 213,837 |
| Cache write | 797,934 |
| Cache read | 47,025,907 |
| **Total** | **48,038,264** |
