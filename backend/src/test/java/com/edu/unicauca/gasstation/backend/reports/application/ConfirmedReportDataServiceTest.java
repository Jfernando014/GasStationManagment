package com.edu.unicauca.gasstation.backend.reports.application;

import com.edu.unicauca.gasstation.backend.reports.domain.models.ReportDay;
import com.edu.unicauca.gasstation.backend.reports.exception.ReportGenerationException;
import com.edu.unicauca.gasstation.backend.sales.ConfirmedSalesQuery;
import com.edu.unicauca.gasstation.backend.sales.ConfirmedSalesQuery.*;
import com.edu.unicauca.gasstation.backend.sales.JournalStateQuery;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class ConfirmedReportDataServiceTest {
    private final LocalDate date = LocalDate.of(2026,8,3);
    private final ReportDataService data = mock(ReportDataService.class);
    private final ConfirmedSalesQuery history = mock(ConfirmedSalesQuery.class);
    private final JournalStateQuery states = mock(JournalStateQuery.class);
    private final ConfirmedReportDataService service = new ConfirmedReportDataService(data,history,states);

    @Test void anOpenJournalCannotFallBackToMigratedOrDraftSales() {
        when(history.read(date,date)).thenReturn(new Range(List.of(new Coverage(date,"ABSENT")),List.of()));
        when(states.read(date,date)).thenReturn(List.of(new JournalStateQuery.Day(date,JournalStateQuery.State.OPEN)));
        assertThat(service.findDays(date,date)).isEmpty();
        verifyNoInteractions(data);
    }

    @Test void closedPendingHistoryIsNotATotalOfZeroAndDoesNotExposeDraftReportData() {
        when(history.read(date,date)).thenReturn(new Range(List.of(new Coverage(date,"PENDING")),List.of()));
        when(states.read(date,date)).thenReturn(List.of(new JournalStateQuery.Day(date,JournalStateQuery.State.CLOSED)));
        assertThat(service.findDays(date,date)).isEmpty();
        verifyNoInteractions(data);
    }

    @Test void certifiedEmptyClosedDayIsARealZeroEvenWithoutMeasurementsOrCash() {
        when(history.read(date,date)).thenReturn(new Range(List.of(new Coverage(date,"PROCESSED_EMPTY")),List.of()));
        when(states.read(date,date)).thenReturn(List.of(new JournalStateQuery.Day(date,JournalStateQuery.State.CLOSED)));
        when(data.findDay(date)).thenReturn(Optional.empty());
        var result=service.findDays(date,date).getFirst();
        assertThat(result.totalGallons()).isZero(); assertThat(result.totalBasket()).isZero();
        assertThat(result.totalCash()).isNull();
    }

    @Test void inconsistentLiveTotalsCannotBecomeAFinalBalance() {
        when(history.read(date,date)).thenReturn(new Range(List.of(new Coverage(date,"PROCESSED")),List.of(
                new SellerShift(date,UUID.randomUUID(),"001","DIA",BigDecimal.TEN,BigDecimal.ONE))));
        when(states.read(date,date)).thenReturn(List.of(new JournalStateQuery.Day(date,JournalStateQuery.State.CLOSED)));
        when(data.findDay(date)).thenReturn(Optional.of(new ReportDay(date,ReportDay.Source.LIVE,BigDecimal.ZERO,
                BigDecimal.ZERO,null,BigDecimal.ONE,BigDecimal.ZERO,List.of(),List.of(),List.of(),null,0)));
        assertThatThrownBy(()->service.findDays(date,date)).isInstanceOf(ReportGenerationException.class);
    }
}
