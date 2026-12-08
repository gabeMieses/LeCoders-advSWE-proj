# End-to-end test checklist: client program against the service

This checklist tests the client program ([client/](../client/README.md)) and the poll service
together, through the client's real command line and real HTTP calls. Unlike the unit tests,
nothing is mocked. Run it by hand before each release, once against a local service and once
against the cloud deployment.

It covers: two client instances with separate API keys, creating and showing polls, voting
from both instances, every kind of rejected ballot, a poll that closes, counting a fixed set
of ballots whose winners were worked out by hand, simulated elections, deleting a poll
(refused for a non-owner, allowed for the owner, gone afterwards), and client-side errors.

## Setup

1. Start the service. **Local:** from the repository root, `mvn spring-boot:run` (uses the
   in-memory H2 database, so each start begins empty). **Cloud:** nothing to start; set
   `export POLL_SERVICE_URL=<deployed URL>` in the shell.
2. Build the client: `cd client && mvn package`.
3. In the same shell, use a fresh, throwaway key folder and a short alias:

   ```bash
   export POLL_CLIENT_HOME=$(mktemp -d)
   alias poll-client="java -jar $(pwd)/target/poll-client.jar"
   ```

**Ids.** Poll ids depend on what the database already holds, so the steps write them as
`P1` (the poll made in step 4), `P2` (step 18) and `P3` (step 25). Use the id the `create`
step prints. Ballot ids and client ids also vary and don't need to match.

**Exit code.** Check it after each step with `echo $?`. 0 = success, 1 = the service refused
or failed, 2 = bad command line (nothing sent).

## The fixed election (steps 7 to 17)

Nine voters rank three lunch options, Tacos (0), Sushi (1) and Pizza (2):

| Voters | Ballot | Cast by |
|---|---|---|
| v1, v2, v3, v4 | Tacos > Sushi > Pizza | alice |
| v5, v6, v7 | Sushi > Pizza > Tacos | bob |
| v8, v9 | Pizza > Sushi > Tacos | bob |

Expected results, worked out by hand:

- **Plurality** (first choices): Tacos 4, Sushi 3, Pizza 2. **Tacos wins.**
- **Ranked choice:** round 1 is Tacos 4, Sushi 3, Pizza 2. Nobody has a majority (5 of 9),
  so Pizza is eliminated and its 2 ballots go to their next choice, Sushi. Round 2: Tacos 4,
  Sushi 5. **Sushi wins after 2 rounds.**
- **Borda** (2 points for 1st, 1 for 2nd, 0 for 3rd): Tacos 4×2 = 8; Sushi 4×1 + 3×2 + 2×1 =
  12; Pizza 3×1 + 2×2 = 7. **Sushi wins.**

So the counting method changes the winner: Tacos has the most first choices, but most voters
prefer Sushi to Tacos.

## Checklist

