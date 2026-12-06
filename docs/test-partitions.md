# Equivalence partitions and test mapping

For each unit and endpoint, this file lists the equivalence partitions defined for every
input, including the values at, just below and just above each boundary, and the tests that
cover each partition. Each section covers one area of the service. Add new areas as their
own `##` section.

Test classes are under `src/test/java/com/lecoders/poll/`. A test written as
`Class.Group.method` is in a JUnit `@Nested` group inside `Class`. A `[values]` suffix
lists the inputs of a parameterized test.

---

## Cast ballot and closing time

`POST /polls/{pollId}/ballots`, the `CastBallotRequest.parse` unit that validates its body,
the `BallotRepository.saveIfFirstVote` one-vote rule, and `Poll.isClosedAt`.

<!-- AI-generated with Claude Code (Opus 5.5); reviewed by JB Diei. Issue #44. -->

**Test classes**

| Short name | Class | Level | Shared setup and test doubles |
|---|---|---|---|
| CBC | `ballot/CastBallotControllerTest` | Controller over MockMvc, real repositories | `@BeforeEach` creates a fresh 3-option poll (option ids 0, 1, 2) owned by client A; `castBallot(...)` helpers; keys from `support/MockApiKeys` |
| CBR | `ballot/CastBallotRequestTest` | Unit test of `CastBallotRequest.parse` | `@Nested` groups for each input; shared `parse` and `assertRejected` helpers; always a 3-option poll |
| BR | `ballot/BallotRepositoryTest` | Unit test of `BallotRepository` | `@BeforeEach` creates a new, empty repository |
| CTC | `poll/ClosingTimeControllerTest` | Controller over MockMvc, real repositories | `support/MutableClock` replaces the system clock; `@BeforeEach` resets it to 2026-12-10T12:00:00Z |
| PCT | `poll/PollClosingTimeTest` | Unit test of `Poll.isClosedAt` | Fixed closing instant; no Spring context |

Inputs are checked in this order, so each partition below assumes the earlier inputs are
valid: `X-API-Key`, then `pollId`, then closing time, then the body.

### `X-API-Key` header

| Partition | Example | Expected | Tests |
|---|---|---|---|
| Missing | no header | 401 | CBC `castBallot_missingApiKey_returns401` |
| Blank | `"   "` | 401 | CBC `castBallot_blankApiKey_returns401` |
| Unknown | `not-a-real-key` | 401 | CBC `castBallot_unknownApiKey_returns401`; CTC `Cast.closedPoll_stillChecksKeyAndPollFirst` |
| Valid, owner of the poll | client A | 201 | CBC `castBallot_validFullRanking_returns201WithBallotId` (and every other CBC success test) |
| Valid, not the owner | client B | 201 | CBC `castBallot_differentClientKey_returns201`; CTC `Cast.oneMillisecondBeforeClosing_isAccepted` |

### `pollId` path parameter

| Partition | Example | Expected | Tests |
|---|---|---|---|
| Existing poll | id from `POST /polls` | 201 | CBC `castBallot_validFullRanking_returns201WithBallotId` |
| Unknown poll | created id + 1000, `999999` | 404 | CBC `castBallot_unknownPoll_returns404`; CTC `Cast.closedPoll_stillChecksKeyAndPollFirst` |
| Deleted poll | id of a poll deleted by its owner | 404 | CBC `castBallot_deletedPoll_returns404` |
| Not a number | `abc` | 400 | CBC `castBallot_nonNumericPollId_returns400` |

### Closing time of the poll

Boundary: a poll is closed **from** its closing time onwards, so exactly-at is closed.

