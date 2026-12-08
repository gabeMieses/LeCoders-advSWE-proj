# AI usage: Aliasgar Sakarwala (as8199)

Two tools were used across both iterations:

| # | Tool | Iteration | Used for |
|---|---|---|---|
| 1 | Claude (Anthropic), claude.ai chat | 1 | Requirements breakdown, issue script, Checkstyle/JaCoCo config, README Development section, prompts for the Cursor Agent |
| 2 | Cursor Agent (Cursor IDE) | 1 | Applying the tooling to `pom.xml`, README and `docs/API.md`, Postman/Newman, reports |
| 3 | Claude (Anthropic), claude.ai agent session | 2 | Static analysis, CI, client registration, read poll, persistent storage, test partitions, PR reviews |

All AI output was reviewed, built (`mvn clean verify`) and API-tested (Newman) by me before it was committed.

---

## 1. Claude, iteration 1 (tooling and planning)

### Tool

| | |
|---|---|
| Tool | Claude (Anthropic), claude.ai chat |
| Model | Claude Opus 5.5 |
| Where we got it | <https://claude.ai>, personal account |
| Date used | 2026-10-26, one conversation |

### Primary prompts

- *"Here is what we need to do for the first iteration of this project, read it and understand"*
- *"Here is what the team has done so far, what can I input here/ what should I be doing"*
- *"Okay perfect, it doesnt seem like any of the people are doing those things so lets do them. Lets start with creating the github issues and then work our way down."*
- *"What is this pom.xml file and why is it important to what we are doing right now? Please teach me as you go on aswell"*
- *"I think we should also update the ReadMe so that the other teamnates can understand how to run it to see if checkstyle passes"*
- *"For the documenation and README, give me a prompt I can give to my AI that is working with the project to get whatever you need for doing the doc and ReadME or a prompt that tells it how to do it exactly"*

### How I used it

1. Pasted the iteration 1 assignment and rubric to get a breakdown of every graded requirement, then picked the unowned tasks: Checkstyle, JaCoCo, Postman, README, project tracking and AI documentation.
2. Generated a one-off `gh` CLI script that created one GitHub issue per task with labels and checklists (not committed).
3. Generated the Checkstyle and JaCoCo configuration, with explanations of `pom.xml`, the Maven lifecycle and each Checkstyle rule. The Cursor Agent (section 2) applied it to the repo; I ran `mvn verify` and fixed the violations before opening the PR.
4. Drafted an API contract from the proposal, then had the Cursor Agent document what the merged code actually does instead, using prompts written in Claude.
5. Used Claude to review the Cursor Agent's output against the rubric before tagging.

### AI-generated code

| Path | What was generated |
|---|---|
| `pom.xml` | Checkstyle plugin, JaCoCo plugin and branch gate, `spring-boot-starter-test` (applied in the repo by the Cursor Agent, so the in-source marker names Cursor Agent) |
| `config/checkstyle/checkstyle.xml` | Checkstyle's `google_checks.xml` changed to 4-space indentation (same note on the marker) |
| `README.md` | Development section |

### Tokens used

Counted from the session log on 2026-10-26.

| Token type | Count |
|---|---|
| Input (new) | ~270,000 |
| Input (cache read, conversation re-read on each of 71 replies) | ~13,100,000 |
| Output | ~70,000 |
| **Total** | **~13,500,000** |

---

## 2. Cursor Agent, iteration 1 (docs, API tests and reports)

### Tool

| | |
|---|---|
| Tool | Cursor Agent (Cursor IDE) |
| Model | Claude Opus 5 (agent router in Cursor) |
| Where we got it | <https://cursor.com>, agent chat on the project workspace |
| Date used | 2026-10-26, branch `Docreview1` |

### Primary prompts

The prompts were drafted in Claude (section 1).

- *"I want to add some new additions to the current pom xml file, for it to look like … Is this good? if so make the changes"*
- *"Fix all the checkstyle errrors being caused"*
- *"Document ONLY what the code actually does. Exact paths, HTTP methods, header names, JSON field names (exact spelling/casing), status codes and error messages must come from the code. Never guess. … Do not modify any Java code. Do not commit or push."*
- *"Split the docs: move Authentication, Error format, API reference, Call order rules, Example usage scenarios and Misuse examples into docs/API.md …"*
- *"One folder per endpoint. Cover the success path and every misuse case in docs/API.md. Each request has pm.test scripts asserting status code and key response fields. … Add server.error.include-message=always … Re-run every error example in docs/API.md …"*

### How I used it

1. **Tooling.** Applied the Checkstyle/JaCoCo configuration from Claude to `pom.xml` and fixed the reported violations.
2. **README.** Made the agent read the codebase and document only behaviour proven by the code or by live curls.
3. **Docs split.** Moved the API reference into `docs/API.md`; the README kept a short endpoint table and a link.
4. **Postman / Newman.** A collection that passes top to bottom on a fresh server (72 requests, 137 assertions, 0 failures at the time).
5. **Error messages and markers.** `server.error.include-message=always`, re-captured error bodies, AI markers on unmarked classes.
6. **Reports.** `mvn verify` and `mvn checkstyle:checkstyle`, copied into `reports/`.

### AI-generated code and docs

| Path | What was generated or updated |
|---|---|
| `pom.xml`, `config/checkstyle/checkstyle.xml` | Applied the tooling from section 1 |
| `src/main/java/com/lecoders/poll/PollApplication.java` | Checkstyle fixes |
| `README.md` | Iteration 1 project docs |
| `docs/API.md` | Full HTTP API reference |
| `postman/LeCoders-poll-service.postman_collection.json`, `postman/local.postman_environment.json` | Collection and environment |
| `src/main/resources/application.properties` | `server.error.include-message=always` |
| `ApiKeyValidator.java`, `results/*.java` | In-source AI markers only |
| `PollController.java` | Class Javadoc cleanup |
| `reports/checkstyle/`, `reports/jacoco/`, `reports/postman/newman-report.json` | Copied reports |

