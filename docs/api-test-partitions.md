# API test partitions (Postman)

For each endpoint and input, this file lists the equivalence partitions and boundaries
tested over HTTP, and the Postman request that tests each one. The partitions are the same
as the unit and controller test tables in [test-partitions.md](test-partitions.md), sent to
a running service instead of MockMvc.

AI-generated with Claude Code (Opus 5.5); reviewed and tested by JB Diei (issue #47).

## Collections and how to run them

| Collection | What it covers |
|---|---|
| `postman/LeCoders-poll-service.postman_collection.json` | Every endpoint, folders 0 to 7, run top to bottom against one running service |
| `postman/persistence-1-write.postman_collection.json` | Registers a client, creates a poll and casts two ballots |
| `postman/persistence-2-read-after-restart.postman_collection.json` | After the service restarts, checks that the data from part 1 is still there |

The main collection:

```bash
mvn spring-boot:run          # in another terminal
npx newman@6 run postman/LeCoders-poll-service.postman_collection.json \
  -e postman/local.postman_environment.json
```

The persistence check needs a database that outlives the process, so it points the service
at an H2 file:

```bash
export DB_URL=jdbc:h2:file:./target/persistence-db/pollservice
java -jar target/poll-service-*.jar &                 # start
npx newman@6 run postman/persistence-1-write.postman_collection.json \
  -e postman/local.postman_environment.json --export-environment target/persistence-env.json
kill %1                                               # restart
java -jar target/poll-service-*.jar &
npx newman@6 run postman/persistence-2-read-after-restart.postman_collection.json \
  -e target/persistence-env.json
kill %1
```

CI runs all three (see `.github/workflows/CI.yml`, steps "API tests" and "API tests across a
service restart"). The latest reports are in `reports/postman/`: `newman-report.json`,
`persistence-1-report.json` and `persistence-2-report.json`.

Request names below are given as **folder / name**. Every request checks the status code;
400 requests also check the exact error `message`.

---

## `POST /clients` (folder 0)

| Input | Partition | Example | Expected | Postman request |
|---|---|---|---|---|
| Body | Valid name | `{"client_name": "…"}` | 201 with `client_id`, `api_key` | 0 / 201 register client instance A -> apiKey |
| Body | Same program registered twice | second instance | 201, a different key | 0 / 201 register instance B of the same program -> otherApiKey |
| Body | Not a JSON object | `["Game Server"]` | 400 | 0 / 400 body is not a JSON object |
| Body | Malformed JSON | `{"client_name": ` | 400 | 0 / 400 malformed JSON |
| Body | Unknown field | extra field | 400 | 0 / 400 unknown field |
| Body | No JSON content type | text body | 415 | 0 / 415 body without Content-Type: application/json |
| `client_name` | Missing | `{}` | 400 | 0 / 400 client_name missing |
| `client_name` | Blank | `"   "` | 400 | 0 / 400 client_name blank |
| `client_name` | Not a string | `42` | 400 | 0 / 400 client_name is not a string |
| `client_name` | 100 characters after trimming (upper boundary) | padded 100 × `n` | 201, trimmed | 0 / 201 name is trimmed; 100 characters after trimming is accepted |
| `client_name` | 101 characters | 101 × `n` | 400 | 0 / 400 client_name of 101 characters |
| `X-API-Key` | Any header on registration | some key | ignored, 201 | 0 / 201 an X-API-Key header on registration is ignored |
| Method | Other method | `GET /clients` | 405 | 0 / 405 GET /clients |
| Issued keys | Never issued / old demo key on another endpoint | `POST /polls` | 401 | 0 / 401 a never-issued key is rejected; 0 / 401 the old demo key is no longer accepted |

## `POST /polls` (folders 1 and 5)

| Input | Partition | Example | Expected | Postman request |
|---|---|---|---|---|
| `X-API-Key` | Missing / blank / unknown | — | 401 | 1 / 401 no API key header; 1 / 401 whitespace-only API key; 1 / 401 unrecognised API key |
| Body | Valid | question, 3 options, method | 201 with `poll_id`, `option_ids` | 1 / 201 create poll (success) -> mainPollId |
| Body | Not a JSON object | `[1]` | 400 | 1 / 400 body is a JSON array |
| Body | Empty | no body | 400 "request body is missing or is not valid JSON" | 1 / 400 empty body |
| Body | Malformed JSON | — | 400 | 1 / 400 malformed JSON body |
| Body | Misspelled field | `countingMethod` | 400 naming the field | 1 / 400 camelCase field name |
| Body | No JSON content type | — | 415 | 1 / 415 body without Content-Type: application/json |
| `question` | Missing | — | 400 | 1 / 400 missing question |
| `question` | Blank | `"   "` | 400 "question is required" | 1 / 400 blank question |
| `question` | Not a string | `123` | 400 | 1 / 400 question that is a number |
| `question` | 1 character (lower boundary) | `"Q"` | 201 | 1 / 201 question of 1 character (lower boundary) |
| `question` | 500 characters (upper boundary) | 500 × `q` | 201 | 1 / 201 question of 500 characters (upper boundary) |
| `question` | 501 characters | 501 × `q` | 400 | 1 / 400 question of 501 characters |
| `question`, `options` | Surrounding spaces | `"  Next map? "` | 201, stored trimmed | 1 / 201 padded question and options -> trimmedPollId; 1 / 200 read back: question and options were stored trimmed |
| `options` | Not an array | `"A, B"` | 400 | 1 / 400 options is not an array |
| `options` | 0 entries | `[]` | 400 | 1 / 400 options empty (0 entries) |
| `options` | 1 entry (just below the minimum) | `["Only one"]` | 400 | 1 / 400 fewer than two options |
| `options` | 2 entries (lower boundary) | `["Yes", "No"]` | 201 | 1 / 201 create ballot-misuse target -> misusePollId |
| `options` | 5 entries (typical) | — | 201 | 1 / 201 create five-option poll -> bigPollId |
| `options` | 50 entries (upper boundary) | — | 201 | 1 / 201 options at the upper boundary (50 entries) |
| `options` | 51 entries | — | 400 | 1 / 400 options just above the upper boundary (51 entries) |
| Each option | Blank | `" "` | 400 | 1 / 400 blank option |
| Each option | Null | `["A", null]` | 400 naming position 1 | 1 / 400 null option names its position |
| Each option | Not a string | `[1, 2]` | 400 | 1 / 400 option that is a number |
| Each option | 100 characters (upper boundary) | — | 201 | 1 / 201 option of 100 characters (upper boundary) |
| Each option | 101 characters | — | 400 | 1 / 400 option of 101 characters |
| Each option | Exact duplicate | `["A", "A"]` | 400 | 1 / 400 duplicate options |
| Each option | Duplicate except for case | `["Tacos", "tacos"]` | 400 | 1 / 400 options differing only by case |
| Each option | Duplicate except for padding | `["Tacos", "Tacos "]` | 400 | 1 / 400 options differing only by padding |
| `counting_method` | Each supported value | `plurality`, `ranked_choice`, `borda` | 201 | 1 / 201 create poll (success) -> mainPollId; 1 / 201 create ranked-choice poll -> rcPollId; 1 / 201 options at the upper boundary (50 entries) |
| `counting_method` | Missing | — | 400 | 1 / 400 missing counting_method |
| `counting_method` | Unsupported | `"approval"` | 400 | 1 / 400 unsupported counting_method |
| `counting_method` | Wrong case | `"Plurality"` | 400 listing the supported methods | 1 / 400 counting_method in the wrong case |
| `counting_method` | Not a string | `7` | 400 | 1 / 400 counting_method that is a number |
| `closing_time` | Absent | — | 201, never closes | 5 / 201 no closing_time: the poll never closes |
| `closing_time` | Null | `null` | 201, never closes | 1 / 201 closing_time null means the poll never closes |
| `closing_time` | Future, UTC | a few seconds ahead | 201 | 5 / 201 create poll closing in 3 seconds -> closingPollId |
| `closing_time` | Future, with an offset | `+02:00` | 201, stored in UTC | 5 / 201 closing_time with an offset is stored in UTC |
| `closing_time` | In the past | — | 400 | 5 / 400 closing_time in the past |
| `closing_time` | No time zone | `2030-06-01T18:00:00` | 400 | 5 / 400 closing_time without a time zone |
| `closing_time` | Not a timestamp | `"tomorrow"` | 400 | 5 / 400 closing_time that is not a timestamp |
| `closing_time` | Not a string | `5` | 400 | 1 / 400 closing_time that is a number |
| Method | Other method | `GET /polls` | 405 | 1 / 405 GET /polls |

## `POST /polls/{pollId}/ballots` (folders 2 and 5)

Most new requests use `partitionPollId`, a 3-option poll, so the counts that folder 3
checks on the other polls do not change.

| Input | Partition | Example | Expected | Postman request |
|---|---|---|---|---|
| `X-API-Key` | Missing / blank / unknown | — | 401 | 2 / 401 no API key header; 2 / 401 blank API key; 2 / 401 unknown API key |
| `X-API-Key` | Another client's key | client B on A's poll | 201 | 2 / 201 another client's key may vote on this poll; 7 / 201 B's voter votes on A's poll |
| `pollId` | Unknown | `999999` | 404 | 2 / 404 unknown poll id |
| `pollId` | 0 (just below the first id) | `0` | 404 | 2 / 404 poll id 0 (ids start at 1) |
| `pollId` | Not a number | `abc` | 400 | 2 / 400 non-numeric poll id |
| `pollId` | Deleted poll | — | 404 | 4 / 404 cast a ballot on the deleted poll |
| Poll state | Open | before `closing_time` | 201 | 5 / 201 ballot while the poll is still open |
| Poll state | Closed | after `closing_time` | 400 | 5 / 400 ballot after the poll has closed |
| Body | Not a JSON object | `[0]` | 400 | 2 / 400 body is a JSON array |
| Body | Empty | no body | 400 "request body is missing or is not valid JSON" | 2 / 400 empty body |
| Body | Malformed JSON | — | 400 | 2 / 400 malformed JSON body |
| Body | Misspelled field | `voterId` | 400 naming the field | 2 / 400 camelCase field name |
| Body | No JSON content type | — | 415 | 2 / 415 body without Content-Type: application/json |
| `voter_id` | Missing | — | 400 | 2 / 400 missing voter_id |
| `voter_id` | Blank | `"   "` | 400 | 2 / 400 blank voter_id |
| `voter_id` | Not a string | `42` | 400 | 2 / 400 voter_id that is a number |
| `voter_id` | 100 characters (upper boundary) | — | 201 | 2 / 201 voter_id of 100 characters (upper boundary) |
| `voter_id` | 101 characters | — | 400 | 2 / 400 voter_id of 101 characters |
| `voter_id` | Already voted on this poll | `dup` twice | 400 | 2 / 201 first ballot from voter dup; 2 / 400 same voter_id voting twice on this poll |
| `voter_id` | Same voter with padding | `"  p-low "` | 400, already voted | 2 / 400 padded voter_id of a voter who already voted |
| `voter_id` | Same letters, different case | `"P-LOW"` | 201, a different voter | 2 / 201 voter_id in a different case is a different voter |
| `voter_id` | Voted on a different poll | `alice` | 201 | 2 / 201 voter who voted on another poll may vote here |
| `voter_id` | Same voter through a different client | — | 400 | 7 / 400 the same voter through B after voting through A |
| `ranked_option_ids` | Missing | — | 400 | 2 / 400 missing ranked_option_ids |
| `ranked_option_ids` | Null | `null` | 400 | 2 / 400 ranked_option_ids is null |
| `ranked_option_ids` | Empty (0 entries) | `[]` | 400 | 2 / 400 empty ranking |
| `ranked_option_ids` | Not an array | `"0"` | 400 | 2 / 400 ranked_option_ids is not an array |
| `ranked_option_ids` | One entry (partial ranking) | `[0]` | 201 | 2 / 201 rcPoll ballot - v2 [0] |
| `ranked_option_ids` | Every option once (longest valid) | `[2, 0, 1]` | 201 | 2 / 201 full ranking of every option |
| `ranked_option_ids` | Longer than the option count | `[0, 1, 2, 3]` | 400 | 2 / 400 ranking longer than the option count |
| `ranked_option_ids` | Repeated option | `[0, 1, 0]` | 400 | 2 / 400 same option ranked twice |
| Each option id | 0 (lower boundary) | `[0]` | 201 | 2 / 201 lowest option id (0) |
| Each option id | n − 1 (upper boundary) | `[2]` on 3 options | 201 | 2 / 201 highest option id (2 on a 3-option poll) |
| Each option id | n (just above) | `[3]` on 3 options | 400 | 2 / 400 option id just above the highest (3) |
| Each option id | Valid on another poll but not this one | `[4]` on 2 options | 400 | 2 / 400 option id out of range for this poll |
| Each option id | Negative | `[-1]` | 400 | 2 / 400 negative option id |
| Each option id | Too large for an int | `[99999999999]` | 400 "unknown option id …" | 2 / 400 option id too large for an int |
| Each option id | Fraction | `[1.5]` | 400 | 2 / 400 fractional option id |
| Each option id | String | `["1"]` | 400 | 2 / 400 option id as a string |
| Each option id | Null | `[null]` | 400 | 2 / 400 null option id |
| Side effect | Only accepted ballots are stored | — | results count 6 | 2 / 200 results count only the accepted ballots |
| Method | Other method | `DELETE …/ballots` | 405 | 2 / 405 DELETE the ballots path |

## `GET /polls/{pollId}/results` (folders 3, 5 and 7)

| Input | Partition | Example | Expected | Postman request |
|---|---|---|---|---|
| `X-API-Key` | Missing | — | 401 | 3 / 401 no API key header |
| `X-API-Key` | Another client's key | — | 200, same counts | 3 / 200 another client's key may read results; 7 / 200 B reads A's results, including both clients' ballots |
| `counting_method` | `plurality` | — | 200 | 3 / 200 plurality on mainPoll |
| `counting_method` | `borda` (differs from the poll's stored method) | — | 200 | 3 / 200 borda on mainPoll (stored method is ignored) |
| `counting_method` | `ranked_choice`, majority in round 1 | — | 200 | 3 / 200 ranked_choice on mainPoll (immediate majority) |
| `counting_method` | `ranked_choice`, needs two rounds | — | 200 | 3 / 200 ranked_choice on rcPoll (two rounds) |
| `counting_method` | Unsupported | `approval` | 400 | 3 / 400 unsupported counting_method |
| `counting_method` | Wrong case | `PLURALITY` | 400 | 3 / 400 counting_method is case-sensitive |
| `counting_method` | Missing | — | 400 | 3 / 400 missing counting_method |
| `counting_method` | Empty | `?counting_method=` | 400 | 3 / 400 empty counting_method |
| `pollId` | Unknown | `999999` | 404 | 3 / 404 unknown poll id |
| `pollId` | Unknown and bad method | — | 400 (method checked first) | 3 / 400 unknown poll AND bad method (method checked first) |
| `pollId` | Not a number | `abc` | 400 | 3 / 400 non-numeric poll id |
| `pollId` | Deleted | — | 404 | 4 / 404 results on the deleted poll |
| Ballots | None (lower boundary) | — | 200, no winner | 3 / 200 poll with no ballots |
| Ballots | Tie | 2–2 | 200, no winner, tied ids | 3 / 200 plurality on rcPoll (2-2 tie: no winner) |
| Poll state | Open / closed | — | `closed` false / true | 5 / 200 results before closing: closed is false; 5 / 200 results after closing: closed is true and the late ballot was not counted |
| Method | Other method | `POST …/results` | 405 | 3 / 405 POST to the results path |

## `GET /polls/{pollId}` (folders 1, 6 and 7)

| Input | Partition | Example | Expected | Postman request |
|---|---|---|---|---|
| `X-API-Key` | Creator | — | 200, `is_owner` true | 6 / 200 read the lunch poll as its creator |
| `X-API-Key` | Another client | — | 200, `is_owner` false | 6 / 200 another client can read it but is not the owner; 7 / 200 B reads A's poll and is not the owner |
| `X-API-Key` | Missing / unknown | — | 401 | 6 / 401 no API key; 6 / 401 unknown API key |
| `X-API-Key` | Unknown key, unknown poll | — | 401, not 404 | 6 / 401 unknown key on an unknown poll (key is checked first) |
| `pollId` | Unknown | `999999` | 404 | 6 / 404 unknown poll id |
| `pollId` | 0 (just below the first id) | `0` | 404 | 6 / 404 poll id 0 (ids start at 1) |
| `pollId` | Deleted | — | 404 | 6 / 404 deleted poll; 4 / 404 read the deleted poll |
| `pollId` | Not a number | `abc` | 400 | 6 / 400 non-numeric poll id |
| `pollId` | Too large for a long | `9223372036854775808` | 400 | 6 / 400 poll id too large for a long |
| Poll | Five options, in order | — | 200 | 6 / 200 five-option poll lists every option in order |
| Poll | With a closing time | 2030 | 200, UTC, open | 6 / 200 closing time is shown in UTC and the poll is open |
| Poll | Created with padded text | — | 200, trimmed | 1 / 200 read back: question and options were stored trimmed |
| Method | Other method | `POST /polls/{id}` | 405 | 6 / 405 POST to a poll's path |

## `DELETE /polls/{pollId}` (folders 4, 5 and 7)

| Input | Partition | Example | Expected | Postman request |
|---|---|---|---|---|
| `X-API-Key` | Missing | — | 401 | 4 / 401 delete with no API key header |
| `X-API-Key` | Another client | — | 401, poll still usable | 4 / 401 delete another client's poll; 4 / 201 the refused delete left the poll usable; 7 / 401 B cannot delete A's poll; 7 / 401 A cannot delete B's poll |
| `X-API-Key` | Owner's key in a different case | uppercased key | 401 | 4 / 401 owner's key in a different case |
| `X-API-Key` | Unknown key, unknown poll | — | 401, not 404 | 4 / 401 unknown key on an unknown poll (key checked first) |
| `X-API-Key` | Owner | — | 200 | 4 / 200 delete by the creating key; 7 / 200 B deletes its own poll |
| `pollId` | Unknown | `999999` | 404 | 4 / 404 delete unknown poll id |
| `pollId` | 0 | `0` | 404 | 4 / 404 poll id 0 |
| `pollId` | Negative | `-1` | 404 | 4 / 404 negative poll id |
| `pollId` | Largest long (upper boundary) | `9223372036854775807` | 404 | 4 / 404 largest long |
| `pollId` | Just above the largest long | `9223372036854775808` | 400 | 4 / 400 just above the largest long |
| `pollId` | Fraction | `1.5` | 400 | 4 / 400 fractional poll id |
| `pollId` | Not a number | `abc` | 400 | 4 / 400 non-numeric poll id |
| `pollId` | Already deleted | — | 404 | 4 / 404 delete the same poll again |
| Poll state | No ballots (lower boundary) | — | 200, `ballots_deleted` 0 | 4 / 200 delete a poll with no ballots |
| Poll state | Ballots from two clients | — | 200, `ballots_deleted` 2 | 7 / 200 A deletes its poll with both clients' ballots |
| Poll state | Closed | — | 200 for the owner | 5 / 200 owner can still delete a closed poll |
| Side effect | Other polls untouched | — | 200 | 4 / 200 other polls are untouched |
| Method | Other method | `PUT /polls/{id}` | 405 | 4 / 405 PUT /polls/{pollId} |

**Difference from the MockMvc tests.** Over real HTTP, spaces around a header value are
removed before the service sees it, so the owner's key with surrounding spaces deletes the
poll (200). `DeletePollPartitionsTest` expects 401 for that partition because MockMvc
passes the spaces through. Neither is wrong; the Postman collection does not test this
partition, since the outcome depends on the HTTP layer, not the service.

## Multiple clients (folder 7)

`apiKey` is client A and `otherApiKey` is client B, both registered in folder 0.

| Partition | Expected | Postman request |
|---|---|---|
| B votes on A's poll | 201 | 7 / 201 B's voter votes on A's poll |
| The same voter through both clients | 400, one vote per poll | 7 / 400 the same voter through B after voting through A |
| B reads A's poll | 200, `is_owner` false | 7 / 200 B reads A's poll and is not the owner |
| B reads A's results | 200, counts both clients' ballots | 7 / 200 B reads A's results, including both clients' ballots |
| B deletes A's poll | 401, poll unchanged | 7 / 401 B cannot delete A's poll; 7 / 200 A still sees its poll, as the owner |
| A deletes B's poll | 401 | 7 / 401 A cannot delete B's poll |
| Each client deletes its own poll | 200 | 7 / 200 B deletes its own poll; 7 / 200 A deletes its poll with both clients' ballots |

## Persistence across a restart

| Partition | Expected after the restart | Request (part 1 → part 2) |
|---|---|---|
| Registered client key | still accepted, still owns its poll | 201 register a client -> persistApiKey → 200 the poll is still there, owned by the same key |
| Poll with a closing time | same question, options and closing time | 201 create a poll -> persistPollId → 200 the poll is still there, owned by the same key |
| Ballots | still counted | 201 first ballot; 201 second ballot → 200 the ballots are still counted |
| One vote per voter | still enforced | → 400 a voter from before the restart cannot vote again |
| Poll still open | accepts new ballots | → 201 a new voter can still vote |
| Id sequences | continue, not reused | → 201 a new client gets a new id, not a reused one |
| Delete | owner can delete, all 3 ballots removed | → 200 the owner deletes the poll |

Run against a service without a database file (in-memory H2), part 2 fails 10 of its 11
checks, which shows it really depends on the data surviving.