| Partition | Example (closing time C) | Expected | Tests |
|---|---|---|---|
| No closing time | never closes, even 10 years later | open, 201 | CTC `Cast.pollWithoutClosingTime_acceptsBallotsYearsLater`; PCT `pollWithoutClosingTimeNeverCloses` |
| Well before C | C − 1 day | open | PCT `closedFromTheClosingTimeOnwards[-86400000]` |
| Just before C (below boundary) | C − 1 ms | open, 201 | CTC `Cast.oneMillisecondBeforeClosing_isAccepted`; PCT `closedFromTheClosingTimeOnwards[-1]` |
| Exactly at C (boundary) | C | closed, 400 | CTC `Cast.exactlyAtClosing_isRejected`; PCT `closedFromTheClosingTimeOnwards[0]` |
| Just after C (above boundary) | C + 1 ms | closed | PCT `closedFromTheClosingTimeOnwards[1]` |
| Well after C | C + 1 hour, C + 1 day | closed, 400; nothing stored | CTC `Cast.afterClosing_isRejectedAndStoresNothing`; PCT `closedFromTheClosingTimeOnwards[86400000]` |
| Closed poll with an invalid body | `{"ranked_option_ids": [9]}` | 400 "closed at …" (the closed check comes first) | CTC `Cast.closedPoll_isReportedBeforeBodyErrors` |

The issue asked for ±1 second; the tests use ±1 ms, a tighter boundary.

### Request body as a whole

| Partition | Example | Expected | Tests |
|---|---|---|---|
| JSON object with only `voter_id` and `ranked_option_ids` | `{"voter_id":"alice","ranked_option_ids":[2,0,1]}` | valid | CBR `Body.validObject_isParsed` |
| Missing or empty body | `""` | 400 "request body is missing or is not valid JSON" | CBC `castBallot_emptyBody_returns400WithoutJavaClassNames` |
| Malformed JSON | `{"voter_id":` | 400, same message | CBC `castBallot_malformedJson_returns400WithoutParserDetails` |
| JSON value that is not an object | `null`, `[]`, `"text"`, `5` | 400 "must be a JSON object" | CBR `Body.javaNull_isRejected`, `Body.nonObjectJson_isRejected[null, [], "text", 5]`; CBC `castBallot_jsonNullBody_returns400` |
| Unknown or misspelled field | `voterId`, `Voter_ID`, `closing_time` | 400 "unknown field '…'" | CBR `Body.unknownOrMisnamedField_isRejectedByName`; CBC `castBallot_camelCaseFieldNames_returns400NamingTheField` |

### `voter_id`

Boundaries: length 1 to 100 characters, counted after trimming.

| Partition | Example | Expected | Tests |
|---|---|---|---|
| Missing, `null`, empty or only whitespace | absent, `null`, `""`, `"   "` | 400 "voter_id is required" | CBR `VoterId.missingNullOrBlank_isRequired`; CBC `castBallot_missingVoterId_returns400`, `castBallot_blankVoterId_returns400` |
| Not a string | `123`, `true`, `["a"]`, `{"id":"a"}` | 400 "voter_id must be a string" | CBR `VoterId.nonString_isRejected`; CBC `castBallot_numericVoterId_returns400` |
| Length 1 (lower boundary) | `"a"` | valid | CBR `VoterId.oneCharacter_lowerBoundary_isAccepted` |
| Length 100 (upper boundary) | 100 × `v` | valid | CBR `VoterId.atMaxLength_isAccepted` |
| Length 101 (above upper boundary) | 101 × `v` | 400 "at most 100 characters" | CBR `VoterId.oneOverMaxLength_isRejected` |
| Over 100 only because of padding | space + 100 × `v` + space | valid; trimmed to 100 | CBR `VoterId.overMaxLengthOnlyBecauseOfPadding_isAccepted` |
| Surrounding whitespace | `"  Alice \t"` | trimmed to `"Alice"`; same voter as `"Alice"` | CBR `VoterId.surroundingWhitespace_isTrimmed`; CBC `castBallot_paddedVoterId_countsAsSameVoter` |
| Differs only in case | `"Alice"` vs `"alice"` | different voters, both 201 | CBR `VoterId.caseIsPreserved`; CBC `castBallot_voterIdsDifferingOnlyInCase_areDifferentVoters` |
| First vote on this poll | `"v1"` | 201 | CBC `castBallot_validFullRanking_returns201WithBallotId`; BR `saveIfFirstVote_firstVote_assignsIdAndKeepsFields` |
| Already voted on this poll | `"v1"` twice | 400 "has already voted on this poll" | CBC `castBallot_voterAlreadyVoted_returns400`; BR `saveIfFirstVote_sameVoterSamePoll_returnsEmpty` |
| Voted on a different poll | `"v1"` on poll X, then on poll Y | 201 | CBC `castBallot_voterWhoVotedOnDifferentPoll_returns201`; BR `saveIfFirstVote_sameVoterDifferentPoll_isSaved` |
| Earlier ballot was rejected | `"v1"` with `[9]`, then `[0]` | second gets 201 | CBC `castBallot_rejectedBallot_doesNotBlockLaterValidVote` |
| Voted on a poll that was then deleted | votes are cleared with the poll | voter can vote again | BR `deleteByPollId_forgetsVotersOfThatPoll` |

