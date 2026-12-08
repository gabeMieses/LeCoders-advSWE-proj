# API documentation — LeCoders poll-service

<!-- Client registration documentation (Authentication, 0. Register a client, the API_KEY and
     OTHER_API_KEY variables in the examples, the registration call-order rule and misuse
     example 15) AI-generated with Claude (Anthropic); reviewed by Aliasgar Sakarwala (as8199). -->

<!-- Persistent-storage updates (key lifetime, the reset-database row, call-order rule 10)
     AI-generated with Claude (Anthropic); reviewed by Aliasgar Sakarwala (as8199). -->

<!-- Read-a-poll documentation (5. Read a poll, its contents entry, the ownership-table row and
     call-order rule 2) AI-generated with Claude (Anthropic); reviewed by Aliasgar Sakarwala
     (as8199). -->

<!-- Closing-time documentation (closing_time on create, closed polls on cast, closing_time and
     closed in results, call-order rule 7, misuse examples 13 and 14, and the closing_time and
     closed fields in every example response) AI-generated with Claude Code (Opus 5.5);
     reviewed and tested by Gabriel Mieses. -->

<!-- Tie documentation (the Ties section, tied_option_ids in the results field table and in
     every example response, and the tied plurality example in the walkthrough) AI-generated
     with Claude Code (Opus 5.5); reviewed and tested by Gabriel Mieses. -->

Complete reference for the poll service's HTTP API: authentication, the error body, every
endpoint, the order calls must be made in, and worked examples of correct use and misuse.