| # | Step | Command | Expected | Pass |
|---|---|---|---|---|
| 1 | Register instance alice | `poll-client --instance alice register` | `Registered instance 'alice' as client <id> ...`, key saved to `$POLL_CLIENT_HOME/alice.properties`. Exit 0 | ☐ |
| 2 | Register instance bob | `poll-client --instance bob register` | Same for bob, with a different client id. Exit 0 | ☐ |
| 3 | The two keys differ | `grep api_key $POLL_CLIENT_HOME/*.properties` | Two different UUIDs | ☐ |
| 4 | alice creates a poll | `poll-client --instance alice create "Team lunch?" Tacos Sushi Pizza` | `Created poll P1: Team lunch?`, options `0 Tacos`, `1 Sushi`, `2 Pizza`, `Counting method: ranked_choice, closes: never`. Exit 0 | ☐ |
| 5 | Owner sees the poll | `poll-client --instance alice show P1` | Same options, `status: open`, `This instance created the poll and may delete it.` | ☐ |
| 6 | Another instance sees it by id | `poll-client --instance bob show P1` | Same options, `Another instance created this poll; only it may delete it.` | ☐ |
| 7 | alice casts v1 to v4 | `poll-client --instance alice vote P1 v1 0 1 2`, then the same for `v2`, `v3`, `v4` | Each prints `Ballot <id> recorded for voter vN on poll P1: [0, 1, 2]`. Exit 0 | ☐ |
| 8 | bob casts v5 to v7 | `poll-client --instance bob vote P1 v5 1 2 0`, then `v6`, `v7` | `... recorded ... [1, 2, 0]` each. Exit 0 | ☐ |
| 9 | bob casts v8, v9 | `poll-client --instance bob vote P1 v8 2 1 0`, then `v9` | `... recorded ... [2, 1, 0]` each. Exit 0 | ☐ |
| 10 | A voter cannot vote twice, even through another instance | `poll-client --instance bob vote P1 v1 2` | `Error 400: voter v1 has already voted on this poll`. Exit 1 | ☐ |
| 11 | Unknown option rejected | `poll-client --instance bob vote P1 v10 7` | `Error 400: unknown option id 7`. Exit 1 | ☐ |
| 12 | Repeated option rejected | `poll-client --instance bob vote P1 v10 1 1` | `Error 400: option id 1 is ranked more than once`. Exit 1 | ☐ |
| 13 | Non-number caught by the client | `poll-client --instance bob vote P1 v10 abc` | `Error: option id must be a whole number: abc`. Exit 2 | ☐ |
| 14 | Ranked choice (the poll's own method) | `poll-client --instance alice results P1` | `9 ballot(s)`, `Winner: Sushi (1)`; `Round 1: Tacos (0) 4, Sushi (1) 3, Pizza (2) 2; eliminated Pizza (2)`; `Round 2: Tacos (0) 4, Sushi (1) 5` | ☐ |
| 15 | Plurality | `poll-client --instance bob results P1 plurality` | `Winner: Tacos (0)`; Tacos 4 votes, Sushi 3 votes, Pizza 2 votes | ☐ |
| 16 | Borda | `poll-client --instance bob results P1 borda` | `Winner: Sushi (1)`; Tacos 8 points, Sushi 12 points, Pizza 7 points | ☐ |
| 17 | Compare all three | `poll-client --instance bob compare P1` | plurality: Tacos; ranked_choice: Sushi `(after 2 rounds)`; borda: Sushi; `The counting method changes the outcome.` | ☐ |
| 18 | Poll with a closing time | `poll-client --instance alice create --method plurality --closes <now + 10 s, e.g. 2026-12-07T18:00:10Z> "Closes soon?" Yes No` | `Created poll P2`, `closes: <that time>`. Exit 0 | ☐ |
| 19 | Vote before it closes | `poll-client --instance bob vote P2 early 0` (straight away) | `Ballot <id> recorded ...`. Exit 0 | ☐ |
| 20 | Closing time in the past rejected | `poll-client --instance alice create --closes 2020-01-01T00:00:00Z "Past?" Yes No` | `Error 400: closing_time must be in the future`. Exit 1 | ☐ |
| 21 | Vote after it closes (wait until the time has passed) | `poll-client --instance bob vote P2 late 1` | `Error 400: poll P2 closed at <time>; ballots are no longer accepted`. Exit 1 | ☐ |
| 22 | Closed poll shows as closed | `poll-client --instance bob show P2` | `status: closed` | ☐ |
| 23 | Simulate refuses a closed poll | `poll-client --instance bob simulate P2 5` | `Error: poll P2 is closed; no ballots can be cast`. Exit 1, nothing cast | ☐ |
| 24 | Results stay readable and final | `poll-client --instance bob results P2` | `1 ballot(s), poll closed (final)`, `Winner: Yes (0)`, Yes 1 vote, No 0 votes | ☐ |
| 25 | Poll for simulation | `poll-client --instance alice create "Best pizza topping?" Pepperoni Mushroom Pineapple Olives` | `Created poll P3` with options 0 to 3 | ☐ |
| 26 | alice simulates 25 voters | `poll-client --instance alice simulate P3 25 --seed 7 --voter-prefix a-` | Popularities Pepperoni 3.92, Mushroom 4.00, Pineapple 2.39, Olives 4.59; `25 accepted, 0 rejected`. Exit 0 | ☐ |
| 27 | bob simulates 25 more voters | `poll-client --instance bob simulate P3 25 --seed 7 --voter-prefix b-` | Same popularities (same seed); `25 accepted, 0 rejected` | ☐ |
| 28 | Reused voter ids are rejected | `poll-client --instance bob simulate P3 3 --seed 7 --voter-prefix b-` | `0 accepted, 3 rejected`, then `rejected b-1: 400: voter b-1 has already voted on this poll` (and b-2, b-3). Exit 1 | ☐ |
| 29 | Compare the simulated election | `poll-client --instance bob compare P3` | `50 ballot(s)`; plurality Mushroom (20), ranked_choice Mushroom 26 to Olives 24 `(after 3 rounds)`, borda Olives (88 to Mushroom's 86); `The counting method changes the outcome.` The seed fixes the ballots, so these numbers repeat on every run | ☐ |
| 30 | Non-owner cannot delete | `poll-client --instance bob delete P1` | `Error 401: only the client program that created the poll may delete it`. Exit 1 | ☐ |
| 31 | Owner deletes | `poll-client --instance alice delete P1` | `Deleted poll P1 and its 9 ballot(s).` Exit 0 | ☐ |
| 32 | The poll is gone | `poll-client --instance bob show P1` | `Error 404: unknown poll_id P1`. Exit 1 | ☐ |
| 33 | Deleting again | `poll-client --instance alice delete P1` | `Error 404: unknown poll_id P1`. Exit 1 | ☐ |
| 34 | Unregistered instance | `poll-client --instance carol show P3` | `Error: instance 'carol' has not registered yet. Run: poll-client --instance carol register`. Exit 1, nothing sent | ☐ |
| 35 | Service unreachable | `poll-client --instance alice --url http://localhost:9 show P3` | Warning that alice registered with another URL, then `Error: could not reach the poll service at http://localhost:9 (java.net.ConnectException)`. Exit 1 | ☐ |
| 36 | Unknown command | `poll-client --instance alice frobnicate` | `Error: unknown command 'frobnicate'`. Exit 2 | ☐ |

Steps 26 to 29 depend only on the seed and the poll's 4 options, so they give the same
numbers on any service implementing the API.

## Recorded runs

| Date | Tester | Service | Client commit | Ids used | Result |
|---|---|---|---|---|---|
| 2026-12-07 | Jason Dixon | Local (`mvn spring-boot:run`, H2, JDK 20) | `87e8ec6` | P1 = 5, P2 = 6, P3 = 7 | **36 of 36 passed** |
| 2026-12-08 | Jason Dixon | Cloud: <https://poll-service-478099073947.us-east1.run.app> (Cloud Run + Cloud SQL PostgreSQL) | `223d5b2` | P1 = 23, P2 = 24, P3 = 25 | **36 of 36 passed**. Full transcript: [e2e-runs/cloud-run-2026-12-08.txt](e2e-runs/cloud-run-2026-12-08.txt) |

Notes on the local run:

- The first pass found two wrong error prefixes in the client. Step 23 printed `Error 400:`
  although the client refused the request itself and no HTTP request was sent, and step 35
  printed `Error could not reach ...` with no colon. Both were fixed in `87e8ec6`, and steps
  23 and 35 were run again with the outputs shown above.
- Every count in steps 14 to 17 matched the hand calculation.

Notes on the cloud run:

- Run with [e2e-runs/run-checklist.sh](e2e-runs/run-checklist.sh), which runs all 36 steps
  through the client and prints a transcript. Every output, including the hand-calculated
  winners (steps 14 to 17) and the seeded simulation (steps 26 to 29), matched the Expected
  column and the local run.
- Polls P2 and P3 are left on the service; the checklist deletes only P1.

To record a run, either tick each box by hand or run
`POLL_SERVICE_URL=<url> docs/e2e-runs/run-checklist.sh > docs/e2e-runs/<name>.txt` from the
repository root and compare the transcript with the Expected column. Then add a row to the
table above.

---

AI-generated with Claude Code (Opus 5.5); reviewed and run by Jason Dixon.
