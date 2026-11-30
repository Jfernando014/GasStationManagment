package com.edu.unicauca.gasstation.backend.incentives.infrastructure.listeners;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import com.edu.unicauca.gasstation.backend.incentives.domain.models.JournalClosure;
import com.edu.unicauca.gasstation.backend.incentives.domain.services.AdditiveSalesRegistrationService;
import com.edu.unicauca.gasstation.backend.sales.JournalClosedEvent;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

/** The listener must never throw: the journal is already closed and committed when it runs. */
class JournalClosedAdditiveSalesListenerTest {

    private static final LocalDate DATE = LocalDate.of(2026, 4, 18);
    private static final LocalDateTime CLOSED_AT = LocalDateTime.of(2026, 4, 18, 18, 30);
    private static final JournalClosedEvent EVENT = new JournalClosedEvent(42L, DATE, 118L, CLOSED_AT);
    private static final JournalClosure CLOSURE = new JournalClosure(DATE, 42L, 118L, CLOSED_AT);

    private AdditiveSalesRegistrationService registration;
    private JournalClosedAdditiveSalesListener listener;

    @BeforeEach
    void setUp() {
        registration = mock(AdditiveSalesRegistrationService.class);
        listener = new JournalClosedAdditiveSalesListener(registration);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(longs = 42L)
    void aClosedJournalIsRegisteredWithTheDataOfTheEventEvenWithoutItsId(Long journalId) {
        listener.onJournalClosed(new JournalClosedEvent(journalId, DATE, 118L, CLOSED_AT));

        verify(registration).registerClosedJournal(new JournalClosure(DATE, journalId, 118L, CLOSED_AT));
        verifyNoMoreInteractions(registration);
    }

    @Test
    void whenTheRegistrationFailsTheDateIsMarkedPendingWithTheSameClosingAndTheCause() {
        IllegalStateException cause = new IllegalStateException("sales is down");
        doThrow(cause).when(registration).registerClosedJournal(CLOSURE);

        assertThatCode(() -> listener.onJournalClosed(EVENT)).doesNotThrowAnyException();

        verify(registration).markPending(CLOSURE, cause);
    }

    @Test
    void whenMarkingThePendingStateAlsoFailsTheListenerStillDoesNotThrow() {
        doThrow(new IllegalStateException("sales is down")).when(registration).registerClosedJournal(CLOSURE);
        doThrow(new IllegalStateException("db is down")).when(registration).markPending(any(), any());

        assertThatCode(() -> listener.onJournalClosed(EVENT)).doesNotThrowAnyException();
    }
}
