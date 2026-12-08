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

---

## Create poll and read poll

`POST /polls`, the `CreatePollRequest.parse` unit that validates its body, the closing-time
check in `PollController`, `PollRepository`, `GET /polls/{pollId}` and the `PollView` it
returns.

<!-- AI-generated with Claude Code (Opus 5.5); reviewed by JB Diei. Issue #43. -->

**Test classes**

| Short name | Class | Level | Shared setup and test doubles |
|---|---|---|---|
| CPC | `poll/CreatePollControllerTest` | Controller over MockMvc, real repositories | `createPoll(...)` helpers; shared `VALID_POLL` body; keys from `support/MockApiKeys` |
| CPR | `poll/CreatePollRequestTest` | Unit test of `CreatePollRequest.parse` | `@Nested` group for each input; `body(...)` builds a valid body with one field changed; shared `assertRejected` |
| CTC | `poll/ClosingTimeControllerTest` | Controller over MockMvc, real repositories | `support/MutableClock`; `@BeforeEach` resets it to 2026-12-10T12:00:00Z |
| PR | `poll/PollRepositoryTest` | Unit test of `PollRepository` | `@BeforeEach` creates a new, empty repository |
| RPC | `read/ReadPollControllerTest` | Whole application over MockMvc, real repositories | `support/MutableClock`; `@BeforeEach` resets the clock; `@Nested` group for each input |
| PV | `read/PollViewTest` | Unit test of `PollView.of` | Fixed poll, owner key and closing instant; no Spring context |

### `POST /polls`: `X-API-Key` header

Checked before the body.

| Partition | Example | Expected | Tests |
|---|---|---|---|
| Missing | no header | 401 | CPC `createPoll_missingApiKey_returns401` |
| Blank | `"   "` | 401 | CPC `createPoll_blankApiKey_returns401` |
| Unknown | `not-a-real-key` | 401, even with an invalid closing time | CPC `createPoll_unknownApiKey_returns401`; CTC `Create.invalidKey_isCheckedBeforeClosingTime` |
| Valid | client A or B | 201; that key becomes the owner | CPC `createPoll_valid_returns201WithPollIdAndOptionIds`, `createPoll_secondClientKey_returns201` |

### `POST /polls`: request body as a whole

| Partition | Example | Expected | Tests |
|---|---|---|---|
| JSON object with known fields only | `{"question":…,"options":…,"counting_method":…}` | valid | CPR `Body.validObject_isParsed` |
| Missing or empty body | `""` | 400 "request body is missing or is not valid JSON" | CPC `createPoll_emptyBody_returns400WithCleanMessage` |
| JSON value that is not an object | `null`, `[]`, `"text"`, `5` | 400 "must be a JSON object" | CPR `Body.javaNull_isRejected`, `Body.nonObjectJson_isRejected[null, [], "text", 5]` |
| Unknown or misspelled field | `countingMethod`, `Question`, `closingTime`, `extra` | 400 "unknown field '…'" | CPR `Body.unknownOrMisnamedField_isRejectedByName`; CPC `createPoll_camelCaseField_returns400NamingTheField` |
| Stored options are a copy | caller changes its list afterwards | stored options unchanged and unmodifiable | CPR `Body.options_areCopiedAndUnmodifiable` |

### `POST /polls`: `question`

Boundaries: length 1 to 500 characters, counted after trimming.

| Partition | Example | Expected | Tests |
|---|---|---|---|
| Missing, `null`, empty or only whitespace | absent, `null`, `""`, `"   "` | 400 "question is required" | CPR `Question.missing_isRequired`, `Question.nullOrBlank_isRequired`; CPC `createPoll_missingQuestion_returns400`, `createPoll_blankQuestion_returns400` |
| Not a string | `123`, `true`, `["Q"]`, `{"text":"Q"}` | 400 "question must be a string" | CPR `Question.nonString_isRejected`; CPC `createPoll_numericQuestion_returns400` |
| Length 1 (lower boundary) | `"Q"` | valid | CPR `Question.oneCharacter_lowerBoundary_isAccepted` |
| Length 500 (upper boundary) | 500 × `q` | valid | CPR `Question.atMaxLength_isAccepted` |
| Length 501 (above upper boundary) | 501 × `q` | 400 "question must be at most 500 characters" | CPR `Question.oneOverMaxLength_isRejected`; CPC `createPoll_questionOverMaxLength_returns400` |
| Surrounding whitespace | `"  Next map? "` | stored as `"Next map?"` | CPR `Question.surroundingWhitespace_isTrimmed`; CPC `createPoll_paddedQuestionAndOptions_areStoredTrimmed` |