### `ranked_option_ids` as a whole

Boundaries, for a poll with n = 3 options: length 1 to n.

| Partition | Example | Expected | Tests |
|---|---|---|---|
| Missing, `null` or empty | absent, `null`, `[]` | 400 "must contain at least one option" | CBR `Ranking.missingNullOrEmpty_needsAnOption`; CBC `castBallot_missingRanking_returns400`, `castBallot_emptyRanking_returns400` |
| Not an array | `0`, `"0,1"`, `{"0":1}` | 400 "must be an array of option ids" | CBR `Ranking.nonArray_isRejected`; CBC `castBallot_rankingNotAnArray_returns400WithCleanMessage` |
| 1 entry (lower boundary; partial ranking) | `[1]` | valid | CBR `Ranking.singleEntry_lowerBoundary_isAccepted`; CBC `castBallot_partialRanking_returns201` |
| n entries (upper boundary; every option) | `[2, 0, 1]` | valid | CBR `Ranking.everyOption_upperBoundary_isAccepted`; CBC `castBallot_validFullRanking_returns201WithBallotId` |
| n + 1 entries (above upper boundary) | `[0, 1, 2, 0]` | 400 "ranked more than once" | CBR `Ranking.moreEntriesThanOptions_isRejectedAsRepeat`; CBC `castBallot_rankingLongerThanOptionCount_returns400` |
| Repeated entry | `[1, 0, 1]` | 400 "option id 1 is ranked more than once" | CBR `OptionId.repeatedEntry_isRejected`; CBC `castBallot_duplicateOptionId_returns400` |
| Stored ranking is a copy | caller changes its list afterwards | stored ranking unchanged and unmodifiable | CBR `Body.ranking_isCopiedAndUnmodifiable` |

### Each entry of `ranked_option_ids`

Boundaries, for a poll with n = 3 options: valid ids are 0 to n − 1 = 2.

| Partition | Example | Expected | Tests |
|---|---|---|---|
| Below lower boundary | `-1` | 400 "unknown option id -1" | CBR `OptionId.outOfRange_isUnknown[-1]`; CBC `castBallot_negativeOptionId_returns400` |
| At lower boundary | `0` | valid | CBR `OptionId.atRangeBoundaries_isAccepted[0]`; CBC `castBallot_optionIdAtRangeBoundary_returns201[0]` |
| At upper boundary (n − 1) | `2` | valid | CBR `OptionId.atRangeBoundaries_isAccepted[2]`; CBC `castBallot_optionIdAtRangeBoundary_returns201[2]` |
| Above upper boundary (n) | `3` | 400 "unknown option id 3" | CBR `OptionId.outOfRange_isUnknown[3]`; CBC `castBallot_optionIdTooLarge_returns400` |
| Far above, still a valid int | `2147483647` | 400 | CBR `OptionId.outOfRange_isUnknown[2147483647]` |
| Whole number beyond int range | `99999999999`, 30-digit number | 400 "unknown option id …" | CBR `OptionId.outOfRange_isUnknown[99999999999, …]`; CBC `castBallot_optionIdBeyondIntRange_returns400WithCleanMessage` |
| Fraction | `1.9`, `1.0` | 400 "must be a whole number" (not rounded) | CBR `OptionId.fractionOrNonNumber_isRejected[1.9, 1.0]`; CBC `castBallot_fractionalOptionId_returns400InsteadOfRoundingDown` |
| Not a number | `"1"`, `true`, `[1]` | 400 "must be a whole number" | CBR `OptionId.fractionOrNonNumber_isRejected["1", true, [1]]`; CBC `castBallot_stringOptionId_returns400` |
| `null` | `[0, null]` | 400 "unknown option id null" | CBR `OptionId.nullEntry_isUnknown`; CBC `castBallot_nullOptionId_returns400` |
