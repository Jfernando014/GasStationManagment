package com.edu.unicauca.gasstation.backend.statistics.application;

import com.edu.unicauca.gasstation.backend.statistics.domain.calculation.SellerPerformance.*;
import com.edu.unicauca.gasstation.backend.statistics.domain.models.ShiftSaleHistoryRange;
import com.edu.unicauca.gasstation.backend.statistics.domain.ports.SellerPerformanceParameterSource;
import com.edu.unicauca.gasstation.backend.statistics.domain.repositories.ShiftSaleHistoryRepository;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static com.edu.unicauca.gasstation.backend.statistics.SellerPerformanceTestData.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class SellerPerformanceCurrentPeriodTest {
    private final ShiftSaleHistoryRepository repository = mock(ShiftSaleHistoryRepository.class);
    private final SellerPerformanceParameterSource parameters = mock(SellerPerformanceParameterSource.class);
    private final Window month = new Window(LocalDate.of(2026,8,1),LocalDate.of(2026,8,31));
    private final Window elapsed = new Window(month.from(),LocalDate.of(2026,8,3));
    private final SellerPerformanceService service = new SellerPerformanceService(repository,Optional.of(parameters),
            Optional.of(Clock.fixed(Instant.parse("2026-08-04T02:00:00Z"),ZoneOffset.UTC))); // Colombia still August 3.
    @Test void futureMonthDatesDoNotBlockAndFullMonthlyTargetAndMultiplierAreNotProrated() {
        var observed = history(elapsed,sale(A,"100","0"));
        when(repository.readRange(elapsed.from(),elapsed.to())).thenReturn(observed);
        when(parameters.read(month,Measure.FUEL_GALLONS)).thenReturn(new SellerPerformanceParameterSource.Snapshot(
                List.of(target(A,month,Measure.FUEL_GALLONS,"1000")),classified(observed,ShiftPeriod.DAY),
                List.of(new ShiftMultiplier(month,Measure.FUEL_GALLONS,ShiftPeriod.DAY,new BigDecimal("1.5"),"test approved factor"))));
        var report=service.report(month,Measure.FUEL_GALLONS,2);
        assertThat(report.asOf()).isEqualTo(elapsed.to()); assertThat(report.compliance().window()).isEqualTo(month);
        assertThat(report.compliance().sellers().getFirst().percent()).isEqualByComparingTo("10");
        assertThat(report.compliance().sellers().getFirst().target()).isEqualByComparingTo("1000");
        assertThat(report.normalization().sellers().getFirst().normalizedSales()).isEqualByComparingTo("150");
        assertThat(report.compliance().coverage()).hasSize(31);
        assertThat(report.compliance().coverage().stream().filter(day->day.status()==CoverageStatus.FUTURE)).hasSize(28);
        verify(repository).readRange(elapsed.from(),elapsed.to());verifyNoMoreInteractions(repository);
    }
    @Test void anUnprocessedElapsedDateStillBlocksInsteadOfBeingRemovedFromThePeriod() {
        when(repository.readRange(elapsed.from(),elapsed.to())).thenReturn(new ShiftSaleHistoryRange(elapsed.from(),elapsed.to(),
                elapsed.from().datesUntil(elapsed.to().plusDays(1)).map(date->new ShiftSaleHistoryRange.Day(date,null,List.of())).toList()));
        assertThat(service.report(month,Measure.FUEL_GALLONS,2).compliance().reason()).isEqualTo(Reason.HISTORY_INCOMPLETE); verifyNoInteractions(parameters);
    }
    @Test void aFutureOnlyRequestReadsNeitherHistoryNorParameters() {
        var report=service.report(new Window(DATE.plusDays(1),DATE.plusDays(3)),Measure.FUEL_GALLONS,2);
        assertThat(report.compliance().reason()).isEqualTo(Reason.FUTURE_PERIOD);assertThat(report.compliance().sellers()).isEmpty();verifyNoInteractions(repository,parameters);
    }
    @Test void aCertifiedEmptyElapsedRangeIsNoDataAndFutureDatesAreNotMissingSales() {
        when(repository.readRange(elapsed.from(),elapsed.to())).thenReturn(history(elapsed));
        var report=service.report(month,Measure.FUEL_GALLONS,2);
        assertThat(report.compliance().availability()).isEqualTo(Availability.NO_DATA);
        assertThat(report.compliance().coverage().getFirst().status()).isEqualTo(CoverageStatus.PROCESSED_EMPTY);verifyNoInteractions(parameters);
    }
    @Test void aTargetForElapsedDatesDoesNotBecomeTheRequestedMonthlyTarget() {
        var observed=history(elapsed,sale(A,"100","0")); when(repository.readRange(elapsed.from(),elapsed.to())).thenReturn(observed);
        when(parameters.read(month,Measure.FUEL_GALLONS)).thenReturn(new SellerPerformanceParameterSource.Snapshot(List.of(target(A,elapsed,Measure.FUEL_GALLONS,"100")),List.of(),List.of()));
        var seller=service.report(month,Measure.FUEL_GALLONS,2).compliance().sellers().getFirst();
        assertThat(seller.reason()).isEqualTo(Reason.TARGET_PERIOD_MISMATCH);assertThat(seller.percent()).isNull();
    }
}