### `POST /polls`: `options` as a whole

Boundaries: 2 to 50 entries.

| Partition | Example | Expected | Tests |
|---|---|---|---|
| Missing or `null` | absent, `null` | 400 "options is required" | CPR `Options.missing_isRequired`, `Options.jsonNull_isRequired`; CPC `createPoll_missingOptions_returns400` |
| Not an array | `"Dust,Nuke"`, `2`, `{"0":"Dust"}` | 400 "options must be an array of strings" | CPR `Options.nonArray_isRejected` |
| 0 entries (below) | `[]` | 400 "between 2 and 50 entries, got 0" | CPR `Options.belowMinimumCount_isRejected[0]`; CPC `createPoll_zeroOptions_returns400` |
| 1 entry (just below lower boundary) | `["Only one"]` | 400 "…, got 1" | CPR `Options.belowMinimumCount_isRejected[1]`; CPC `createPoll_oneOption_returns400` |
| 2 entries (lower boundary) | `["A","B"]` | valid | CPR `Options.withinCountBoundaries_isAccepted[2]`; CPC `createPoll_eachSupportedCountingMethod_returns201` |
| 3 entries (just above lower boundary) | `["Dust","Inferno","Nuke"]` | valid; ids 0, 1, 2 | CPR `Options.withinCountBoundaries_isAccepted[3]`; CPC `createPoll_valid_returns201WithPollIdAndOptionIds` |
| 50 entries (upper boundary) | 50 distinct labels | valid; ids 0 to 49 | CPR `Options.withinCountBoundaries_isAccepted[50]`; CPC `createPoll_fiftyOptions_returns201AndFiftyOneReturns400` |
| 51 entries (just above upper boundary) | 51 distinct labels | 400 "…, got 51" | CPR `Options.oneOverMaximumCount_isRejected`; CPC `createPoll_fiftyOptions_returns201AndFiftyOneReturns400` |
| Order | `["C","A","B"]` | kept as sent; an option's id is its position | CPR `Options.order_isKept` |

### `POST /polls`: each option

Boundaries: length 1 to 100 characters, counted after trimming. Duplicates are compared
after trimming and ignoring letter case.

| Partition | Example | Expected | Tests |
|---|---|---|---|
| Not a string | `null`, `1`, `true`, `["A"]` | 400 "option at position N must be a string" | CPR `Option.nonString_isRejectedWithPosition`; CPC `createPoll_nullOption_returns400`, `createPoll_numericOptions_returns400` |
| Empty or only whitespace | `""`, `"   "` | 400 "option at position N must not be blank" | CPR `Option.blank_isRejectedWithPosition`; CPC `createPoll_blankOption_returns400` |
| Length 1 (lower boundary) | `"A"` | valid | CPR `Option.oneCharacter_lowerBoundary_isAccepted` |
| Length 100 (upper boundary) | 100 × `o` | valid | CPR `Option.atMaxLength_isAccepted` |
| Length 101 (above upper boundary) | 101 × `o` | 400 "must be at most 100 characters" | CPR `Option.oneOverMaxLength_isRejected` |
| Surrounding whitespace | `" Dust "` | stored as `"Dust"` | CPR `Option.surroundingWhitespace_isTrimmed`; CPC `createPoll_paddedQuestionAndOptions_areStoredTrimmed` |
| Exact duplicate | `["Tacos","Tacos"]` | 400 "option 'Tacos' is listed more than once" | CPR `Option.duplicateIgnoringSpacesAndCase_isRejected`; CPC `createPoll_duplicateOptions_returns400` |
| Duplicate apart from padding | `["Tacos","Tacos "]` | 400, same message | CPR `Option.duplicateIgnoringSpacesAndCase_isRejected`; CPC `createPoll_optionsDifferingOnlyByPadding_returns400` |
| Duplicate apart from case | `["Tacos","tacos"]`, `["Tacos","Pizza"," TACOS"]` | 400, same message | CPR `Option.duplicateIgnoringSpacesAndCase_isRejected`; CPC `createPoll_optionsDifferingOnlyByCase_returns400` |