### Tokens used

Not recorded. Cursor did not show a token total for this chat, and the usage was not
exported at the time.

---

## 3. Claude, iteration 2 (static analysis, CI, three features, partitions)

### Tool

| | |
|---|---|
| Tool | Claude (Anthropic), claude.ai agent session (Claude Code tools in a cloud workspace, connected to my local clone through the Claude desktop app) |
| Model | Claude Opus 5.5 (`claude-opus-5-5`) |
| Where we got it | <https://claude.ai>, personal account |
| Date used | 2026-12-03 to 2026-12-07, one long conversation |

### Primary prompts

Quoted where I have the exact text; the rest are short summaries of what I asked.

- Pasted the iteration 2 assignment and rubric and asked for help starting; then *"give me all tasks as GitHub issues"*, assigning only JB and me.
- *"Before we start, what is static analysis / how does it contribute?"* (summary)
- Start client registration: *"work on the files in my folder directly until ready to commit and push"*, and add tests, including edge cases, so nothing that already worked breaks (summary)
- *"Why are you asking so many commands, can you not just modify the code yourself"*
- *"OKay start with it, but do not add commits, once it is commiting time, tell me what you have added so that I can keep in track, what neesd to be committed and the commit messages, then we can keep doing iterations like these until it is pushed"* (persistent storage)
- *"There are new PRs, review them thoroughly and tell me whether to merge"* (summary)
- *"Look at the issues need work, is there any left that needs my attention"*

### How I used it

1. **Planning.** Broke the rubric into tasks and generated a script that created the iteration 2 GitHub issues.
2. **Static analysis (#30, #31, PR #55).** Added PMD and SpotBugs to the build, saved the before/after reports, and fixed the reported issues.
3. **CI (#32, PR #56).** A GitHub Actions workflow running `mvn -B verify`, then the jar with Newman against it, and uploading the reports.
4. **Client registration (#34, PR #60).** `POST /clients` issues an API key; registered keys are accepted everywhere, and the demo keys were removed.
5. **Read poll (#35, PR #61).** `GET /polls/{pollId}` with an `is_owner` flag.
6. **Test partitions (#45, PR #65).** Equivalence partitions and boundaries for delete poll and client registration, with one test per partition.
7. **Persistent storage (#33, PR #66).** JPA entities and repositories (H2 locally, PostgreSQL in the cloud), a restart test, and test classes converted to run against the database.
8. **Reviews.** Reviewed teammates' PRs (e.g. #75 cloud deploy) and gave a merge recommendation.

For each step Claude edited the files in my local clone and ran the checks it could. I ran
`mvn clean verify` and Newman on my machine, reported failures back, and reviewed every
diff. I made the commits and opened the PRs myself (Claude drafted the commit and PR messages).

### AI-generated code

All of it is marked in the source with: "AI-generated with Claude (Anthropic); reviewed by Aliasgar Sakarwala (as8199)."

| Path | What was generated |
|---|---|
| `pom.xml` | PMD and SpotBugs plugins, Spring Data JPA, H2 and PostgreSQL dependencies |
| `config/pmd/ruleset.xml`, `config/spotbugs/exclude.xml` | Whole files |
| `src/main/java/com/lecoders/poll/results/ResultsService.java`, `results/CountingAlgorithms.java` | Static analysis fixes (defensive copies, `NavigableSet`) |
| `.github/workflows/CI.yml` | Workflow structure and `build-and-test` job |
| `Client.java`, `ClientController.java`, `ClientRepository.java`, `RegisterClientRequest.java` | Whole files |
| `ApiKeyValidator.java`, `Ballot.java` | Registered keys accepted; `apiKey` on ballots |
| `PollView.java`; `PollController.java` | Whole file; `readPoll` endpoint |
| `src/main/java/com/lecoders/poll/storage/*` (7 files) | JPA entities, Spring Data repositories, `package-info` |
| `PollRepository.java`, `BallotRepository.java` | Rewritten on top of the JPA repositories |
| `src/main/resources/application.properties`, `src/test/resources/application.properties` | Datasource and JPA settings |
| `src/test/java/com/lecoders/poll/client/*` (5 files) | Whole files |
| `src/test/java/com/lecoders/poll/read/PollViewTest.java`, `ReadPollControllerTest.java` | Whole files |
| `src/test/java/com/lecoders/poll/delete/DeletePollPartitionsTest.java` | Whole file (13 cases) |
| `src/test/java/com/lecoders/poll/storage/DataSurvivesRestartTest.java`, `support/RepositoryTest.java` | Whole files |
| Existing test classes (14 files) | Converted to run against the database |
| `postman/` | Client registration (folder 0) and read poll (folder 6) requests |
| `README.md`, `docs/API.md`, `docs/test-partitions.md` | Sections for the above |
| `reports/static-analysis/` | Before/after PMD and SpotBugs reports |

This doc was also drafted with Claude.

### Tokens used

Not recorded in full. The cloud workspace that held this session's usage log was reset on
2026-12-03, and the conversation was summarized several times, so only the final part could
be metered:

| Token type | Count (final part only: last 6 replies) |
|---|---|
| Input (not cached) | 12 |
| Output | 1,103 |
| Cache write | 53,311 |
| Cache read | 734,258 |
| **Total** | **788,684** |

The whole session was several times longer than the iteration 1 session (~13.5M over 71
replies), so its real total is well above that figure.
