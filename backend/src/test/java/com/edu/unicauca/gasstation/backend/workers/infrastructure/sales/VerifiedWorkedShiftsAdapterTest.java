package com.edu.unicauca.gasstation.backend.workers.infrastructure.sales;

import com.edu.unicauca.gasstation.backend.workers.domain.models.*;
import com.edu.unicauca.gasstation.backend.workers.domain.repositories.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class VerifiedWorkedShiftsAdapterTest {
    private final LocalDate date = LocalDate.of(2026, 8, 29);
    private final WorkerDayHoursRepository hours = mock(WorkerDayHoursRepository.class);
    private final HoursSyncRepository sync = mock(HoursSyncRepository.class);
    private final VerifiedWorkedShiftsAdapter adapter = new VerifiedWorkedShiftsAdapter(hours, sync);
    private HoursSync state(boolean confirmed, LocalDateTime closedAt) { return new HoursSync(date, 1L, 1L, closedAt, SyncStatus.PROCESSED, confirmed, 1, null, Instant.now(), Instant.now()); }
    private WorkerDayHours worker(String code, String role, int count, boolean confirmed) {
        return new WorkerDayHours(date, UUID.randomUUID(), "Worker", code, "DIA", role, count, "NONE", null, null, null, 1L, confirmed, List.of());
    }
    @Test void missingOrUnconfirmedAttendanceDoesNotUsePlannedAssignmentCount() {
        when(sync.findBetween(date, date)).thenReturn(List.of()); assertThat(adapter.read(date, date).available()).isFalse();
        when(sync.findBetween(date, date)).thenReturn(List.of(state(false, LocalDateTime.now()))); assertThat(adapter.read(date, date).available()).isFalse(); verifyNoInteractions(hours);
    }
    @Test void preCloseManualHoursAreNotEvidenceOfClosedWorkedShifts() {
        when(sync.findBetween(date, date)).thenReturn(List.of(state(true, null))); assertThat(adapter.read(date, date).available()).isFalse();
    }
    @Test void includesAllFrozenSellingShiftsEvenWithoutSalesExcludingAbsencesAndOtherRoles() {
        when(sync.findBetween(date, date)).thenReturn(List.of(state(true, LocalDateTime.now())));
        when(hours.findBetween(date, date)).thenReturn(List.of(worker("DIA", "TITULAR", 12, true), worker("12-7", "APOYO", 7, true), worker(null, null, 0, true), worker("ADMIN", "ADMIN", 8, true)));
        assertThat(adapter.read(date, date).shifts()).hasSize(2);
    }
    @Test void anUnconfirmedFrozenRowMakesTheDenominatorUnavailable() {
        when(sync.findBetween(date, date)).thenReturn(List.of(state(true, LocalDateTime.now())));
        when(hours.findBetween(date, date)).thenReturn(List.of(worker("DIA", "TITULAR", 12, false)));
        assertThat(adapter.read(date, date).reason()).isEqualTo("WORKED_SHIFTS_NOVELTIES_NOT_CONFIRMED");
    }
}
