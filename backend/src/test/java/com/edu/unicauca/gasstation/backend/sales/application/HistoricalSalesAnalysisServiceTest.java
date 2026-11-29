package com.edu.unicauca.gasstation.backend.sales.application;

import com.edu.unicauca.gasstation.backend.sales.ConfirmedSalesQuery;
import com.edu.unicauca.gasstation.backend.sales.ConfirmedSalesQuery.*;
import com.edu.unicauca.gasstation.backend.sales.api.dto.StatisticsChartResponse.*;
import com.edu.unicauca.gasstation.backend.sales.domain.calculation.StatisticsPeriod;
import com.edu.unicauca.gasstation.backend.sales.domain.models.SalesTargetCategory;
import com.edu.unicauca.gasstation.backend.sales.exception.StatisticsSourceException;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class HistoricalSalesAnalysisServiceTest {
    private final LocalDate day = LocalDate.of(2026, 8, 3);
    private final ConfirmedSalesQuery history = mock(ConfirmedSalesQuery.class);
    private final HistoricalSalesAnalysisService service = new HistoricalSalesAnalysisService(history);

    private SellerShift sale(String amount) {
        return new SellerShift(day, UUID.randomUUID(), UUID.randomUUID().toString(), "AP_18-24",
                new BigDecimal(amount), BigDecimal.ZERO, "Recorded night label");
    }

    @Test void realSeriesConsolidateBeforeAveragingAndPreserveCertifiedZeroWithoutInventingShiftObservations() {
        when(history.read(day, day.plusDays(1))).thenReturn(new Range(List.of(new Coverage(day,"PROCESSED"),
                new Coverage(day.plusDays(1),"PROCESSED_EMPTY")), List.of(sale("0.1"),sale("0.2"))));
        var result = service.trends(day,day.plusDays(1),SalesTargetCategory.FUEL_AGGREGATE,StatisticsPeriod.DAY,2);
        assertThat(result.source()).isEqualTo(Source.REAL_HISTORICAL_SALES);
        assertThat(result.series()).filteredOn(row -> row.id().equals("station/total")).singleElement().satisfies(row -> {
            assertThat(row.points()).extracting(Point::value).containsExactly(new BigDecimal("0.3"),BigDecimal.ZERO);
            assertThat(row.points()).extracting(Point::observations).containsExactly(1,1);
        });
        assertThat(result.series()).filteredOn(row -> row.id().equals("worked-code/AP_18-24/total")).singleElement()
                .satisfies(row -> assertThat(row.points()).hasSize(1));
        assertThat(result.series()).filteredOn(row -> row.id().equals("station/weekday-average")).singleElement().satisfies(row -> {
            assertThat(row.points().get(1).value()).isZero();
            assertThat(row.points().get(2).value()).isNull();
        });
    }

    @Test void nonzeroBaselineUsesExactlyTheSameReadAndKeepsItsExistingDenominatorPolicy() {
        when(history.read(day,day.plusDays(1))).thenReturn(new Range(List.of(new Coverage(day,"PROCESSED"),
                new Coverage(day.plusDays(1),"PROCESSED_EMPTY")),List.of(sale("10"))));
        var result = service.baseline(day,day.plusDays(1),SalesTargetCategory.FUEL_AGGREGATE,2);
        assertThat(result.denominatorPolicy()).isEqualTo("RECORDED_NONZERO_STATION_DAYS");
        assertThat(result.weekdays()).filteredOn(row -> row.dayOfWeek()==DayOfWeek.TUESDAY).singleElement()
                .satisfies(row -> assertThat(row.average()).isNull());
        verify(history,times(1)).read(day,day.plusDays(1));
    }

    @Test void absentDayIsUnavailableAndTruncatedCalendarsAreRejected() {
        when(history.read(day,day)).thenReturn(new Range(List.of(new Coverage(day,"ABSENT")),List.of()));
        assertThat(service.trends(day,day,SalesTargetCategory.BASKET,StatisticsPeriod.DAY,2).availability()).isEqualTo(Availability.UNAVAILABLE);
        when(history.read(day,day.plusDays(1))).thenReturn(new Range(List.of(new Coverage(day,"ABSENT")),List.of()));
        assertThatThrownBy(() -> service.read(day,day.plusDays(1),SalesTargetCategory.BASKET,2,null,null)).isInstanceOf(StatisticsSourceException.class);
    }

    @Test void negativeObservationsRequireAnExplicitPolicyRatherThanDisappearingInsideATotal() {
        when(history.read(day,day)).thenReturn(new Range(List.of(new Coverage(day,"PROCESSED")),List.of(sale("-1"))));
        assertThat(service.trends(day,day,SalesTargetCategory.FUEL_AGGREGATE,StatisticsPeriod.DAY,2).reason()).isEqualTo("ADJUSTMENT_POLICY_REQUIRED");
    }
}