Every example below is real output captured from a locally started service. To start one,
see [Development](../README.md#development) in the README; the base URL is then
`http://localhost:8080`.

## Contents

- [Authentication](#authentication)
  - [Getting a key: register the client instance](#getting-a-key-register-the-client-instance)
  - [How the service tells client instances apart](#how-the-service-tells-client-instances-apart)
  - [Pre-configured keys (optional)](#pre-configured-keys-optional)
  - [Missing or invalid keys](#missing-or-invalid-keys)
  - [Which endpoints require a key, and what ownership means](#which-endpoints-require-a-key-and-what-ownership-means)
- [Error format](#error-format)
  - [Where `message` comes from](#where-message-comes-from)
- [API reference](#api-reference)
  - [0. Register a client](#0-register-a-client) — `POST /clients`
  - [1. Create a poll](#1-create-a-poll) — `POST /polls`
  - [2. Cast a ballot](#2-cast-a-ballot) — `POST /polls/{pollId}/ballots`
  - [3. Get results](#3-get-results) — `GET /polls/{pollId}/results`
    - [The three counting methods](#the-three-counting-methods)
    - [Ties](#ties)
    - [When there are no ballots](#when-there-are-no-ballots)
  - [4. Delete a poll](#4-delete-a-poll) — `DELETE /polls/{pollId}`
  - [5. Read a poll](#5-read-a-poll) — `GET /polls/{pollId}`
- [Call order rules](#call-order-rules)
- [Example usage scenarios](#example-usage-scenarios)
  - [Scenario A — a lunch poll counted three ways, then deleted](#scenario-a--a-lunch-poll-counted-three-ways-then-deleted)
  - [Scenario B — a ranked-choice poll that needs two rounds](#scenario-b--a-ranked-choice-poll-that-needs-two-rounds)
- [Misuse examples](#misuse-examples)
  - [1. No API key — `401`](#1-no-api-key--401)
  - [2. Unrecognised API key — `401`](#2-unrecognised-api-key--401)
  - [3. A poll with fewer than two options — `400`](#3-a-poll-with-fewer-than-two-options--400)
  - [4. An option id belonging to a different poll — `400`](#4-an-option-id-belonging-to-a-different-poll--400)
  - [5. The same option ranked twice — `400`](#5-the-same-option-ranked-twice--400)
  - [6. The same `voter_id` voting twice — `400`](#6-the-same-voter_id-voting-twice--400)
  - [7. An unsupported counting method — `400`](#7-an-unsupported-counting-method--400)
  - [8. Deleting another client's poll — `401`](#8-deleting-another-clients-poll--401)
  - [9. Using a deleted poll — `404`](#9-using-a-deleted-poll--404)
  - [10. A non-numeric poll id — `400`](#10-a-non-numeric-poll-id--400)
  - [11. A body with no `Content-Type` — `415`](#11-a-body-with-no-content-type--415)
  - [12. The wrong HTTP method — `405`](#12-the-wrong-http-method--405)
  - [13. Voting after the poll has closed — `400`](#13-voting-after-the-poll-has-closed--400)
  - [14. A closing time in the past, or without a time zone — `400`](#14-a-closing-time-in-the-past-or-without-a-time-zone--400)
  - [15. Registering without a usable `client_name` — `400`](#15-registering-without-a-usable-client_name--400)

---

## Authentication

Every poll endpoint is authenticated with an API key sent in the **`X-API-Key`** request
header. The key identifies one **client program instance**, not a person. Who is voting is a
separate, client-supplied value: the `voter_id` field in a ballot body. Two different people
voting through the same client instance send the same `X-API-Key` but different `voter_id`s.

### Getting a key: register the client instance

A client gets its key by calling [`POST /clients`](#0-register-a-client), which needs no key:

```bash
curl -s -X POST http://localhost:8080/clients \
  -H 'Content-Type: application/json' \
  -d '{"client_name":"Election Simulator"}'
```

```json
{"client_id":1,"client_name":"Election Simulator","api_key":"3f0c9c3e-8d4b-4a51-9a2e-6a1f0b7d2c55"}
```

The client keeps `api_key` and sends it on every later request. Keys are random UUIDs from a
cryptographically strong generator, so they cannot be guessed, and they are returned only
once: there is no endpoint that lists clients or keys. Keys are stored in the database with
polls and ballots, so they keep working after the service restarts. (Only when the service
runs on its default in-memory database, as in local development, does a restart forget
everything, so clients must register again.)

To copy a key into a shell variable for the examples in this document:

```bash
API_KEY=$(curl -s -X POST http://localhost:8080/clients -H 'Content-Type: application/json' \
  -d '{"client_name":"Docs client A"}' | jq -r .api_key)
OTHER_API_KEY=$(curl -s -X POST http://localhost:8080/clients -H 'Content-Type: application/json' \
  -d '{"client_name":"Docs client B"}' | jq -r .api_key)
```

### How the service tells client instances apart

Every instance of every client program registers separately, so **two instances of the same
program, on the same or different machines, get different keys**, even if they register with
the same `client_name`. The service uses the key to track what each instance did:

- **Every request** is attributed to the instance whose key it carries.
- **Polls** store the key that created them. Only that instance may delete the poll.
- **Ballots** store the key of the instance that submitted them, next to the human
  `voter_id`.
- Any registered instance may vote on and read the results of any poll, so one instance can
  create a poll and others, anywhere, can take part in it.

### Pre-configured keys (optional)

No keys are committed in `src/main/resources/application.properties`. An operator may still
pre-configure fixed keys at start-up through the `POLL_API_KEYS` environment variable
(property `poll.api-keys`, a comma-separated list; entries are trimmed and blank ones
ignored). They are accepted **in addition to** registered keys:

```bash
POLL_API_KEYS=ops-key-1,ops-key-2 mvn spring-boot:run
```

The tests use this to get fixed keys (`src/test/resources/application.properties`, matching
`src/test/java/com/lecoders/poll/support/MockApiKeys.java`).

### Missing or invalid keys

The check is exact string matching, and it **fails closed**:

| Request | Result |
|---|---|
| No `X-API-Key` header | 401 |
| `X-API-Key` that was never issued by `POST /clients` and is not pre-configured | 401 |
| `X-API-Key` that is only whitespace, or a real key with extra spaces or different letter case | 401 |
| A key from a service whose database was reset (for example the default in-memory database after a local restart) | 401: register again |

### Which endpoints require a key, and what ownership means

All poll endpoints do: `POST /polls`, `GET /polls/{pollId}`, `POST /polls/{pollId}/ballots`,
`GET /polls/{pollId}/results` and `DELETE /polls/{pollId}`. Only `POST /clients` does not
(an `X-API-Key` sent to it is ignored).

The key that creates a poll **owns** it, and that ownership only restricts deletion:

| Action | Who may do it |
|---|---|
| Register a client instance | anyone; no key needed |
| Create a poll | any registered key |
| Cast a ballot on a poll | any registered key, including keys that did not create the poll |
| Read a poll's results | any registered key |
| Read a poll (question, options, status) | any registered key; the response's `is_owner` tells the caller whether it created the poll |
| Delete a poll | **only the key that created it**; any other valid key gets 401 |

The key check runs **before** anything else, so an invalid key never reveals whether a poll
exists and never changes stored data.

---

## Error format

Every error is the Spring Boot default error body: five fields, including a
human-readable `message` explaining what was wrong.

```json
{"timestamp":"2026-10-27T01:35:55.739+00:00","status":401,"error":"Unauthorized","message":"Invalid or missing API key","path":"/polls"}
```

| Field | Meaning |
|---|---|
| `timestamp` | When the error was produced, ISO-8601 with offset |
| `status` | The HTTP status code, repeated in the body |
| `error` | The standard reason phrase for that status |
| `message` | Why the request was rejected. See the table below for where the text comes from |
| `path` | The request path |

The `message` field only appears because `src/main/resources/application.properties` sets
`server.error.include-message=always`. Spring Boot hides it by default, which would leave
several distinct causes of the same status code indistinguishable.

### Where `message` comes from

| Source | Example text | Notes |
|---|---|---|
| The reason passed to a `ResponseStatusException` in the service's own code | `voter_id is required`, `voter dup has already voted on this poll`, `unknown option id 4`, `only the client program that created the poll may delete it` | Written for clients, and the most useful case to branch on |
| A missing or unparseable body on `POST /polls` or `POST /polls/{pollId}/ballots` | `request body is missing or is not valid JSON` | Fixed wording from the service, with no parser or Java class details |
| Spring's request handling, before any handler runs | `Method 'PUT' is not supported.`, `Content-Type 'application/x-www-form-urlencoded;charset=UTF-8' is not supported.` | Framework wording, so it can change when Spring Boot is upgraded |
| Spring's path-variable binding | `Method parameter 'pollId': Failed to convert value of type 'java.lang.String' to required type 'long'; For input string: "abc"` | Mentions internal types; do not show it to end users |

Two cautions when reading `message`:

- **It is not a stable API.** Nothing pins the wording, and the framework-generated
  messages in particular are tied to the Spring Boot version. Branch on `status` plus the
  field you sent; treat `message` as diagnostic text for logs and humans.
- **The same condition can be worded differently by different endpoints.** An unknown poll
  is `Unknown poll_id` from `GET /polls/{pollId}/results` but `unknown poll_id 4` from the
  cast-ballot and delete endpoints, and a missing `ranked_option_ids` gives the same
  `ranked_option_ids must contain at least one option` as an empty one.

---

## API reference

Base URL for a locally started service: `http://localhost:8080`.

Examples below send `$API_KEY` and `$OTHER_API_KEY`: two keys from `POST /clients` (see
[Getting a key](#getting-a-key-register-the-client-instance) for the two commands that set
them). The ids in the responses are real output from a local run; your ids will differ
because they are assigned sequentially from `1` on each start, and every key is random.

---

### 0. Register a client

`POST /clients`

Registers one client program instance and gives it its own API key. Call it once when the
instance starts, then send the returned `api_key` as `X-API-Key` on every other request.

**Headers**

| Header | Required | Value |
|---|---|---|
| `X-API-Key` | no | Not needed; ignored if sent |
| `Content-Type` | yes | `application/json` (415 without it) |

**Path and query parameters:** none.

**Request body**

| Field | Type | Required | Rules |
|---|---|---|---|
| `client_name` | string | yes | A name for the client program, e.g. `"Election Simulator"`. Must be a JSON string (`42` or `true` is rejected). Leading and trailing whitespace is removed; after that it must be 1 to 100 characters. Names do **not** have to be unique |

The body must be a JSON object containing **only** `client_name`. Any other field, including a
differently spelled one such as `clientName`, is rejected with
`400 unknown field '<name>'; expected only client_name`.

**Example request**

```bash
curl -s -X POST http://localhost:8080/clients \
  -H 'Content-Type: application/json' \
  -d '{"client_name":"  Election Simulator  "}'
```

**Example success response** — `201 Created`

```json
{"client_id":1,"client_name":"Election Simulator","api_key":"3f0c9c3e-8d4b-4a51-9a2e-6a1f0b7d2c55"}
```

| Field | Meaning |
|---|---|
| `client_id` | The instance's id, assigned in registration order from `1` |
| `client_name` | The name as stored, with surrounding whitespace removed |
| `api_key` | The instance's secret key, a random UUID. Returned only in this response |

**Side effects**

- Stores one client with a new id, its name and a new random key. Registering the same name
  again stores a **second, separate** client with a different id and key.
- A rejected request stores nothing.

**Status codes**

| Code | When |
|---|---|
| 201 | Client registered |
| 400 | The body is missing, not parseable JSON, or not a JSON object; it has a field other than `client_name`; `client_name` is missing, `null`, not a string, blank, or longer than 100 characters after trimming |
| 405 | Another method used on `/clients`, for example `GET` (clients and keys cannot be listed) |
| 415 | Body sent without `Content-Type: application/json` |

---

### 1. Create a poll

`POST /polls`

Creates a poll owned by the calling client program and returns the ids a client needs
for every later call.

**Headers**

| Header | Required | Value |
|---|---|---|
| `X-API-Key` | yes | Any registered key; it becomes the poll's owner |
| `Content-Type` | yes | `application/json` (415 without it) |

**Path and query parameters:** none.

**Request body**

| Field | Type | Required | Rules |
|---|---|---|---|
| `question` | string | yes | Must be a JSON string (a number such as `123` is rejected). Leading and trailing whitespace is removed and the trimmed text is what is stored. After trimming it must not be empty and must be at most 500 characters |
| `options` | array of string | yes | Between 2 and 50 entries, kept in the order sent (an option's id is its position). Every entry must be a JSON string (not a number or `null`); it is trimmed, and after trimming must not be empty and must be at most 100 characters. No two entries may be the same **ignoring surrounding whitespace and letter case**, so `["Tacos","tacos "]` is rejected |
| `counting_method` | string | yes | Exactly one of `plurality`, `ranked_choice`, `borda`: lower case, no surrounding spaces |
| `closing_time` | string | no | When the poll stops accepting ballots. An ISO-8601 timestamp **with a time zone or offset**, such as `2026-12-10T18:00:00Z` or `2026-12-10T20:00:00+02:00`; fractional seconds are allowed. Must be **strictly in the future** when the poll is created. Leave it out, or send `null`, for a poll that never closes |

The body must be a JSON object containing **only** these four fields. Any other field,
including a differently spelled one such as `countingMethod`, is rejected with
`400 unknown field '<name>'; expected only question, options, counting_method and
closing_time`. Values are never converted between types.

A poll is **closed from its closing time onwards**: a ballot that arrives exactly at the
closing time is already refused. The service compares against its own clock (UTC), not the
client's.

**Example request**

```bash
curl -s -X POST http://localhost:8080/polls \
  -H "X-API-Key: $API_KEY" \
  -H 'Content-Type: application/json' \
  -d '{"question":"What should we eat for the team lunch?","options":["Tacos","Pizza","Sushi"],"counting_method":"plurality"}'
```

**Example success response** — `201 Created`

```json
{"poll_id":2,"option_ids":[0,1,2],"closing_time":null}
```

`option_ids` are the zero-based positions of `options`, so `0` is `Tacos`, `1` is `Pizza`
and `2` is `Sushi`. These are the only option identifiers the rest of the API accepts.

`closing_time` echoes the poll's closing time, converted to UTC, or is `null` when the poll
never closes. With a closing time:

```bash
curl -s -X POST http://localhost:8080/polls \
  -H "X-API-Key: $API_KEY" \
  -H 'Content-Type: application/json' \
  -d '{"question":"Q?","options":["A","B"],"counting_method":"borda","closing_time":"2030-06-01T20:00:00+02:00"}'
```

```json
{"poll_id":3,"option_ids":[0,1],"closing_time":"2030-06-01T18:00:00Z"}
```

**Side effects**

- Stores one poll holding the question, the option labels, the calling API key as owner,
  the requested counting method and the closing time, if any. Nothing else is written.
- The poll id comes from a database sequence that starts at `1` and is never reused, even after
  the poll is deleted or the service restarts.

**Status codes**

| Code | When |
|---|---|
| 201 | Poll created |
| 400 | The body is missing, not parseable JSON, or not a JSON object; the body has a field other than the four above; `question` missing, blank, not a string, or over 500 characters after trimming; `options` missing, not an array, or with fewer than 2 or more than 50 entries; an option that is not a string, blank, over 100 characters after trimming, or a duplicate of an earlier one ignoring spaces and case; `counting_method` missing or not exactly one of the three supported values; `closing_time` not a string or not an ISO-8601 timestamp with a time zone (`closing_time must be an ISO-8601 timestamp with a time zone, such as 2026-12-10T18:00:00Z`), or not in the future (`closing_time must be in the future`). Each problem has its own message, for example `question must be a string` or `option 'Tacos' is listed more than once` |
| 401 | `X-API-Key` missing, whitespace-only, or never issued by `POST /clients` (and not pre-configured) |
| 405 | Another method used on `/polls`, for example `GET` |
| 415 | Body sent without `Content-Type: application/json` |

---

### 2. Cast a ballot

`POST /polls/{pollId}/ballots`

Records one voter's ranked preferences on a poll. A ranking may be **partial**: it does
not have to list every option.

**Headers**

| Header | Required | Value |
|---|---|---|
| `X-API-Key` | yes | Any registered key; it does not have to be the poll's creator |
| `Content-Type` | yes | `application/json` (415 without it) |

**Path and query parameters**

| Name | Type | Required | Rules |
|---|---|---|---|
| `pollId` | integer (path) | yes | Must parse as a number (400 otherwise) and name an existing poll (404 otherwise) |

**Request body**

| Field | Type | Required | Rules |
|---|---|---|---|
| `voter_id` | string | yes | Must be a JSON string (a number such as `123` is rejected). Leading and trailing whitespace is removed before anything else, so `" Alice "` is stored and compared as `"Alice"`. After trimming it must not be empty and must be at most 100 characters. Comparison is **case-sensitive**: `"Alice"` and `"alice"` are different voters. Must not have already voted on **this** poll |
| `ranked_option_ids` | array of integer | yes | At least one entry, ordered most preferred first. Every entry must be a whole JSON number (not `1.9`, `1.0` or the string `"1"`), non-`null`, and in `0 .. optionCount-1` for this poll. No entry may repeat. May omit options (partial ranking allowed) |

The body must be a JSON object containing **only** these two fields. Any other field,
including a differently spelled one such as `voterId` or `rankedOptionIds`, is rejected
with `400 unknown field '<name>'; expected only voter_id and ranked_option_ids`. Like
`POST /polls`, this endpoint never ignores fields or converts values between types.

**Example request**

```bash
curl -s -X POST http://localhost:8080/polls/4/ballots \
  -H "X-API-Key: $API_KEY" \
  -H 'Content-Type: application/json' \
  -d '{"voter_id":"alice","ranked_option_ids":[0,1,2]}'
```

**Example success response** — `201 Created`

```json
{"ballot_id":1}
```

**Side effects**

- Stores one ballot with a new id, the poll id, the `voter_id` and a frozen copy of the ranking.
- Records the pair `(pollId, voter_id)` so the same voter cannot vote on this poll again.
- A **rejected** ballot stores nothing, so a voter whose ballot was refused can still cast a
  valid one afterwards (unless the poll has closed in the meantime).

**Closed polls:** once a poll's `closing_time` has been reached, every ballot is refused
with `400` and the message `poll <id> closed at <closing_time>; ballots are no longer
accepted`. This is checked after the API key and the poll id, and **before** the body, so a
closed poll reports that it is closed even when the body is also invalid. Polls without a
closing time accept ballots for as long as they exist.

**Status codes**

| Code | When |
|---|---|
| 201 | Ballot stored |
| 400 | `pollId` is not a number; the poll has closed (its `closing_time` is now or earlier); the body is missing, not parseable JSON, or not a JSON object; the body has a field other than `voter_id` and `ranked_option_ids`; `voter_id` missing, blank, not a string, or longer than 100 characters after trimming; `ranked_option_ids` missing, empty or not an array; any entry `null`, not a whole number, negative, or `>=` the poll's option count; an option id listed twice; this `voter_id` already voted on this poll |
| 401 | `X-API-Key` missing, whitespace-only, or never issued by `POST /clients` (and not pre-configured) |
| 404 | No poll has this `pollId`, including a poll that was deleted |
| 405 | Another method used on the ballots path, for example `DELETE` |
| 415 | Body sent without `Content-Type: application/json` |

---

### 3. Get results

`GET /polls/{pollId}/results`

Counts the ballots stored for a poll using the method named in the query string. This is a
pure read: it never changes stored data. It can be called while voting is still open and
after the poll has closed; the `closed` field says which.

**Headers**

| Header | Required | Value |
|---|---|---|
| `X-API-Key` | yes | Any registered key; it does not have to be the poll's creator |

**Path and query parameters**

| Name | Type | Required | Rules |
|---|---|---|---|
| `pollId` | integer (path) | yes | Must parse as a number (400 otherwise) and name an existing poll (404 otherwise) |
| `counting_method` | string (query) | yes | Exactly one of `plurality`, `ranked_choice`, `borda`. Case-sensitive; there is no default. Validated **before** the poll is looked up |

The poll's own stored `counting_method` is ignored here; only this query parameter decides
how ballots are counted.

**Request body:** None.

**Example request**

```bash
curl -s -X GET 'http://localhost:8080/polls/4/results?counting_method=borda' \
  -H "X-API-Key: $API_KEY"
```

**Example success response** — `200 OK`

```json
{"poll_id":4,"counting_method":"borda","winning_option_id":1,"tied_option_ids":[],"counts":{"0":4,"1":8,"2":3},"total_ballots":5,"rounds":[],"closing_time":null,"closed":false}
```

| Field | Meaning |
|---|---|
| `poll_id` | The poll that was counted |
| `counting_method` | The method actually applied, echoed back |
| `winning_option_id` | The winning option id, or `null` when there is no winner: no ballots yet, or a tie |
| `tied_option_ids` | The options tied for the win, in ascending id order, when there is a tie; `[]` otherwise (including when there are no ballots) |
| `counts` | Option id to score. **Votes** for plurality and ranked choice, **points** for Borda. JSON object keys are strings |
| `total_ballots` | How many ballots were counted, including exhausted ones |
| `rounds` | Ranked-choice rounds, in order. Always `[]` for plurality and Borda |
| `closing_time` | The poll's closing time in UTC, or `null` if it never closes |
| `closed` | `true` once the closing time has been reached, so the result is final; `false` while ballots can still change it, including for polls with no closing time |

The key order inside `counts` is not significant and varies between runs of the service, so
read it as a map rather than relying on the order shown in the examples below.

Each entry in `rounds` has `round` (1-based), `counts` for the options still active at the
start of that round, `active_ballots`, `exhausted_ballots`, and `eliminated_option_id`
(`null` in the final round).

#### The three counting methods

**Plurality.** Only each ballot's first choice is counted; everything ranked below it is
ignored. Every option in the poll appears in `counts`, with `0` for options that no ballot
ranked first. The option with the most first-choice votes wins.

**Ranked choice (instant runoff).** Counting proceeds in rounds. In each round every ballot
is assigned to its highest-ranked option that is still active. A ballot whose every ranked
option has been eliminated is *exhausted*: it is reported in `exhausted_ballots`, drops out
of `active_ballots`, and stops affecting the majority threshold. An option wins as soon as
its count is **strictly more than half** of `active_ballots`; otherwise the option with the
fewest votes is eliminated and another round runs. Because eliminated options are dropped,
the top-level `counts` is the **final round's** counts and omits options eliminated earlier
— use `rounds` to see the full picture.

**Borda count.** Every ballot awards `N - 1 - position` points to each option it ranks,
where `N` is the number of options **in the poll** and `position` is the option's 0-based
place on that ballot. With 3 options a first choice earns 2 points, a second 1, a third 0.
Options a ballot leaves unranked get nothing from that ballot, so partial rankings award
fewer total points. The option with the most points wins.

#### Ties

A tie is reported, never decided by option id:

- **Tie for the win.** When two or more options share the highest score, there is no winner:
  `winning_option_id` is `null` and `tied_option_ids` lists the tied options in ascending id
  order. With one plurality vote for option `0` and one for option `1`, the result is
  `"winning_option_id":null,"tied_option_ids":[0,1]` with `counts` `{"0":1,"1":1}`.
- **Ranked choice, everyone level.** If, in any round, no option has a majority and every
  option still in the count has the same number of votes (for example 2–2 in the last two,
  or 2–2–2 in the first round), counting stops in that round with no elimination, and those
  options are reported as tied.
- **Ranked choice, tie for last place.** When some options are ahead but several share the
  fewest votes, one of them must still be eliminated. The earlier rounds decide, most
  recent first: the tied option that had **fewer votes in the latest earlier round where
  they differed** is eliminated. Only if they were level in every earlier round, including
  in round 1 where there is no earlier round, is the **highest** option id eliminated. Check
  `rounds` to see which option was eliminated in each round.

A clear winner always has `"tied_option_ids":[]`, even when lower places are tied.

#### When there are no ballots

For all three methods, a poll with no ballots returns `200` with no winner rather than an
error:

```json
{"poll_id":6,"counting_method":"ranked_choice","winning_option_id":null,"tied_option_ids":[],"counts":{"0":0,"1":0},"total_ballots":0,"rounds":[],"closing_time":null,"closed":false}
```

`winning_option_id` is `null`, `tied_option_ids` is `[]` (no ballots is not a tie), every
option is present in `counts` with `0`,
`total_ballots` is `0`, and `rounds` is empty even for ranked choice.

**Side effects:** none. Nothing is stored, updated or deleted.

**Status codes**

| Code | When |
|---|---|
| 200 | Results computed, including for a poll with no ballots |
| 400 | `counting_method` missing, empty or not one of the three supported values (checked first, so this wins even when the poll does not exist); or `pollId` is not a number |
| 401 | `X-API-Key` missing, whitespace-only, or never issued by `POST /clients` (and not pre-configured) |
| 404 | No poll has this `pollId`, including a poll that was deleted |
| 405 | Another method used on the results path, for example `POST` |
| 500 | Stored ballot data is inconsistent with the poll's options. Not reachable through the public API, because cast ballot validates every ranking; covered by a mocked unit test |

---

### 4. Delete a poll

`DELETE /polls/{pollId}`

Deletes a poll and every ballot cast on it. Only the client program that created the poll
may delete it.

**Headers**

| Header | Required | Value |
|---|---|---|
| `X-API-Key` | yes | Must be the **same key that created the poll** |

**Path and query parameters**

| Name | Type | Required | Rules |
|---|---|---|---|
| `pollId` | integer (path) | yes | Must parse as a number (400 otherwise) and name an existing poll (404 otherwise) |

**Request body:** None.

**Example request**

```bash
curl -s -X DELETE http://localhost:8080/polls/4 \
  -H "X-API-Key: $API_KEY"
```

**Example success response** — `200 OK`

```json
{"poll_id":4,"ballots_deleted":5}
```

**Side effects**

- Removes the poll, then removes every ballot cast on it, reporting the count as
  `ballots_deleted`. The poll is removed **first**, so a concurrent cast-ballot call gets
  404 while the ballots are still being cleared.
- Also forgets which voters voted on that poll.
- Other polls and their ballots are untouched.
- The deletion is permanent; poll ids are never reused.
- A rejected delete (401 or 404) removes nothing.

**Status codes**

| Code | When |
|---|---|
| 200 | Poll and its ballots deleted |
| 400 | `pollId` is not a number |
| 401 | `X-API-Key` missing, whitespace-only, or never issued by `POST /clients` (and not pre-configured), **or** a valid key that did not create this poll |
| 404 | No poll has this `pollId`, including one already deleted |
| 405 | Another method used on this path, for example `PUT` |

---

### 5. Read a poll

`GET /polls/{pollId}`

Returns a poll's question, its options with their ids, its counting method and whether it is
still open. This is how a client instance that only knows a poll id (for example one that
joined a poll another instance created) learns what voters are choosing between. It is a pure
read: it never changes stored data.

**Headers**

| Header | Required | Value |
|---|---|---|
| `X-API-Key` | yes | Any registered key; it does not have to be the poll's creator |

**Path and query parameters**

| Name | Type | Required | Rules |
|---|---|---|---|
| `pollId` | integer (path) | yes | Must parse as a `long` (400 otherwise, including values above 9223372036854775807) and name an existing poll (404 otherwise) |

**Request body:** None.

**Example request**

```bash
curl -s http://localhost:8080/polls/4 -H "X-API-Key: $OTHER_API_KEY"
```

**Example success response** — `200 OK`

```json
{"poll_id":4,"question":"What should we eat for the team lunch?","options":[{"option_id":0,"text":"Tacos"},{"option_id":1,"text":"Pizza"},{"option_id":2,"text":"Sushi"}],"counting_method":"plurality","closing_time":null,"closed":false,"is_owner":false}
```

| Field | Meaning |
|---|---|
| `poll_id` | The poll's id |
| `question` | The question, exactly as created |
| `options` | Every option, in creation order: `option_id` (its zero-based position, the id ballots use) and `text` (its label) |
| `counting_method` | The method given when the poll was created. Results still take their own `counting_method` query parameter |
| `closing_time` | The closing time in UTC (ISO-8601), or `null` for a poll that never closes |
| `closed` | `true` from the closing time onwards (ballots are then refused); always `false` without a closing time |
| `is_owner` | `true` only when the key sending this request created the poll, i.e. may delete it |

The creator's API key is never included, so reading a poll cannot leak another client's key.

**Side effects:** none. Nothing is stored, updated or deleted.

**Status codes**

| Code | When |
|---|---|
| 200 | Poll returned, whether open or closed |
| 400 | `pollId` is not a number, is fractional, or does not fit in a `long` |
| 401 | `X-API-Key` missing, whitespace-only, or never issued by `POST /clients` (and not pre-configured); checked first, so an invalid key never reveals whether a poll exists |
| 404 | No poll has this `pollId` (ids start at `1`), including one that was deleted |
| 405 | `POST` or `PUT` on this path |

---

## Call order rules

**Register before anything else.** Each client instance calls `POST /clients` once and keeps
the `api_key`; every rule below assumes requests carry a registered key. Keys survive
restarts; only a service running on its default in-memory database forgets them.

1. **Create the poll first.** `POST /polls` is the only call that needs no existing poll, and
   its response is the only place a client learns the `poll_id` and `option_ids`.
2. **Keep the `option_ids`.** Option ids are positions within *that poll's* `options` array.
   A client that did not create the poll, or lost the create response, gets the ids with
   their labels from `GET /polls/{pollId}`, so it can always build a valid ballot.
3. **Ballots only after the poll exists.** `POST /polls/{pollId}/ballots` returns 404 for an
   unknown `pollId`.
4. **Option ids must be in range for the poll being voted on.** An id that is valid for a
   different, larger poll is rejected with 400 only because it is out of range here. An id
   that happens to be in range for both polls is accepted silently, as a vote for whatever
   that position means in *this* poll.
5. **One ballot per `voter_id` per poll.** A second ballot from the same `voter_id` on the
   same poll is 400. The same `voter_id` may vote on a *different* poll. A ballot that was
   rejected does not consume the voter's single vote.
6. **Results may be read at any time** — before any ballots are cast, during voting, after
   the poll has closed, and by any valid key. Check `closed` to know whether the result is
   final.
7. **Cast ballots before the closing time.** A poll created with a `closing_time` refuses
   every ballot from that instant on (400). The closing time is fixed when the poll is
   created; there is no way to change it, close a poll early or reopen it. A poll created
   without one never closes.
8. **Delete last.** After a successful `DELETE`, every later call on that poll returns 404:
   casting a ballot, reading results under any counting method, and deleting it again.
9. **Only the creating key can delete.** A delete attempted by another valid key returns 401
   and leaves the poll fully usable, so ballots can still be cast on it afterwards. A closed
   poll can still be deleted by its owner.
10. **Data survives restarts.** Polls, ballots and keys are stored in the database, so after
   a restart (or on another instance of the service using the same database) every call above
   behaves as before, and new ids continue after the old ones. Only a service running on its
   default in-memory database starts empty after a restart, with ids from `1`.

---

## Example usage scenarios

Both scenarios start after registering two client instances, which sets `$API_KEY` and
`$OTHER_API_KEY` (see [Getting a key](#getting-a-key-register-the-client-instance)).

Both scenarios are real runs against a locally started service; the responses are copied
from that run.

### Scenario A — a lunch poll counted three ways, then deleted

**Step 1. Create the poll.**

```bash
curl -s -X POST http://localhost:8080/polls \
  -H "X-API-Key: $API_KEY" -H 'Content-Type: application/json' \
  -d '{"question":"What should we eat for the team lunch?","options":["Tacos","Pizza","Sushi"],"counting_method":"plurality"}'
```

```json
{"poll_id":4,"option_ids":[0,1,2],"closing_time":null}
```

So `0` = Tacos, `1` = Pizza, `2` = Sushi.

**Step 2. Cast five ballots.** Each returns `201` with a new `ballot_id`.

```bash
for b in '{"voter_id":"alice","ranked_option_ids":[0,1,2]}' \
         '{"voter_id":"bob","ranked_option_ids":[1,0,2]}' \
         '{"voter_id":"carol","ranked_option_ids":[1,2,0]}' \
         '{"voter_id":"dave","ranked_option_ids":[2,1,0]}' \
         '{"voter_id":"erin","ranked_option_ids":[1,0,2]}'; do
  curl -s -X POST http://localhost:8080/polls/4/ballots \
    -H "X-API-Key: $API_KEY" -H 'Content-Type: application/json' -d "$b"
  echo
done
```

```json
{"ballot_id":1}
{"ballot_id":2}
{"ballot_id":3}
{"ballot_id":4}
{"ballot_id":5}
```

**Step 3. Read results under each method.**

```bash
curl -s -H "X-API-Key: $API_KEY" 'http://localhost:8080/polls/4/results?counting_method=plurality'
curl -s -H "X-API-Key: $API_KEY" 'http://localhost:8080/polls/4/results?counting_method=borda'
curl -s -H "X-API-Key: $API_KEY" 'http://localhost:8080/polls/4/results?counting_method=ranked_choice'
```

```json
{"poll_id":4,"counting_method":"plurality","winning_option_id":1,"tied_option_ids":[],"counts":{"0":1,"1":3,"2":1},"total_ballots":5,"rounds":[],"closing_time":null,"closed":false}
{"poll_id":4,"counting_method":"borda","winning_option_id":1,"tied_option_ids":[],"counts":{"0":4,"1":8,"2":3},"total_ballots":5,"rounds":[],"closing_time":null,"closed":false}
{"poll_id":4,"counting_method":"ranked_choice","winning_option_id":1,"tied_option_ids":[],"counts":{"0":1,"1":3,"2":1},"total_ballots":5,"rounds":[{"round":1,"counts":{"0":1,"1":3,"2":1},"active_ballots":5,"exhausted_ballots":0,"eliminated_option_id":null}],"closing_time":null,"closed":false}
```

Pizza (`1`) wins under all three. Plurality counts only first choices (3 of 5). Borda gives
Pizza 8 points of the 15 available (5 ballots × 2 points for a first choice). Ranked choice
needs just one round, because 3 of 5 active ballots is already more than half, so
`eliminated_option_id` is `null`.

**Step 4. Delete the poll.**

```bash
curl -s -X DELETE http://localhost:8080/polls/4 -H "X-API-Key: $API_KEY"
```

```json
{"poll_id":4,"ballots_deleted":5}
```

**Step 5. Confirm it is gone.** Results, a new ballot, and a second delete all return 404:

```json
{"timestamp":"2026-10-27T01:35:56.030+00:00","status":404,"error":"Not Found","message":"Unknown poll_id","path":"/polls/4/results"}
{"timestamp":"2026-10-27T01:35:56.041+00:00","status":404,"error":"Not Found","message":"unknown poll_id 4","path":"/polls/4/ballots"}
{"timestamp":"2026-10-27T01:35:56.050+00:00","status":404,"error":"Not Found","message":"unknown poll_id 4","path":"/polls/4"}
```

### Scenario B — a ranked-choice poll that needs two rounds

**Step 1. Create the poll.**

```bash
curl -s -X POST http://localhost:8080/polls \
  -H "X-API-Key: $API_KEY" -H 'Content-Type: application/json' \
  -d '{"question":"Which office snack should we stock?","options":["Chips","Fruit","Cookies"],"counting_method":"ranked_choice"}'
```

Returned `{"poll_id":5,"option_ids":[0,1,2],"closing_time":null}`, so `0` = Chips, `1` = Fruit, `2` = Cookies.

**Step 2. Cast five ballots, two of them partial rankings.**

```bash
for b in '{"voter_id":"v1","ranked_option_ids":[0,1]}' \
         '{"voter_id":"v2","ranked_option_ids":[0]}' \
         '{"voter_id":"v3","ranked_option_ids":[1]}' \
         '{"voter_id":"v4","ranked_option_ids":[1]}' \
         '{"voter_id":"v5","ranked_option_ids":[2,1]}'; do
  curl -s -X POST http://localhost:8080/polls/5/ballots \
    -H "X-API-Key: $API_KEY" -H 'Content-Type: application/json' -d "$b"
  echo
done
```

Each returned `201` (`ballot_id` 6 through 10).

**Step 3. Read the ranked-choice result.**

```bash
curl -s -H "X-API-Key: $API_KEY" 'http://localhost:8080/polls/5/results?counting_method=ranked_choice'
```

```json
{"poll_id":5,"counting_method":"ranked_choice","winning_option_id":1,"tied_option_ids":[],"counts":{"0":2,"1":3},"total_ballots":5,"rounds":[{"round":1,"counts":{"0":2,"1":2,"2":1},"active_ballots":5,"exhausted_ballots":0,"eliminated_option_id":2},{"round":2,"counts":{"0":2,"1":3},"active_ballots":5,"exhausted_ballots":0,"eliminated_option_id":null}],"closing_time":null,"closed":false}
```

Round 1 splits 2–2–1 with no option above half of 5, so Cookies (`2`), the lowest, is
eliminated. In round 2 `v5`'s second preference transfers to Fruit (`1`), giving it 3 of 5 —
more than half — so Fruit wins. Note the top-level `counts` shows only `0` and `1`, because
`2` was eliminated; round 1 in `rounds` still shows all three.

**Step 4. Compare with plurality on the same ballots.**

```bash
curl -s -H "X-API-Key: $API_KEY" 'http://localhost:8080/polls/5/results?counting_method=plurality'
```

```json
{"poll_id":5,"counting_method":"plurality","winning_option_id":null,"tied_option_ids":[0,1],"counts":{"0":2,"1":2,"2":1},"total_ballots":5,"rounds":[],"closing_time":null,"closed":false}
```

Plurality gives a different answer: Chips (`0`) and Fruit (`1`) tie on first choices at 2
each, so there is no winner and `tied_option_ids` lists both. This is why `counting_method`
is a required, explicit parameter.

---

## Misuse examples

Every case below was run against the service; the status is what it actually returned.

### 1. No API key — `401`

```bash
curl -s -X POST http://localhost:8080/polls -H 'Content-Type: application/json' \
  -d '{"question":"Q?","options":["A","B"],"counting_method":"plurality"}'
```

```json
{"timestamp":"2026-10-27T01:35:55.739+00:00","status":401,"error":"Unauthorized","message":"Invalid or missing API key","path":"/polls"}
```

**Why:** `X-API-Key` is required on every endpoint, and the validator rejects a `null` key
before any other work happens.

### 2. Unrecognised API key — `401`

```bash
curl -s -X POST http://localhost:8080/polls -H 'X-API-Key: not-a-real-key' \
  -H 'Content-Type: application/json' \
  -d '{"question":"Q?","options":["A","B"],"counting_method":"plurality"}'
```

```json
{"timestamp":"2026-10-27T01:35:55.754+00:00","status":401,"error":"Unauthorized","message":"Invalid or missing API key","path":"/polls"}
```

**Why:** a key must be one that `POST /clients` issued (or a pre-configured one), matched
exactly. A whitespace-only key fails the same way, and so does a key from a service whose
database was reset.

### 3. A poll with fewer than two options — `400`

```bash
curl -s -X POST http://localhost:8080/polls -H "X-API-Key: $API_KEY" \
  -H 'Content-Type: application/json' \
  -d '{"question":"Q?","options":["Only one"],"counting_method":"plurality"}'
```

```json
{"timestamp":"2026-10-27T01:35:55.776+00:00","status":400,"error":"Bad Request","message":"options must contain between 2 and 50 entries, got 1","path":"/polls"}
```

**Why:** an election needs at least two choices, so fewer than 2 options is refused. Duplicate
options (`["Tacos","Tacos"]`, and also `["Tacos","tacos "]`) and blank options (`["A"," "]`) are
refused for the same reason: they would produce two option ids that mean the same thing, or
one that means nothing. Each gets its own message, such as `option 'tacos' is listed more
than once` or `option at position 1 must not be blank`.

### 4. An option id belonging to a different poll — `400`

Poll `8` has two options (ids `0`, `1`); a separate poll has five (ids `0`–`4`). Sending `4`
to poll `8`:

```bash
curl -s -X POST http://localhost:8080/polls/8/ballots -H "X-API-Key: $API_KEY" \
  -H 'Content-Type: application/json' \
  -d '{"voter_id":"v1","ranked_option_ids":[4]}'
```

```json
{"timestamp":"2026-10-27T01:35:56.285+00:00","status":400,"error":"Bad Request","message":"unknown option id 4","path":"/polls/8/ballots"}
```

**Why:** option ids are validated against the target poll's own option count, so `4` is out of
range for a two-option poll. Note this is caught because the id is out of range, not because
the service knows it came from elsewhere: an id such as `1`, which is in range for both
polls, would be accepted as a vote for this poll's second option.

### 5. The same option ranked twice — `400`

```bash
curl -s -X POST http://localhost:8080/polls/8/ballots -H "X-API-Key: $API_KEY" \
  -H 'Content-Type: application/json' \
  -d '{"voter_id":"v1","ranked_option_ids":[0,1,0]}'
```

```json
{"timestamp":"2026-10-27T01:35:56.296+00:00","status":400,"error":"Bad Request","message":"option id 0 is ranked more than once","path":"/polls/8/ballots"}
```

**Why:** a ranking is an ordering of distinct preferences. Ranking one option both first and
third is contradictory, and would let a single ballot count twice under Borda.

### 6. The same `voter_id` voting twice — `400`

```bash
# first ballot succeeds
curl -s -X POST http://localhost:8080/polls/8/ballots -H "X-API-Key: $API_KEY" \
  -H 'Content-Type: application/json' -d '{"voter_id":"dup","ranked_option_ids":[0]}'
# second ballot from the same voter on the same poll
curl -s -X POST http://localhost:8080/polls/8/ballots -H "X-API-Key: $API_KEY" \
  -H 'Content-Type: application/json' -d '{"voter_id":"dup","ranked_option_ids":[1]}'
```

```json
{"ballot_id":13}
{"timestamp":"2026-10-27T01:35:56.368+00:00","status":400,"error":"Bad Request","message":"voter dup has already voted on this poll","path":"/polls/8/ballots"}
```

**Why:** the repository records each `(pollId, voter_id)` pair and refuses a second ballot, so
one person cannot vote twice. The same `voter_id` *can* vote on a different poll.

### 7. An unsupported counting method — `400`

On create:

```bash
curl -s -X POST http://localhost:8080/polls -H "X-API-Key: $API_KEY" \
  -H 'Content-Type: application/json' \
  -d '{"question":"Q?","options":["A","B"],"counting_method":"approval"}'
```

On results, including the right method in the wrong case:

```bash
curl -s -H "X-API-Key: $API_KEY" 'http://localhost:8080/polls/8/results?counting_method=approval'
curl -s -H "X-API-Key: $API_KEY" 'http://localhost:8080/polls/8/results?counting_method=PLURALITY'
curl -s -H "X-API-Key: $API_KEY" 'http://localhost:8080/polls/8/results'
```

All four return `400`, for example:

```json
{"timestamp":"2026-10-27T01:35:56.415+00:00","status":400,"error":"Bad Request","message":"Unsupported counting_method","path":"/polls/8/results"}
```

**Why:** only `plurality`, `ranked_choice` and `borda` are implemented, matching is
case-sensitive, and the service refuses to guess a default when the parameter is missing.

### 8. Deleting another client's poll — `401`

Poll `10` was created with `$API_KEY`; `$OTHER_API_KEY` belongs to a different client instance:

```bash
curl -s -X DELETE http://localhost:8080/polls/10 -H "X-API-Key: $OTHER_API_KEY"
```

```json
{"timestamp":"2026-10-27T01:35:56.527+00:00","status":401,"error":"Unauthorized","message":"only the client program that created the poll may delete it","path":"/polls/10"}
```

**Why:** `$OTHER_API_KEY` is a valid registered key, so it passes authentication, but it is not
the poll's owner. Nothing is deleted and the poll stays usable. (`$OTHER_API_KEY` *can* still cast ballots on
poll `10` and read its results — ownership only restricts deletion.)

### 9. Using a deleted poll — `404`

After `DELETE /polls/4` succeeded:

```bash
curl -s -X POST http://localhost:8080/polls/4/ballots -H "X-API-Key: $API_KEY" \
  -H 'Content-Type: application/json' -d '{"voter_id":"frank","ranked_option_ids":[0]}'
curl -s -H "X-API-Key: $API_KEY" 'http://localhost:8080/polls/4/results?counting_method=plurality'
curl -s -X DELETE http://localhost:8080/polls/4 -H "X-API-Key: $API_KEY"
```

```json
{"timestamp":"2026-10-27T01:35:56.041+00:00","status":404,"error":"Not Found","message":"unknown poll_id 4","path":"/polls/4/ballots"}
{"timestamp":"2026-10-27T01:35:56.030+00:00","status":404,"error":"Not Found","message":"Unknown poll_id","path":"/polls/4/results"}
{"timestamp":"2026-10-27T01:35:56.050+00:00","status":404,"error":"Not Found","message":"unknown poll_id 4","path":"/polls/4"}
```

**Why:** deletion removes the poll from storage, and every endpoint looks the poll up before
doing anything. Ids are never reused, so a deleted poll is permanently 404.

### 10. A non-numeric poll id — `400`

```bash
curl -s -X DELETE http://localhost:8080/polls/abc -H "X-API-Key: $API_KEY"
```

```json
{"timestamp":"2026-10-27T01:35:56.576+00:00","status":400,"error":"Bad Request","message":"Method parameter 'pollId': Failed to convert value of type 'java.lang.String' to required type 'long'; For input string: \"abc\"","path":"/polls/abc"}
```

**Why:** `pollId` is declared as a `long`, so Spring cannot bind `abc` and rejects the request
before the handler runs. The same applies to the ballots and results paths.

### 11. A body with no `Content-Type` — `415`

```bash
curl -s -X POST http://localhost:8080/polls -H "X-API-Key: $API_KEY" \
  -d '{"question":"Q?","options":["A","B"],"counting_method":"borda"}'
```

```json
{"timestamp":"2026-10-27T01:35:55.860+00:00","status":415,"error":"Unsupported Media Type","message":"Content-Type 'application/x-www-form-urlencoded;charset=UTF-8' is not supported.","path":"/polls"}
```

**Why:** both POST endpoints consume JSON only, so the body cannot be parsed without
`Content-Type: application/json`.

### 12. The wrong HTTP method — `405`

```bash
curl -s -X GET  http://localhost:8080/polls     -H "X-API-Key: $API_KEY"
curl -s -X PUT  http://localhost:8080/polls/1   -H "X-API-Key: $API_KEY"
```

```json
{"timestamp":"2026-10-27T01:35:55.870+00:00","status":405,"error":"Method Not Allowed","message":"Method 'GET' is not supported.","path":"/polls"}
{"timestamp":"2026-10-27T01:35:56.589+00:00","status":405,"error":"Method Not Allowed","message":"Method 'PUT' is not supported.","path":"/polls/1"}
```

**Why:** only the four documented method-and-path combinations are mapped. There is no way to
list or update polls.

### 13. Voting after the poll has closed — `400`

```bash
curl -s -X POST http://localhost:8080/polls -H "X-API-Key: $API_KEY" \
  -H 'Content-Type: application/json' \
  -d '{"question":"Which map next round?","options":["Dust","Inferno","Nuke"],"counting_method":"ranked_choice","closing_time":"2026-12-05T04:41:17Z"}'
# ... after 04:41:17 UTC:
curl -s -X POST http://localhost:8080/polls/1/ballots -H "X-API-Key: $API_KEY" \
  -H 'Content-Type: application/json' -d '{"voter_id":"bo","ranked_option_ids":[2]}'
```

```json
{"poll_id":1,"option_ids":[0,1,2],"closing_time":"2026-12-05T04:41:17Z"}
{"timestamp":"2026-12-05T04:41:18.292+00:00","status":400,"error":"Bad Request","message":"poll 1 closed at 2026-12-05T04:41:17Z; ballots are no longer accepted","path":"/polls/1/ballots"}
```

**Why:** the poll closed at its `closing_time`, so the ballot is refused and nothing is
stored. Ballots cast before then still count, and results stay readable, now with
`"closed":true`:

```json
{"poll_id":1,"counting_method":"ranked_choice","winning_option_id":1,"tied_option_ids":[],"counts":{"0":0,"2":0,"1":1},"total_ballots":1,"rounds":[{"round":1,"counts":{"0":0,"2":0,"1":1},"active_ballots":1,"exhausted_ballots":0,"eliminated_option_id":null}],"closing_time":"2026-12-05T04:41:17Z","closed":true}
```

### 14. A closing time in the past, or without a time zone — `400`

```bash
curl -s -X POST http://localhost:8080/polls -H "X-API-Key: $API_KEY" \
  -H 'Content-Type: application/json' \
  -d '{"question":"Q?","options":["A","B"],"counting_method":"borda","closing_time":"2020-01-01T00:00:00Z"}'
curl -s -X POST http://localhost:8080/polls -H "X-API-Key: $API_KEY" \
  -H 'Content-Type: application/json' \
  -d '{"question":"Q?","options":["A","B"],"counting_method":"borda","closing_time":"2030-06-01T18:00:00"}'
```

```json
{"timestamp":"2026-12-05T04:41:14.217+00:00","status":400,"error":"Bad Request","message":"closing_time must be in the future","path":"/polls"}
{"timestamp":"2026-12-05T04:41:14.227+00:00","status":400,"error":"Bad Request","message":"closing_time must be an ISO-8601 timestamp with a time zone, such as 2026-12-10T18:00:00Z","path":"/polls"}
```

**Why:** a poll that is already closed when it is created could never receive a ballot, and
a timestamp without a time zone (`Z` or an offset such as `+02:00`) is ambiguous, so neither
is accepted. No poll is created.

### 15. Registering without a usable `client_name` — `400`

```bash
curl -s -X POST http://localhost:8080/clients -H 'Content-Type: application/json' -d '{}'
curl -s -X POST http://localhost:8080/clients -H 'Content-Type: application/json' -d '{"client_name":"   "}'
curl -s -X POST http://localhost:8080/clients -H 'Content-Type: application/json' -d '{"client_name":42}'
curl -s -X POST http://localhost:8080/clients -H 'Content-Type: application/json' -d '{"name":"Game Server"}'
```

Each returns `400` with one of these messages, and registers nothing:

```text
client_name is required
client_name is required
client_name must be a string
unknown field 'name'; expected only client_name
```

**Why:** a client must say what it is, as a real string, so its polls and ballots can be
traced back to it. Blank names are rejected after trimming, and misspelled fields are
rejected rather than ignored so a typo such as `clientName` never silently registers an
unnamed client. A name longer than 100 characters (after trimming) is rejected with
`client_name must be at most 100 characters`.