### `POST /polls`: `counting_method`

| Partition | Example | Expected | Tests |
|---|---|---|---|
| Each supported value | `plurality`, `ranked_choice`, `borda` | valid | CPR `CountingMethod.supportedMethod_isAccepted`; CPC `createPoll_eachSupportedCountingMethod_returns201` |
| Missing or `null` | absent, `null` | 400 "counting_method is required" | CPR `CountingMethod.missing_isRequired`, `CountingMethod.jsonNull_isRequired`; CPC `createPoll_missingCountingMethod_returns400` |
| Empty | `""` | 400 "counting_method must be one of [plurality, ranked_choice, borda]" | CPR `CountingMethod.unsupportedOrWrongType_isRejected[""]`; CPC `createPoll_blankCountingMethod_returns400` |
| Unsupported name | `approval`, `ranked-choice`, `ranked_choiced` | 400, same message | CPR `CountingMethod.unsupportedOrWrongType_isRejected`; CPC `createPoll_unsupportedCountingMethod_returns400` |
| Supported name in the wrong case or padded | `Plurality`, `BORDA`, `" borda"` | 400, same message | CPR `CountingMethod.unsupportedOrWrongType_isRejected`; CPC `createPoll_wrongCaseCountingMethod_returns400ListingSupportedMethods` |
| Not a string | `1`, `true` | 400, same message | CPR `CountingMethod.unsupportedOrWrongType_isRejected[1, true]` |

### `POST /polls`: `closing_time`

The shape is checked by `CreatePollRequest`. The value is checked against the clock by
`PollController`: it must be **strictly after** now, so exactly now is rejected.

| Partition | Example (now = N) | Expected | Tests |
|---|---|---|---|
| Missing or `null` | absent, `null` | 201; the poll never closes | CPR `ClosingTime.missing_meansNeverCloses`, `ClosingTime.jsonNull_meansNeverCloses`; CTC `Create.absent_createsPollThatNeverCloses`, `Create.jsonNull_createsPollThatNeverCloses` |
| Future, UTC | `2026-12-10T18:00:00Z` | 201; echoed unchanged | CPR `ClosingTime.string_isPassedOnUnchanged`; CTC `Create.futureUtcTimestamp_isStoredAndEchoed` |
| Future, other offset | `2026-12-10T20:30:00+02:00` | 201; echoed in UTC | CTC `Create.otherOffset_isEchoedInUtc` |
| Fractional seconds | `2026-12-10T18:00:00.250Z` | 201; fraction kept | CTC `Create.fractionalSeconds_areKept` |
| Just after now (above boundary) | N + 1 ms | 201 | CTC `Create.oneMillisecondAfterNow_isAccepted` |
| Exactly now (boundary) | N | 400 "closing_time must be in the future" | CTC `Create.exactlyNow_isRejected` |
| Just before now (below boundary) | N − 1 ms | 400, same message | CTC `Create.oneMillisecondBeforeNow_isRejected` |
| Far past | `2020-01-01T00:00:00Z` | 400 | CTC `Create.farPast_isRejected` |
| Not an ISO-8601 timestamp with a zone | `""`, `"   "`, `"tomorrow"`, `"2026-12-10"`, no zone, month 13, space instead of `T` | 400 "closing_time must be an ISO-8601 timestamp with a time zone, …" | CTC `Create.notAnIsoTimestampWithZone_isRejected` |
| Not a string | `5`, `true`, `[…]`, `{"at":…}` | 400, same message | CPR `ClosingTime.nonString_isRejectedAsInvalidTimestamp`; CTC `Create.jsonObject_isRejectedAsUnreadableBody` |

