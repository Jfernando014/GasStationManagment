package com.edu.unicauca.gasstation.backend.statistics.infrastructure.adapters;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.edu.unicauca.gasstation.backend.statistics.domain.calculation.SellerPerformance.*;
import com.edu.unicauca.gasstation.backend.statistics.domain.models.ShiftSaleIdentity;
import com.edu.unicauca.gasstation.backend.statistics.domain.ports.SellerPerformanceParameterSource.Snapshot;
import com.edu.unicauca.gasstation.backend.statistics.infrastructure.persistence.PersistedSellerPerformanceParameters;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ResolvedSellerPerformanceParametersTest {
    private final PersistedSellerPerformanceParameters approved = mock(PersistedSellerPerformanceParameters.class);
    private final PublicContractsSellerPerformanceParameterSource calculated = mock(PublicContractsSellerPerformanceParameterSource.class);
    private final ResolvedSellerPerformanceParameters source = new ResolvedSellerPerformanceParameters(approved, calculated);
    private final Window window = new Window(LocalDate.of(2026, 8, 1), LocalDate.of(2026, 8, 31));

    @Test
    void approvedTargetReplacesItsCalculatedCounterpartWithoutSummingOrLosingOtherWorkers() {
        UUID worker = UUID.randomUUID(), other = UUID.randomUUID();
        var derived = new IndividualTarget(worker, window, Measure.FUEL_GALLONS, BigDecimal.TEN, "CALCULATED");
        var retained = new IndividualTarget(other, window, Measure.FUEL_GALLONS, BigDecimal.ONE, "CALCULATED");
        var revision = new IndividualTarget(worker, window, Measure.FUEL_GALLONS, BigDecimal.ZERO, "registered revision 1");
        when(approved.read(window, Measure.FUEL_GALLONS)).thenReturn(new Snapshot(List.of(revision), List.of(), List.of()));
        when(calculated.read(window, Measure.FUEL_GALLONS)).thenReturn(new Snapshot(List.of(derived, retained), List.of(), List.of()));

        assertThat(source.read(window, Measure.FUEL_GALLONS).targets()).containsExactly(retained, revision);
    }

    @Test
    void reclassificationInvalidatesCalculatedFactorsButPreservesAnApprovedFactor() {
        var identity = new ShiftSaleIdentity(window.from(), "001", "AP_18-24");
        var original = new ShiftClassification(identity, ShiftPeriod.NIGHT, DayType.REGULAR, "CALCULATED");
        var revision = new ShiftClassification(identity, ShiftPeriod.DAY, DayType.REGULAR, "registered revision 2");
        var computed = new ShiftMultiplier(window, Measure.FUEL_GALLONS, ShiftPeriod.NIGHT, BigDecimal.TEN, "CALCULATED");
        var factor = new ShiftMultiplier(window, Measure.FUEL_GALLONS, ShiftPeriod.DAY, BigDecimal.ONE, "registered revision 3");
        when(approved.read(window, Measure.FUEL_GALLONS)).thenReturn(new Snapshot(List.of(), List.of(revision), List.of(factor)));
        when(calculated.read(window, Measure.FUEL_GALLONS)).thenReturn(new Snapshot(List.of(), List.of(original), List.of(computed)));

        var result = source.read(window, Measure.FUEL_GALLONS);
        assertThat(result.classifications()).containsExactly(revision);
        assertThat(result.multipliers()).containsExactly(factor);
    }
}
