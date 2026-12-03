package com.edu.unicauca.gasstation.backend.incentives.domain.services;
import com.edu.unicauca.gasstation.backend.incentives.domain.models.*;
import com.edu.unicauca.gasstation.backend.incentives.domain.repositories.JournalSyncRepository;
import com.edu.unicauca.gasstation.backend.sales.JournalStateQuery;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
class MonthlyIncentiveQueryServiceTest {
    final YearMonth month=YearMonth.of(2026,8);
    final LocalDate from=month.atDay(1),end=month.atDay(2);
    final IncentiveCalculationService calculation=mock(IncentiveCalculationService.class);
    final JournalSyncRepository synchronization=mock(JournalSyncRepository.class);
    final JournalStateQuery journals=mock(JournalStateQuery.class);
    final Clock clock=Clock.fixed(Instant.parse("2026-08-02T20:00:00Z"),ZoneOffset.UTC);
    MonthlyIncentiveQueryService service(YearMonth start) {
        return new MonthlyIncentiveQueryService(calculation,synchronization,journals,new AccumulationStart(start),clock);
    }
    JournalSync marker(LocalDate date,SyncStatus status) {
        return new JournalSync(date,1L,1L,date.plusDays(1).atStartOfDay(),status,1,null,Instant.EPOCH,Instant.EPOCH);
    }
    void coverage(LocalDate start,List<JournalSync> markers) {
        when(journals.read(start,end)).thenReturn(start.datesUntil(end.plusDays(1))
                .map(date->new JournalStateQuery.Day(date,JournalStateQuery.State.CLOSED)).toList());
        when(synchronization.findBetween(start,end)).thenReturn(markers);
    }
    void result(YearMonth start,List<UnresolvedAdditive> unresolved,int accumulatedUnresolved) {
        var value = new MonthlyIncentives(month,start,
                List.of(new VendorIncentive("TEST",null,List.of(),unresolved,BigDecimal.ZERO,BigDecimal.TEN,accumulatedUnresolved)));
        when(calculation.calculateVendorThrough(month,"TEST",end)).thenReturn(value);
        when(calculation.calculateVendorThrough(eq(month),eq("TEST"),eq(end),anySet())).thenReturn(value);
    }
    @Test void processedZeroIsAvailableButAbsentOrPendingSyncNeverBecomesZero() {
        coverage(from,List.of(marker(from,SyncStatus.PROCESSED),marker(end,SyncStatus.PROCESSED)));
        result(month,List.of(),0);
        var available=service(month).read(month,"TEST");
        assertThat(available.state()).isEqualTo("AVAILABLE");
        assertThat(available.monthTotal()).isEqualByComparingTo("0");
        assertThat(available.asOf()).isEqualTo(end);
        verify(calculation).calculateVendorThrough(month,"TEST",end);
        clearInvocations(calculation);
        for(var markers:List.of(List.of(marker(from,SyncStatus.PROCESSED)),
                List.of(marker(from,SyncStatus.PROCESSED),marker(end,SyncStatus.PENDING)))) {
            coverage(from,markers);
            var missing=service(month).read(month,"TEST");
            assertThat(missing.state()).isEqualTo("PARTIAL");
            assertThat(missing.monthTotal()).isZero();
            assertThat(missing.accumulatedState()).isEqualTo("PARTIAL");
        }
        verify(calculation, times(2)).calculateVendorThrough(month, "TEST", end, Set.of(from));
    }
    @Test void missingEarlierSynchronizationLabelsTheAccumulatedAmountPartial() {
        var start=month.minusMonths(1);
        coverage(start.atDay(1),List.of(marker(from,SyncStatus.PROCESSED),marker(end,SyncStatus.PROCESSED)));
        result(start,List.of(),0);
        var value=service(start).read(month,"TEST");
        assertThat(value.state()).isEqualTo("AVAILABLE");
        assertThat(value.monthTotal()).isEqualByComparingTo("0");
        assertThat(value.accumulatedReason()).isEqualTo("INCOMPLETE_SYNC");
        assertThat(value.accumulatedState()).isEqualTo("PARTIAL");
        assertThat(value.accumulatedTotal()).isEqualByComparingTo("10");
    }
    @Test void unresolvedRulesAreNotCertifiedAsZeroIncentives() {
        coverage(from,List.of(marker(from,SyncStatus.PROCESSED),marker(end,SyncStatus.PROCESSED)));
        result(month,List.of(new UnresolvedAdditive("TEST","TEST",1,UnresolvedReason.NO_RULE_IN_FORCE)),1);
        var value=service(month).read(month,"TEST");
        assertThat(value.reason()).isEqualTo("UNRESOLVED_RULES");
        assertThat(value.monthTotal()).isNull();
        assertThat(value.accumulatedTotal()).isNull();
    }
    @Test void certifiedCutoffIsPassedToExistingSalesRepositoryWithoutReadingFutureDays() {
        var sales=mock(com.edu.unicauca.gasstation.backend.incentives.domain.repositories.AdditiveSaleRepository.class);
        var rules=mock(com.edu.unicauca.gasstation.backend.incentives.domain.repositories.IncentiveRuleRepository.class);
        var catalog=mock(com.edu.unicauca.gasstation.backend.incentives.domain.ports.AdditiveCatalogPort.class);
        var calculator=mock(UnitValueCalculator.class);
        when(sales.findBetweenForVendor(from,end,"TEST")).thenReturn(List.of());
        when(rules.findByProductIds(Set.of())).thenReturn(List.of());
        var actual=new IncentiveCalculationService(sales,rules,catalog,calculator,new AccumulationStart(month),clock);
        assertThat(actual.calculateVendorThrough(month,"TEST",end).vendors().getFirst().monthTotal()).isZero();
        verify(sales).findBetweenForVendor(from,end,"TEST");
        verifyNoMoreInteractions(sales);
    }
    @Test void noJournalAndOpenJournalRemainUnavailableEvenWithProcessedMarkers() {
        coverage(from,List.of(marker(from,SyncStatus.PROCESSED),marker(end,SyncStatus.PROCESSED)));
        when(journals.read(from,end)).thenReturn(List.of(new JournalStateQuery.Day(from,JournalStateQuery.State.OPEN)));
        var value=service(month).read(month,"TEST");
        assertThat(value.coverage()).extracting(day->day.state()).containsExactly("OPEN_JOURNAL","ABSENT_JOURNAL");
        assertThat(value.monthTotal()).isNull();
        verifyNoInteractions(calculation);
    }
}