### `PollRepository`

| Partition | Example | Expected | Tests |
|---|---|---|---|
| Save a new poll (no id) | id `null` | gets the next id; fields kept | PR `save_newPoll_assignsIdAndKeepsFields`, `save_assignsIncreasingIds` |
| Save a poll that has an id | id `42` | keeps that id | PR `save_pollWithId_keepsThatId` |
| Delete an existing poll | saved id | removed; returns true | PR `deleteById_existingPoll_removesItAndReturnsTrue` |
| Delete an unknown poll | unused id | returns false | PR `deleteById_unknownPoll_returnsFalse` |
| Delete one of several | two saved polls | the other stays | PR `deleteById_leavesOtherPollsInPlace` |

### `GET /polls/{pollId}`: `pollId` path parameter

| Partition | Example | Expected | Tests |
|---|---|---|---|
| Existing poll | id from `POST /polls` | 200 with question, labelled options and status | RPC `PollId.existingPoll_returns200WithQuestionLabelledOptionsAndStatus` |
| Valid number, no such poll | `999999`, `0`, `-1`, `9223372036854775807` (largest long) | 404 | RPC `PollId.unknownButValidId_returns404` |
| Deleted poll | id of a deleted poll | 404 | RPC `PollId.deletedPoll_returns404` |
| Not parseable as a long | `abc`, `1.5`, `9223372036854775808` (largest long + 1), `%20` | 400 | RPC `PollId.notParsableAsLong_returns400` |

### `GET /polls/{pollId}`: `X-API-Key` header

| Partition | Example | Expected | Tests |
|---|---|---|---|
| Missing | no header | 401 | RPC `ApiKey.missingKey_returns401` |
| Blank, unknown or retired demo key | `"   "`, `not-a-real-key`, `demo-key-1` | 401 | RPC `ApiKey.blankOrUnknownKey_returns401` |
| Unknown key on an unknown poll | bad key, poll `999999` | 401, not 404, so it doesn't reveal which polls exist | RPC `ApiKey.unknownKeyOnUnknownPoll_returns401NotRevealingThePollIsMissing` |
| Owner's key | creator's key | 200; `is_owner` true | RPC `PollId.existingPoll_returns200WithQuestionLabelledOptionsAndStatus`; PV `creatorsKey_isOwner` |
| Another valid key | a second client's key | 200; `is_owner` false | RPC `ApiKey.anotherClientsKey_canReadButIsNotOwner`; PV `anyOtherKey_isNotOwner` (`null`, `""`, `other-key`, `OWNER-KEY`, `" owner-key"`) |
| Any key | — | the response never contains the creator's key | RPC `ApiKey.response_neverContainsTheCreatorsKey` |

### `GET /polls/{pollId}`: the poll's closing time

| Partition | Example (closing time C) | Expected | Tests |
|---|---|---|---|
| No closing time | never closes | `closing_time` null, `closed` false | PV `noClosingTime_isNullAndNeverClosed` |
| Future closing time | any offset | shown in UTC; `closed` false | RPC `ClosingTime.futureClosingTime_isShownInUtcAndPollIsOpen`; PV `closingTime_isReportedInUtc` |
| Just before C (below boundary) | C − 1 ms | `closed` false | RPC `ClosingTime.oneMillisecondBeforeClosing_isOpen`; PV `oneMillisecondBeforeClosing_isOpen` |
| Exactly at C (boundary) | C | `closed` true | RPC `ClosingTime.exactlyAtClosing_isClosed`; PV `exactlyAtClosing_isClosed` |
| Just after C (above boundary) | C + 1 ms | `closed` true | PV `oneMillisecondAfterClosing_isClosed` |
| Well after C | later | still readable (200); `closed` true | RPC `ClosingTime.afterClosing_isStillReadableAndClosed` |

### `GET /polls/{pollId}`: options in the response, and use with other endpoints

