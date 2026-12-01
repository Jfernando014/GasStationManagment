package com.edu.unicauca.gasstation.backend.sales.infrastructure.persistence.adapters;

import com.edu.unicauca.gasstation.backend.sales.domain.Journal;
import com.edu.unicauca.gasstation.backend.sales.domain.JournalRepository;
import com.edu.unicauca.gasstation.backend.sales.domain.JournalStatus;
import com.edu.unicauca.gasstation.backend.sales.domain.JournalStep;
import com.edu.unicauca.gasstation.backend.sales.domain.StepStatus;
import com.edu.unicauca.gasstation.backend.sales.domain.services.JournalService;
import com.edu.unicauca.gasstation.backend.shifts.daystaff.DayStaff.Step1Status;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("DayJournalAdapter - Secondary adapter satisfying shifts DayJournalPort")
class DayJournalAdapterTest {

    @Mock
    private JournalRepository journalRepository;

    @Mock
    private JournalService journalService;

    @InjectMocks
    private DayJournalAdapter adapter;

    private LocalDate date;
    private Journal journal;
    private JournalStep step1;
    private JournalStep step2;

    @BeforeEach
    void setUp() {
        date = LocalDate.of(2026, 8, 5);
        step1 = JournalStep.builder()
                .stepNumber(1)
                .name("Medición inicial")
                .status(StepStatus.PENDING)
                .build();
        step2 = JournalStep.builder()
                .stepNumber(2)
                .name("Asignación de turnos")
                .status(StepStatus.PENDING)
                .build();

        journal = Journal.builder()
                .id(10L)
                .date(date)
                .consecutive(5L)
                .status(JournalStatus.OPEN)
                .steps(new ArrayList<>(List.of(step1, step2)))
                .build();
    }

    /** An empty value stands for a date without journal. */
    @ParameterizedTest(name = "paso 1 {0}: {1}")
    @CsvSource({", NO_JOURNAL", "PENDING, PENDING", "COMPLETED, CONFIRMED"})
    @DisplayName("Reports the status of step 1 of the journal of the date")
    void reportsTheStatusOfStepOne(StepStatus stepOne, Step1Status expected) {
        if (stepOne != null) {
            step1.setStatus(stepOne);
        }
        when(journalRepository.findByDate(date))
                .thenReturn(stepOne == null ? Optional.empty() : Optional.of(journal));

        assertThat(adapter.step1Status(date)).isEqualTo(expected);
    }

    @ParameterizedTest(name = "jornada {0}: editable {1}")
    @CsvSource({", true", "OPEN, true", "CLOSED, false"})
    @DisplayName("A date is editable unless its journal is CLOSED, even without journal yet")
    void isEditableUnlessTheJournalIsClosed(JournalStatus status, boolean editable) {
        if (status != null) {
            journal.setStatus(status);
        }
        when(journalRepository.findByDate(date))
                .thenReturn(status == null ? Optional.empty() : Optional.of(journal));

        assertThat(adapter.isEditable(date)).isEqualTo(editable);
    }

    @Test
    @DisplayName("Marks step 1 as completed and advances step 2 to in progress")
    void marksStep1CompletedSuccessfully() {
        when(journalRepository.findByDate(date)).thenReturn(Optional.of(journal));
        when(journalService.getOrCreateJournal(date)).thenReturn(journal);

        adapter.markStep1Completed(date);

        assertThat(step1.getStatus()).isEqualTo(StepStatus.COMPLETED);
        assertThat(step1.getCompletedAt()).isNotNull();
        assertThat(step2.getStatus()).isEqualTo(StepStatus.IN_PROGRESS);
        verify(journalRepository).save(journal);
    }

    @Test
    @DisplayName("Throws IllegalStateException when attempting to mark completed on closed journal")
    void throwsWhenJournalIsClosed() {
        journal.setStatus(JournalStatus.CLOSED);
        when(journalRepository.findByDate(date)).thenReturn(Optional.of(journal));

        assertThatThrownBy(() -> adapter.markStep1Completed(date))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("closed");
    }
}
