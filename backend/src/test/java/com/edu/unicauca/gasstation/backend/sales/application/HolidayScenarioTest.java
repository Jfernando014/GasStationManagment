package com.edu.unicauca.gasstation.backend.sales.application;

import com.edu.unicauca.gasstation.backend.sales.ConfirmedSalesQuery;
import com.edu.unicauca.gasstation.backend.sales.domain.calculation.SalesJourneyStatistics.*;
import com.edu.unicauca.gasstation.backend.sales.domain.models.SalesTargetCategory;
import com.edu.unicauca.gasstation.backend.shifts.holidays.HolidayQuery;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class HolidayScenarioTest {
    private final LocalDate date = LocalDate.of(2026,8,3);
    private final ConfirmedSalesQuery history = mock(ConfirmedSalesQuery.class);
    private final HolidayQuery holidays = mock(HolidayQuery.class);
    private final HistoricalSalesAnalysisService service = new HistoricalSalesAnalysisService(history, holidays);

    private ConfirmedSalesQuery.SellerShift sale(String code, String amount) {
        return new ConfirmedSalesQuery.SellerShift(date, UUID.randomUUID(), UUID.randomUUID().toString(), code,
                new BigDecimal(amount), BigDecimal.ZERO);
    }

    @Test void holidayComparisonConsolidatesRecordedShiftsAndRetainsConfirmedZero() {
        when(history.read(date,date)).thenReturn(new ConfirmedSalesQuery.Range(
                List.of(new ConfirmedSalesQuery.Coverage(date,"PROCESSED")),
                List.of(sale("DIA","10.125"),sale("12-7","20.125"),sale("NOCHE","0"))));
        when(holidays.getHolidays(date,date)).thenReturn(Set.of(date));
        var result = service.read(date,date,SalesTargetCategory.FUEL_AGGREGATE,3,
                new Scenario(null,Journey.DAY,DayType.HOLIDAY),new Scenario(null,Journey.NIGHT,DayType.HOLIDAY));
        assertThat(result.analysis().series().getFirst().average()).isEqualByComparingTo("30.250");
        assertThat(result.analysis().series().getFirst().observations()).isEqualTo(1);
        assertThat(result.analysis().series().getFirst().label()).isEqualTo("Festivo / Diurna");
        assertThat(result.analysis().series().getLast().average()).isZero();
        assertThat(result.analysis().series().getLast().available()).isTrue();
        assertThat(result.analysis().series().getLast().observations()).isEqualTo(1);
    }

    @Test void regularExcludesHolidayAndLegacyWeekdayKeepsItsOriginalMeaning() {
        when(history.read(date,date)).thenReturn(new ConfirmedSalesQuery.Range(
                List.of(new ConfirmedSalesQuery.Coverage(date,"PROCESSED")),List.of(sale("DIA","30.25"))));
        when(holidays.getHolidays(date,date)).thenReturn(Set.of(date));
        var result = service.read(date,date,SalesTargetCategory.FUEL_AGGREGATE,3,
                new Scenario(DayOfWeek.MONDAY,Journey.DAY,DayType.REGULAR),new Scenario(DayOfWeek.MONDAY,Journey.DAY));
        assertThat(result.analysis().series().getFirst().observations()).isZero();
        assertThat(result.analysis().series().getFirst().average()).isNull();
        assertThat(result.analysis().series().getFirst().available()).isFalse();
        assertThat(result.analysis().series().getLast().average()).isEqualByComparingTo("30.25");
        assertThat(result.analysis().series().getLast().observations()).isEqualTo(1);
    }
}