| Partition | Example | Expected | Tests |
|---|---|---|---|
| 2 options (lower boundary) | `["A","B"]` | ids 0 and 1 | PV `twoOptions_lowerBoundary_areNumberedZeroAndOne` |
| Many options | 5 options | ids follow creation order | PV `manyOptions_keepTheirCreationOrderAsIds` |
| Option ids shared with other endpoints | read, then vote and count | the ids from the read are the ones ballots and results use | RPC `WithOtherEndpoints.optionIdsFromRead_areTheOnesBallotsAndResultsUse` |
| Repeated reads | same poll read twice | identical, nothing changes | RPC `WithOtherEndpoints.readingIsSafeAndRepeatable` |
| Other HTTP methods on the path | `PUT`, `PATCH` | 405 | RPC `WithOtherEndpoints.otherMethodsOnThePollPath_areNotAllowed` |
| View is immutable | change the options after building | view unchanged | PV `options_cannotBeChangedAfterTheViewIsBuilt`, `copiesIdQuestionAndCountingMethod` |

---

## Delete poll

`DELETE /polls/{pollId}`, and the repository units it calls: `PollRepository.deleteById` and
`BallotRepository.deleteByPollId`.

<!-- AI-generated with Claude (Anthropic); reviewed by Aliasgar Sakarwala (as8199). Issue #45. -->

**Test classes**

| Short name | Class | Level | Shared setup and test doubles |
|---|---|---|---|
| DPC | `delete/DeletePollControllerTest` | Controller over MockMvc, repositories **mocked** with Mockito | `@BeforeEach` stubs poll 5 owned by client A with 3 ballots; `verifyNothingDeleted()` checks the mocks were never asked to delete |
| DPF | `integration/DeletePollFlowTest` | Controller over MockMvc, **real** repositories (the success, wrong-owner and unknown-poll cases of DPC again, with the mocks replaced by real repositories) | `@BeforeEach` creates a 3-option poll owned by client A with 2 ballots |
| DPI | `integration/DeletePollIntegrationTest` | Whole application, **real** repositories, nothing mocked (internal integration; `Reused` reruns every DPC scenario with the mocks replaced by real repositories) | `@BeforeEach` creates a poll owned by client A with 3 ballots; `AfterDelete` deletes it first |
| DPP | `delete/DeletePollPartitionsTest` | Whole application, real repositories | `support/MutableClock` replaces the clock (reset in `@BeforeEach`); `@Nested` groups per input |
| PR | `poll/PollRepositoryTest` | Unit test of `PollRepository` | New empty repository per test |
| BR | `ballot/BallotRepositoryTest` | Unit test of `BallotRepository` | New empty repository per test |
| RCF | `integration/RegisteredClientFlowTest` | Whole application, **no pre-configured keys** | Keys come only from `POST /clients` |

Inputs are checked in this order, so each partition below assumes the earlier inputs are
valid: `X-API-Key` is a known key, then `pollId` names a poll, then the key owns that poll.

### `X-API-Key` header

| Partition | Example | Expected | Tests |
|---|---|---|---|
| Missing | no header | 401, nothing deleted | DPC `deletePoll_missingApiKey_returns401AndDeletesNothing` |
| Blank | `"   "` | 401 | DPC `deletePoll_blankApiKey_returns401` |
| Unknown | `not-a-real-key` | 401, poll never looked up | DPC `deletePoll_unknownApiKey_returns401WithoutLookingUpPoll` |
| Unknown key, unknown poll | `not-a-real-key`, poll `999999` | 401, not 404 (does not reveal whether the poll exists) | DPP `ApiKey.unknownKeyOnUnknownPoll_returns401NotRevealingThePollIsMissing` |
| Valid, not the owner | client B | 401, poll still usable | DPC `deletePoll_otherClientKey_returns401AndDeletesNothing`; DPF `deletePoll_byOtherClient_leavesPollUsable` |
| Owner's key with surrounding spaces | `" test-key-client-a "` | 401, poll kept | DPP `ApiKey.ownerKeyWithSurroundingSpaces_returns401AndKeepsPoll` |
| Owner's key in a different case | `TEST-KEY-CLIENT-A` | 401, poll kept | DPP `ApiKey.ownerKeyInDifferentCase_returns401AndKeepsPoll` |
| Valid, owner | client A | 200 | DPC `deletePoll_creatorKey_returns200WithPollIdAndBallotCount`; DPF `deletePoll_removesPollAndReportsItsBallots` |
| Registered key, owner / another registered instance | keys from `POST /clients` | 200 / 401 | RCF `fullLifecycle_worksWithRegisteredKeysAndOwnershipFollowsTheKey`, `instancesOfTheSameProgram_areToldApart` |

