package com.lecoders.poll.results;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.lecoders.poll.Poll;
import com.lecoders.poll.PollRepository;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;

// Test level: Class test of ResultsService with mocked storage, for errors real storage cannot
// produce; ResultsServiceClassTest covers it with real objects. Label AI-generated with Claude
// Code (Opus 5.5); reviewed and tested by Gabriel Mieses.
/**
 * Mocked repository tests distinguish bad requests from corrupt storage.
 *
 * <p>AI-generated with OpenAI Codex; integration tested by Haoran (@lek1ma).
 */
@ExtendWith(MockitoExtension.class)
class ResultsServiceTest {
    @Mock
    private PollRepository polls;
    @Mock
    private RankedBallotStore ballots;
    private ResultsService service;

    @BeforeEach
    void setUp() {
        service = new ResultsService(polls, ballots);
    }

    // AI-generated with OpenAI Codex; reviewed and tested by Haoran Guo.
    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"PLURALITY", "Ranked_choice", "Borda", "approval", " ",
        " plurality", "plurality ", "ranked-choice"})
    void invalidMethodPartitionsNeverAccessStorage(String method) {
        assertThatThrownBy(() -> service.results(77, method))
                .isInstanceOfSatisfying(ResponseStatusException.class, error -> {
                    assertThat(error.getStatusCode().value()).isEqualTo(400);
                    assertThat(error.getReason()).isEqualTo("Unsupported counting_method");
                });
        verifyNoInteractions(polls, ballots);
    }

    @ParameterizedTest
    @ValueSource(longs = {Long.MIN_VALUE, -1, 0, 1, 77, Long.MAX_VALUE})
    void absentNumericPollIdsReturnNotFound(long pollId) {
        when(polls.findById(pollId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.results(pollId, "plurality"))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        error -> assertThat(error.getStatusCode().value()).isEqualTo(404));
        verify(polls).findById(pollId);
        verifyNoInteractions(ballots);
    }

    @ParameterizedTest
    @EnumSource(CountingMethod.class)
    void existingEmptyPollReturnsZeroCountsForEveryMethod(CountingMethod method) {
        when(polls.findById(77)).thenReturn(Optional.of(
                new Poll(77L, "Question", List.of("A", "B", "C"), "secret", "plurality")));
        when(ballots.findRankings(77)).thenReturn(List.of());
        ResultsService.ResultResponse result = service.results(77, method.wireName());
        assertThat(result.pollId()).isEqualTo(77);
        assertThat(result.countingMethod()).isEqualTo(method.wireName());
        assertThat(result.winningOptionId()).isNull();
        assertThat(result.totalBallots()).isZero();
        assertThat(result.counts()).isEqualTo(Map.of(0L, 0L, 1L, 0L, 2L, 0L));
        assertThat(result.rounds()).isEmpty();
    }

    @ParameterizedTest
    @MethodSource("com.lecoders.poll.results.ResultsTestFixtures#elections")
    void requestedMethodsUseSharedElectionOracle(CountingMethod method,
            List<List<Long>> rankings, Map<Long, Long> expected) {
        when(polls.findById(77)).thenReturn(Optional.of(
                new Poll(77L, "Question", List.of("A", "B", "C"), "secret", "plurality")));
        when(ballots.findRankings(77)).thenReturn(rankings);
        ResultsService.ResultResponse result = service.results(77, method.wireName());
        assertThat(result.pollId()).isEqualTo(77);
        assertThat(result.countingMethod()).isEqualTo(method.wireName());
        assertThat(result.counts()).isEqualTo(expected);
        assertThat(result.winningOptionId()).isEqualTo(1L);
        assertThat(result.totalBallots()).isEqualTo(3);
        verify(ballots).findRankings(77);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("com.lecoders.poll.results.ResultsTestFixtures#invalidBallotSets")
    void corruptRankingPartitionsReturnServerError(String partition, List<List<Long>> rankings) {
        when(polls.findById(77)).thenReturn(Optional.of(
                new Poll(77L, "Question", List.of("A", "B", "C"), "secret", "plurality")));
        when(ballots.findRankings(77)).thenReturn(rankings);
        for (CountingMethod method : CountingMethod.values()) {
            assertThatThrownBy(() -> service.results(77, method.wireName())).as(partition)
                    .isInstanceOfSatisfying(ResponseStatusException.class, error -> {
                        assertThat(error.getStatusCode().value()).isEqualTo(500);
                        assertThat(error.getReason()).isEqualTo("Invalid stored ballot data");
                        assertThat(error.getCause()).isInstanceOf(IllegalArgumentException.class);
                    });
        }
    }

    @Test
    void rejectsMethodBeforeQueryingStorage() {
        assertThatThrownBy(() -> service.results(77, "bad"))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        error -> assertThat(error.getStatusCode().value()).isEqualTo(400));
        verifyNoInteractions(polls, ballots);
    }

    @Test
    void unknownPollIsNotAnEmptyElection() {
        when(polls.findById(77)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.results(77, "plurality"))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        error -> assertThat(error.getStatusCode().value()).isEqualTo(404));
        verifyNoInteractions(ballots);
    }

    @Test
    void readsActualStoredRankingsAndHonorsRequestedMethod() {
        when(polls.findById(77)).thenReturn(Optional.of(
                new Poll(77L, "Question", List.of("A", "B"), "secret", "plurality")));
        when(ballots.findRankings(77)).thenReturn(List.of(List.of(1L, 0L)));
        ResultsService.ResultResponse result = service.results(77, "borda");
        assertThat(result.countingMethod()).isEqualTo("borda");
        assertThat(result.winningOptionId()).isEqualTo(1L);
        assertThat(result.totalBallots()).isEqualTo(1);
    }

    @Test
    void corruptStorageReturnsServerError() {
        when(polls.findById(77)).thenReturn(Optional.of(
                new Poll(77L, "Question", List.of("A", "B"), "secret", "plurality")));
        when(ballots.findRankings(77)).thenReturn(List.of(List.of(999L)));
        assertThatThrownBy(() -> service.results(77, "borda"))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        error -> assertThat(error.getStatusCode().value()).isEqualTo(500));
    }
}
