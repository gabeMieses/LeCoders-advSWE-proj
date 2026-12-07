# AI usage: Client program, its README and the end-to-end checklist (Jason Dixon, jkd2146)

Tasks (iteration 2): issue #39, the client program (election simulator); #41, the client
README; #42, the end-to-end checklist for the client against the service. All on the branch
`feat/client-program`.

## Tool

| | |
|---|---|
| Tool | Claude Code (Anthropic), VS Code extension |
| Model | Claude Opus 5.5 (`claude-opus-5-5`) |
| Where we got it | <https://claude.com/claude-code>, signed in with a personal Claude account |
| Date used | 2026-12-07, one session (the same session as my iteration 1 work, continued) |

## Prompts

These are my prompts, word for word:

1. I shared eight screenshots of our team chat about splitting up iteration 2, and wrote:
   > tell me your plans of what to do before doing it, ofc youll need to get up to date i believe
2. After reading Claude's plan:
   > i think I'll take 39 41 and 42, I also just approved to 2 pr's, so take a look

My standing instruction from iteration 1 also applied: commits go under my name only, with no
AI co-author line, and the work is split into separate commits.

## How I used it

1. **Catching up and planning.** Claude read the chat screenshots, the open issues, and the
   commits merged since iteration 1, including the two PRs I had just approved (#65, #66).
   It proposed a plan before writing any code. I chose the three issues I would take.
2. **Design (proposed by Claude, which I accepted):**
   - a separate Maven project in `client/` that shares no code with the service and calls it
     only over HTTP
   - one saved API key per named instance, so several instances can run at once
   - a `simulate` command that draws weighted random ballots (Plackett-Luce), repeatable
     from a seed
   - a `compare` command that counts the same ballots by all three methods
3. **Implementation, in separate commits.** Claude wrote the code and tests for each step and
   ran `mvn verify` each time (tests, 80% branch coverage gate, Checkstyle, PMD, SpotBugs),
   fixing what the tools reported before committing:
   1. HTTP wrapper for every endpoint (`PollServiceClient`)
   2. Per-instance key files (`InstanceStore`)
   3. A command for every endpoint (`PollClientCli`)
   4. `simulate` and `compare`
   5. A `client` job in CI
   6. The client README (#41)
   7. A fix for two wrong error prefixes, found during the end-to-end run
   8. The end-to-end checklist (#42)
4. **Running it for real.** Claude started the service locally and ran the whole checklist
   through the client: two instances, a nine-ballot election with winners worked out by hand
   (plurality, ranked choice and Borda), a poll that closes, seeded simulations, and
   owner-only delete. The run found that `simulate` on a closed poll printed a made-up
   `Error 400` and that an unreachable service's error was missing a colon. Both were fixed
   and tested, then the steps were run again. The cloud run waits for the deployment (#38).

## AI-generated code

All of the client's code and tests were AI-generated and then reviewed by me. Each file is
marked in its header with: "AI-generated with Claude Code (Opus 5.5); reviewed and tested by
Jason Dixon."

| File | What was generated |
|---|---|
| `client/pom.xml` | whole file: build, shaded jar, the same quality plugins as the service |
| `client/config/spotbugs/exclude.xml` | whole file (one exclusion, with its reason) |
| `client/src/main/java/com/lecoders/client/*.java` | all 10 classes: `PollClientMain`, `PollClientCli`, `PollService`, `PollServiceClient`, `ServiceException`, `InstanceStore`, `BallotGenerator`, `PollView`, `CommandLine`, `UsageException` |
| `client/src/test/java/com/lecoders/client/*.java` | all 7 test files (80 tests), including the `FakePollServer` test double |
| `.github/workflows/CI.yml` | the `client` job |
| `client/README.md`, `docs/E2E-CHECKLIST.md` | whole files |
| `README.md` | the "Client program" section and the "Client tests and end-to-end checklist" subsection |

This doc was also drafted with Claude.

## Tokens used

Counted from Claude Code's session log, from my first iteration 2 prompt up to writing this
doc. Each response is counted once. The count covers catching up, planning,
implementation, the end-to-end run, both documents and this file.

| Token type | Count |
|---|---|
| Input (not cached) | 136 |
| Output | 102,038 |
| Cache write | 413,064 |
| Cache read | 14,939,538 |
| **Total** | **15,454,776** |

Most of the total is cache reads: Claude Code sends the conversation so far again with each
step, and the cached part is counted every time.