### `pollId` path parameter

Boundary: ids are positive and start at `1`; any value that fits in a `long` is accepted as
an id, anything else is a 400.

| Partition | Example | Expected | Tests |
|---|---|---|---|
| Existing poll | id from `POST /polls` | 200 | DPF `deletePoll_removesPollAndReportsItsBallots` |
| Unknown positive id | `99` | 404 | DPC `deletePoll_unknownPoll_returns404` |
| Zero (just below the first id) | `0` | 404 | DPP `PollId.validLongNamingNoPoll_returns404[0]` |
| Negative | `-1` | 404 | DPP `PollId.validLongNamingNoPoll_returns404[-1]` |
| Largest `long` (upper boundary) | `9223372036854775807` | 404 | DPP `PollId.validLongNamingNoPoll_returns404[9223372036854775807]` |
| Just above the largest `long` | `9223372036854775808` | 400 | DPP `PollId.notParsableAsLong_returns400[9223372036854775808]` |
| Fraction | `1.5` | 400 | DPP `PollId.notParsableAsLong_returns400[1.5]` |
| Blank | `%20` | 400 | DPP `PollId.notParsableAsLong_returns400[%20]` |
| Letters | `abc` | 400 | DPC `deletePoll_nonNumericPollId_returns400` |
| Already deleted | id deleted a moment ago | 404 | DPF `deletePoll_twice_secondCallReturns404` |

### State of the poll being deleted

| Partition | Example | Expected | Tests |
|---|---|---|---|
| No ballots (lower boundary) | new poll | 200, `ballots_deleted: 0` | DPP `PollState.noBallots_lowerBoundary_reportsZeroDeleted`; BR `deleteByPollId_pollWithNoBallots_returnsZero` |
| One ballot | 1 voter | 200, `ballots_deleted: 1` | DPP `PollState.oneBallot_reportsOneDeleted` |
| Several ballots | 2, 3 voters | 200, count matches | DPF `deletePoll_removesPollAndReportsItsBallots`; DPC `deletePoll_creatorKey_returns200WithPollIdAndBallotCount` |
| Many ballots | 25 voters | 200, `ballots_deleted: 25`, poll then 404 | DPP `PollState.manyBallots_areAllDeleted` |
| Closed poll | closing time passed | owner 200, others still 401 | DPP `PollState.closedPoll_canStillBeDeletedByItsOwner` |

### Side effects

| Partition | Expected | Tests |
|---|---|---|
| Poll removed before its ballots | new ballots get 404 while ballots are cleared | DPC `deletePoll_creatorKey_deletesPollBeforeItsBallots`; DPI `Reused.creatorKey_removesThePollAndAllItsBallots` (both gone) |
| Later calls on the deleted poll | cast ballot, results and read all 404 | DPI `AfterDelete` (results for all three methods, read, cast, delete again); DPF `deletePoll_thenCastBallot_returns404`; RCF `fullLifecycle_worksWithRegisteredKeysAndOwnershipFollowsTheKey`; `read/ReadPollControllerTest` `PollId.deletedPoll_returns404` |
| Other polls | untouched, with their ballots and results | PR `deleteById_leavesOtherPollsInPlace`; BR `deleteByPollId_removesOnlyThatPollsBallots`; `integration/ResultsHttpTest` `deletionRemovesResultsAndPreservesOtherPolls`; `integration/ResultsIntegrationTest` `deletionAndPollIsolationUseRealStorage` |
| Voters of the deleted poll | forgotten, so the one-vote rule no longer blocks them | BR `deleteByPollId_forgetsVotersOfThatPoll` |
| Rejected delete (401 or 404) | nothing removed | DPI `Reused` 401/404/400 tests check both repositories; DPC `verifyNothingDeleted()` in every 401 test; DPP `ApiKey` tests read the poll afterwards |

