# AI usage: results tests and equivalence partitions (Haoran, lek1ma)

Task: issue #46, results/counting equivalence partitions and boundary tests; the results-side internal integration contribution to #48; and this personal disclosure for #53. Test changes were submitted in PR #57 (commit `d064d95`) and are present in the main branch. The partition-table documentation was submitted in PR #74 (commit `3bc56b5`). At the 2026-12-07 review, PR #74 had passed both CI checks and was awaiting a teammate's approval. This report records that snapshot, not the final release status.

## Tool

| | |
|---|---|
| Tool | OpenAI Codex in ChatGPT Work Mode |
| Model | Exact model identifier for this continuing iteration-2 conversation was not verified from session metadata; the iteration-1 identifier is not reused |
| Where we got it | https://chatgpt.com/, using Codex Work Mode with local project-file and browser access |
| Date used | 2026-12-04 and 2026-12-07, one continuing project conversation; dates in America/New_York |

## How I used it

1. **Understanding the task.** I asked Codex to inspect the iteration-2 assignment, repository issues, and teammates' changes, then identify the work related to my existing results/counting responsibility. It helped scope #46 and the results-side contribution to #48. The task was to expand tests and document equivalence partitions, not to implement the production results endpoint again. My prompts included "所以我是要完成哪几个issues呢" ("Which issues am I responsible for?") and "现在能不能在本地先帮我完成一下" ("Can you help me implement this locally first?").

2. **Test design and generation.** Codex extended `CountingAlgorithmsTest` and `ResultsServiceTest`, and generated `CountingMethodTest`, `ResultsControllerPartitionsTest`, `ResultsIntegrationTest`, and `ResultsTestFixtures`. The added scenarios cover exact and invalid method names; missing, malformed and overflowing poll IDs; empty polls; minimum option counts; partial and full rankings; duplicate, null and unknown ranking entries; ranked-choice majority boundaries and exhausted ballots; corrupt-storage errors; and immutable results. The shared three-ballot election has hand-calculated counts: plurality/ranked choice `{0:1,1:2,2:0}`, Borda `{0:3,1:5,2:0}`, with winner 1. Both mocked service tests and real-component integration tests reuse that oracle.

3. **Working with the shared project.** I supplied my existing checkout under `E:\COMSW4156\Projects` and asked Codex to identify the changed files and lines before applying them. It prepared patches in a separate working copy and guided me through applying them locally. I fetched the team's main branch and created a separate worktree based on main for the test submission. At my request, PR #57 included only six test files (454 added lines), with no production Java or shared build-configuration changes. Existing teammate attribution comments were retained. My prompts included "先告诉我你修改的代码是哪个文件哪一行，我先看一下代码" ("Tell me which files and lines you changed so I can inspect them") and "文档先不上传了，先只上传代码" ("Do not upload the documents yet; upload only the code").

4. **Testing and debugging.** The initial restricted assistant environment could not run the eight existing real-HTTP test executions because of its environment limitations; its subset run passed 171 executions. I subsequently ran the full checks in IntelliJ's normal terminal. On 2026-12-04, the test worktree passed `mvn -Djacoco.branch.minimum=0.80 clean verify`, with 179 test executions, no failures, errors or skips, zero Checkstyle violations, passing PMD/SpotBugs checks, and 103/106 branches covered (97.17%). These are historical results for that version and include the team's existing tests, not just my additions. Later team changes added more tests and changed storage and tie behavior; the December 4 totals are not a final-release report.

5. **Updating the partition documentation.** After a teammate pointed out that #46 also required results tables in `docs/test-partitions.md`, I fetched main and created `docs/results-test-partitions` from commit `cccffb6`. Codex read the current implementation and tests and drafted only the appended Results and counting section, preserving the other authors' sections. The 139 added lines map input partitions, boundary values and expected results to existing tests. They describe the current tie rules (no winner on a tie and sorted tied IDs; historical rounds before the highest-ID fallback for ranked-choice last-place ties), the tests' current `integration/` paths, and H2-backed repositories. Those production tie changes, database conversions and test relocations were teammates' work, not new implementation by me. Codex checked 58 referenced test-method names, checked the table structure and patch application, and compared the applied document with the prepared version. I ran `git diff --check` without errors. The document-only change did not trigger another local Maven run; PR #74 subsequently passed `CI / build-and-test` and `CI / client`.

6. **Review and submission.** I inspected local outputs, asked about individual files, test results and attribution, and performed the terminal commit/push and GitHub PR submission steps. Codex helped draft descriptions and explain the Git workflow. My final-review prompt was "最后帮我检查一下文档和代码结果没问题吧" ("Please check the document against the code and results one last time"). This records the review that occurred; it does not claim that I independently inspected every generated line. I also used Codex to inspect teammates' PRs and summarize project progress, but those checks do not make their code my contribution. This disclosure was requested with "先帮我完成ai使用说明吧，按照我迭代一的格式" ("Prepare my AI usage disclosure using the iteration-1 format").

## AI-generated code

The new test classes and added test blocks use this annotation:

> AI-generated with OpenAI Codex; reviewed and tested by Haoran Guo.

Existing iteration-1 comments and later teammate comments remain in the shared files. A marker on one block does not attribute the whole file or all later changes to me.

Paths below are relative to `src/test/java/com/lecoders/poll/` unless otherwise specified. They use the current main-branch locations.

| File | What was generated or adapted |
|---|---|
| `results/CountingAlgorithmsTest.java` | Added shared-oracle tests, two-option and ranking-length boundaries, majority-boundary cases, invalid-option and invalid-ranking partitions, and mutation checks. Later tie-rule expectation updates are attributed to the teammate who made them |
| `results/ResultsServiceTest.java` | Added invalid-method partitions with no storage access, absent numeric IDs, empty elections for each method, shared-oracle results, and corrupt-ranking partitions mapped to 500 |
| `results/CountingMethodTest.java` | New parameterized tests for the three exact wire names and missing, empty, case, whitespace and unsupported-name partitions |
| `results/ResultsControllerPartitionsTest.java` | New MockMvc tests through the application for invalid methods (400), malformed or overflowing path IDs (400), and representable missing IDs (404) |
| `integration/ResultsIntegrationTest.java` | Originally added under `results/` in PR #57: real repository/ballot-store/service integration using the shared election oracle, repeated reads, sequential ballot changes, deletion and isolation. Teammates later moved it into `integration/`, adapted it to database-backed repositories and updated tie expectations |
| `results/ResultsTestFixtures.java` | Shared hand-calculated elections, invalid ballot/option argument sources and first-choice ballot generation. A teammate later made the helper public for the relocated integration tests |
| `docs/test-partitions.md` | Only the Results and counting section appended in PR #74, including mappings to both my tests and relevant existing teammate tests |
| `docs/ai-usage/Haoran-iteration-2-results.md` | This iteration-2 disclosure, drafted using my iteration-1 structure |
| `README.md` (companion documentation update) | A proposed iteration-2 AI-usage row and link to this disclosure; no change to the historical iteration-1 row |

Codex also prepared local patch/application helpers and an earlier validation/disclosure draft. Those local artifacts were not included in PR #57 or PR #74. This report supersedes the earlier disclosure draft's stale pending-review statements and old test paths. The original production endpoint and algorithms are documented separately in `Haoran-ai-usage.md`; this iteration did not regenerate them.

This report and its companion README entry were drafted with Codex.

## Tokens used

| Token type | Count |
|---|---:|
| Input, not cached | 412,286 |
| Cached input | 31,725,832 |
| Output | 74,692 |
| **Total** | **32,212,810** |