package com.edu.unicauca.gasstation.backend.sales.domain.services;

import com.edu.unicauca.gasstation.backend.sales.domain.Journal;
import com.edu.unicauca.gasstation.backend.sales.domain.JournalStatus;
import com.edu.unicauca.gasstation.backend.sales.domain.JournalStep;
import com.edu.unicauca.gasstation.backend.sales.domain.JournalStepRepository;
import com.edu.unicauca.gasstation.backend.sales.domain.StepStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("JournalStepService - Step Completion and Validation Rules (S1-14)")
class JournalStepServiceTest {

    @Mock
    private JournalStepRepository journalStepRepository;

    @InjectMocks
    private JournalStepService journalStepService;

    /** The steps listed are the only ones the service may ask for. */
    @ParameterizedTest(name = "paso {0} con previos {1}")
    @MethodSource("stepsThatCanBeCompleted")
    @DisplayName("Should mark a step as completed with timestamp when its prerequisites are met")
    void marksAStepAsCompletedWhenItsPrerequisitesAreMet(int stepNumber, Map<Integer, StepStatus> previous) {
        givenSteps(previous);
        JournalStep target = step(stepNumber, StepStatus.PENDING);
        when(journalStepRepository.findByJournalIdAndStepNumber(1L, stepNumber)).thenReturn(Optional.of(target));
        when(journalStepRepository.save(any(JournalStep.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        JournalStep result = journalStepService.markStepAsCompleted(1L, stepNumber);

        assertThat(result.getStatus()).isEqualTo(StepStatus.COMPLETED);
        assertThat(result.getCompletedAt()).isNotNull();
        verify(journalStepRepository).save(target);
    }

    static Stream<Arguments> stepsThatCanBeCompleted() {
        return Stream.of(
                Arguments.of(2, Map.of()),
                Arguments.of(4, Map.of(2, StepStatus.COMPLETED, 3, StepStatus.COMPLETED)),
                // S2-28: step 5 only needs the sales to be closed
                Arguments.of(5, Map.of(2, StepStatus.COMPLETED)));
    }

    private static JournalStep step(int number, StepStatus status) {
        return JournalStep.builder().id(10L * number).stepNumber(number).status(status).build();
    }

    private void givenSteps(Map<Integer, StepStatus> steps) {
        steps.forEach((number, status) -> when(journalStepRepository.findByJournalIdAndStepNumber(1L, number))
                .thenReturn(Optional.of(step(number, status))));
    }

    @ParameterizedTest(name = "paso {0} con previos {1}")
    @MethodSource("stepsWithoutTheirPrerequisites")
    @DisplayName("Should refuse to complete step 4 or 5 while a prerequisite is not completed (S2-28)")
    void refusesToCompleteAStepWithoutItsPrerequisites(int stepNumber, Map<Integer, StepStatus> previous,
                                                       String reason) {
        givenSteps(previous);

        assertThatThrownBy(() -> journalStepService.markStepAsCompleted(1L, stepNumber))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(reason);
        verify(journalStepRepository, never()).save(any());
    }

    static Stream<Arguments> stepsWithoutTheirPrerequisites() {
        return Stream.of(
                Arguments.of(4, Map.of(2, StepStatus.PENDING), "el paso 2 no está completado"),
                Arguments.of(4, Map.of(2, StepStatus.COMPLETED, 3, StepStatus.PENDING),
                        "el paso 3 no está completado"),
                Arguments.of(5, Map.of(2, StepStatus.PENDING), "el paso 2 no está completado"));
    }

    @Test
    @DisplayName("Should throw IllegalArgumentException when step to complete does not exist")
    void throwsExceptionWhenTargetStepNotFound() {
        Long journalId = 1L;
        Integer stepNumber = 3;

        when(journalStepRepository.findByJournalIdAndStepNumber(journalId, stepNumber))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> journalStepService.markStepAsCompleted(journalId, stepNumber))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Paso no encontrado");
    }

    @ParameterizedTest(name = "paso 6 {0}: editable {1}")
    @CsvSource({
            "PENDING,   true",
            "COMPLETED, false",
            // step 6 not found
            ",          false"})
    @DisplayName("A journal is editable only while its step 6 exists and is not completed")
    void isEditableWhileStepSixIsPending(StepStatus stepSix, boolean expected) {
        when(journalStepRepository.findByJournalIdAndStepNumber(1L, 6))
                .thenReturn(Optional.ofNullable(stepSix).map(status -> step(6, status)));

        assertThat(journalStepService.isJournalEditable(1L)).isEqualTo(expected);
    }

    @Test
    @DisplayName("Should throw IllegalStateException when trying to complete any step after journal is closed (S3-03)")
    void throwsExceptionWhenCompletingStepAfterJournalIsClosed() {
        Long journalId = 1L;

        Journal closedJournal = Journal.builder()
                .id(journalId)
                .status(JournalStatus.CLOSED)
                .build();

        JournalStep step2 = JournalStep.builder()
                .id(20L)
                .stepNumber(2)
                .journal(closedJournal)
                .status(StepStatus.PENDING)
                .build();

        when(journalStepRepository.findByJournalIdAndStepNumber(journalId, 2))
                .thenReturn(Optional.of(step2));

        assertThatThrownBy(() -> journalStepService.markStepAsCompleted(journalId, 2))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("cerrada");

        verify(journalStepRepository, never()).save(any());
    }
}