### `PollRepository.deleteById` (unit)

| Partition | Expected | Tests |
|---|---|---|
| Existing poll | removed, returns `true` | PR `deleteById_existingPoll_removesItAndReturnsTrue` |
| Unknown poll | returns `false` | PR `deleteById_unknownPoll_returnsFalse` |
| Other polls present | left in place | PR `deleteById_leavesOtherPollsInPlace` |

---

## Client registration

`POST /clients`, the `RegisterClientRequest.parse` unit that validates its body,
`ClientRepository`, and how `ApiKeyValidator` accepts the keys it issues.

<!-- AI-generated with Claude (Anthropic); reviewed by Aliasgar Sakarwala (as8199). Issue #45. -->

**Test classes**

| Short name | Class | Level | Shared setup and test doubles |
|---|---|---|---|
| RCR | `client/RegisterClientRequestTest` | Unit test of `RegisterClientRequest.parse` | `@Nested` groups `Body` and `ClientName`; shared `parse` and `assertRejected` helpers |
| CR | `client/ClientRepositoryTest` | Class test of `ClientRepository` | `@BeforeEach` creates a new, empty repository |
| AKV | `client/ApiKeyValidatorTest` | Class test of `ApiKeyValidator` with a real `ClientRepository` | `@BeforeEach` creates a fresh repository and a validator with no pre-configured keys |
| CRC | `client/ClientRegistrationControllerTest` | Controller over MockMvc, real `ClientRepository` | `register(body)` helper |
| RCF | `integration/RegisteredClientFlowTest` | Whole application, **no pre-configured keys** (internal integration with every poll endpoint) | `registerClient(name)` helper returns a fresh key |

`POST /clients` needs no API key, so the body is the only input.

### Request body as a whole

| Partition | Example | Expected | Tests |
|---|---|---|---|
| JSON object with only `client_name` | `{"client_name": "Game Server"}` | 201 | CRC `validName_returns201WithIdTrimmedNameAndUuidKey` |
| Not a JSON object | `null`, `[]`, `["Game Server"]`, `"Game Server"`, `42`, `true` | 400 | RCR `Body.nonObjectJson_isRejected`; CRC `invalidBody_returns400AndRegistersNothing` |
| No body at all (Java `null`) | — | 400 | RCR `Body.javaNull_isRejected` |
| Empty object | `{}` | 400 "client_name is required" | RCR `Body.emptyObject_isMissingTheName` |
| Unknown or misspelled field | `{"clientName": …}`, `{"name": …}`, extra field | 400 "unknown field" | RCR `Body.unknownField_isRejected`; CRC `invalidBody_returns400AndRegistersNothing` |
| Missing or malformed JSON | empty body, `{"client_name": `, `not json` | 400 | CRC `missingOrMalformedJson_returns400` |
| No `Content-Type: application/json` | form content type | 415 | CRC `noContentType_returns415` |
| Any `X-API-Key` header | `not-a-real-key` | ignored, 201 | CRC `anyApiKeyHeader_isIgnored` |
| Any rejected body | — | nothing registered | CRC `invalidBody_returns400AndRegistersNothing` |
| Other HTTP methods | `GET`, `DELETE` | 405 | CRC `otherMethods_return405` |

### `client_name`

Boundary: 1 to 100 characters **after** leading and trailing whitespace is removed.

