package com.edu.unicauca.gasstation.backend.statistics.infrastructure.listeners;

import com.edu.unicauca.gasstation.backend.sales.JournalClosedEvent;
import com.edu.unicauca.gasstation.backend.sales.SellerCloseQuery;
import com.edu.unicauca.gasstation.backend.shifts.daystaff.DayStaff;
import com.edu.unicauca.gasstation.backend.shifts.daystaff.DayStaffQuery;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static com.edu.unicauca.gasstation.backend.statistics.ShiftSaleRegistrationTestData.*;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class JournalClosingSalesGuardTest {
    @Mock SellerCloseQuery sales;
    @Mock DayStaffQuery staff;
    @InjectMocks JournalClosingSalesGuard guard;
    private final JournalClosedEvent event = new JournalClosedEvent(DATE, 105L);

    @Test
    void assignedSellersWithoutSubmissionsCannotBeLockedOutOfRetrying() {
        when(sales.findVendorClosesByDate(DATE)).thenReturn(List.of());
        when(staff.getDayStaff(DATE)).thenReturn(day(member(WORKER_A, "DIA", "TITULAR")));
        assertThatThrownBy(() -> guard.requireRecordedCloses(event)).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("sin cierres guardados");
    }

    @Test
    void recordedClosesKeepTheExistingClosingPolicy() {
        when(sales.findVendorClosesByDate(DATE)).thenReturn(List.of(close(WORKER_A, "DIA")));
        assertThatCode(() -> guard.requireRecordedCloses(event)).doesNotThrowAnyException();
        verifyNoInteractions(staff);
    }

    @Test
    void confirmedEmptyStaffCanCloseWithoutInventedSales() {
        when(sales.findVendorClosesByDate(DATE)).thenReturn(List.of());
        when(staff.getDayStaff(DATE)).thenReturn(day());
        assertThatCode(() -> guard.requireRecordedCloses(event)).doesNotThrowAnyException();
    }

    @Test
    void unconfirmedEmptyStaffDoesNotProveThereWereNoSellers() {
        when(sales.findVendorClosesByDate(DATE)).thenReturn(List.of());
        when(staff.getDayStaff(DATE)).thenReturn(new DayStaff(DATE, List.of(), List.of(),
                DayStaff.Step1Status.PENDING, false, List.of()));
        assertThatThrownBy(() -> guard.requireRecordedCloses(event)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void aSalesFailureIsPropagatedWithoutTreatingItAsZero() {
        var failure = new IllegalStateException("sales unavailable");
        when(sales.findVendorClosesByDate(DATE)).thenThrow(failure);
        assertThatThrownBy(() -> guard.requireRecordedCloses(event)).isSameAs(failure);
        verifyNoInteractions(staff);
    }

    @Test
    void missingStaffIsNotEvidenceOfAnEmptyDay() {
        when(sales.findVendorClosesByDate(DATE)).thenReturn(List.of());
        when(staff.getDayStaff(DATE)).thenReturn(null);
        assertThatThrownBy(() -> guard.requireRecordedCloses(event)).isInstanceOf(IllegalStateException.class);
    }
}