| Partition | Example | Expected | Tests |
|---|---|---|---|
| `null` | `null` | 400 "required" | RCR `ClientName.nullEmptyOrBlank_isRequired` |
| Empty (0 characters, below the boundary) | `""` | 400 "required" | RCR `ClientName.nullEmptyOrBlank_isRequired` |
| Blank | `"   "`, `"\t\n"` | 400 "required" | RCR `ClientName.nullEmptyOrBlank_isRequired`; CRC `invalidBody_returns400AndRegistersNothing` |
| Not a string | `42`, `true`, `["a"]`, `{"a": 1}`, `1.5` | 400 "must be a string" | RCR `ClientName.nonString_isRejected`; CRC `invalidBody_returns400AndRegistersNothing` |
| 1 character (lower boundary) | `"a"` | accepted | RCR `ClientName.oneCharacter_lowerBoundary_isAccepted` |
| Typical | `"Election Simulator"` | accepted | RCR `ClientName.normalName_isAccepted` |
| 100 characters (upper boundary) | 100 × `n` | accepted | RCR `ClientName.maxLength_upperBoundary_isAccepted`; CRC `maxLengthName_isAccepted` |
| 101 characters (just above) | 101 × `n` | 400 "at most 100 characters" | RCR `ClientName.oneOverMaxLength_isRejected`; CRC `oneOverMaxLengthName_isRejected` |
| Over 100 only because of padding | 3 spaces + 100 × `n` + 3 spaces | accepted, trimmed | RCR `ClientName.overMaxLengthOnlyBecauseOfPadding_isAccepted` |
| Surrounding whitespace | `"  Game Server \t"` | stored as `"Game Server"` | RCR `ClientName.surroundingWhitespace_isTrimmed`; CRC `validName_returns201WithIdTrimmedNameAndUuidKey` |
| Inner spaces and capitals | `"Map  Vote BOT"` | kept as given | RCR `ClientName.innerWhitespaceAndCase_arePreserved` |
| Non-ASCII | `"Élection 投票"` | accepted | RCR `ClientName.nonAsciiName_isAccepted` |
| Same name as an existing client | registered twice | 2 separate clients, different ids and keys | CR `sameNameTwice_givesTwoInstancesWithDifferentIdsAndKeys`; CRC `sameNameTwice_registersTwoInstancesWithDifferentIdsAndKeys` |

### `ClientRepository` (class)

| Partition | Expected | Tests |
|---|---|---|
| First and later registrations | ids 1, 2, … | CR `register_assignsIncreasingIdsStartingAtOne` |
| Issued key | a random UUID | CR `register_issuesRandomUuidKey`; CRC `validName_returns201WithIdTrimmedNameAndUuidKey` |
| Lookup of an issued key | found | CR `registeredKey_isFoundAndExists`; CRC `registeredKey_isStoredWithTheClient` |
| Lookup of `null`, empty, blank, unknown or all-zero UUID | not found | CR `unknownNullOrBlankKey_isNotFound` |
| Issued key changed slightly (case, leading space, one character missing) | not found | CR `keyLookup_isExactAndCaseSensitive` |
| 500 concurrent registrations | all ids and keys unique | CR `concurrentRegistrations_allGetUniqueIdsAndKeys` |

### Keys issued by registration, used on the poll endpoints

| Partition | Expected | Tests |
|---|---|---|
| Registered key | accepted | AKV `registeredKey_isAccepted` |
| Key registered after the validator was created | accepted | AKV `keyRegisteredAfterTheValidatorWasCreated_isAccepted` |
| Two instances of the same program | each key accepted on its own | AKV `everyRegisteredInstance_isAcceptedIndependently`; RCF `instancesOfTheSameProgram_areToldApart` |
| Missing, empty, blank, never issued, old demo key | 401 | AKV `missingBlankOrNeverIssuedKey_isRejected`; RCF `neverIssuedKey_isRejectedOnEveryEndpoint`, `oldDemoAndTestKeys_areRejectedWhenNoKeysAreConfigured` |
| No registered clients and no pre-configured keys | every key 401 | AKV `noRegisteredClientsAndNoConfiguredKeys_rejectsEverything` |
| Pre-configured key (`POLL_API_KEYS`) alongside registered keys | both accepted; not trimmed at request time | AKV `preConfiguredKey_isAcceptedAlongsideRegisteredKeys`, `configOnlyConstructor_knowsNoRegisteredClients` |
| Registered keys on every poll endpoint | create, vote, results, delete work; only the creating key deletes; ballots record the submitting key | RCF `fullLifecycle_worksWithRegisteredKeysAndOwnershipFollowsTheKey`, `ballots_recordWhichClientInstanceSubmittedThem` |
| Committed configuration | contains no API keys | RCF `committedProductionConfig_containsNoApiKeys` |
