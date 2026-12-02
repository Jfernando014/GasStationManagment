package com.edu.unicauca.gasstation.backend.incentives.domain.services;

import com.edu.unicauca.gasstation.backend.incentives.MonthlyIncentiveQuery;
import com.edu.unicauca.gasstation.backend.incentives.domain.models.*;
import com.edu.unicauca.gasstation.backend.incentives.domain.repositories.JournalSyncRepository;
import com.edu.unicauca.gasstation.backend.sales.JournalStateQuery;
import java.time.*;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service @RequiredArgsConstructor
@Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
public class MonthlyIncentiveQueryService implements MonthlyIncentiveQuery {
    private final IncentiveCalculationService calculation;
    private final JournalSyncRepository synchronization;
    private final JournalStateQuery journals;
    private final AccumulationStart accumulation;
    private final Clock clock;
    @Override public Result read(YearMonth month,String document) {
        return read(month, document, null);
    }
    @Override public Result read(YearMonth month, String document, LocalDate date) {
        Objects.requireNonNull(month);
        if(document==null||document.isBlank()) throw new IllegalArgumentException("Vendor document required");
        var today=LocalDate.now(clock.withZone(ZoneId.of("America/Bogota")));
        if(month.isBefore(accumulation.month())||month.isAfter(YearMonth.from(today)))
            throw new IllegalArgumentException("Month outside configured incentive period");
        String vendor=document.strip();
        var end=month.atEndOfMonth().isAfter(today)?today:month.atEndOfMonth();
        if (date != null && (!YearMonth.from(date).equals(month) || date.isAfter(end)))
            throw new IllegalArgumentException("Day outside requested incentive period");
        var start=accumulation.month().atDay(1);
        var states=journals.read(start,end).stream().collect(Collectors.toMap(JournalStateQuery.Day::date,Function.identity()));
        var sync=synchronization.findBetween(start,end).stream().collect(Collectors.toMap(JournalSync::journalDate,Function.identity()));
        if(states.keySet().stream().anyMatch(day->day.isBefore(start)||day.isAfter(end))
                ||sync.keySet().stream().anyMatch(day->day.isBefore(start)||day.isAfter(end)))
            throw new IllegalStateException("Incentive coverage scope mismatch");
        var coverage=start.datesUntil(end.plusDays(1)).map(day->{
            var journal=states.get(day);var marker=sync.get(day);
            String state=journal==null?"ABSENT_JOURNAL":journal.state()!=JournalStateQuery.State.CLOSED?"OPEN_JOURNAL"
                    :marker==null?"ABSENT_SYNC":marker.status()!=SyncStatus.PROCESSED?"PENDING_SYNC"
                    :marker.journalId()==null||marker.consecutive()==null||marker.closedAt()==null
                        ||marker.processedAt()==null?"INVALID_SYNC":"PROCESSED";
            return new Day(day,state);
        }).toList();
        var confirmed = coverage.stream().filter(day -> day.state().equals("PROCESSED")).map(Day::date).collect(Collectors.toSet());
        long monthlyCount = confirmed.stream().filter(day -> YearMonth.from(day).equals(month)).count();
        boolean monthComplete = monthlyCount == java.time.temporal.ChronoUnit.DAYS.between(month.atDay(1), end) + 1;
        boolean accumulatedComplete = confirmed.size() == coverage.size();
        String source = "RECORDED_ADDITIVE_UNITS_AND_EFFECTIVE_DATED_RULES";
        if (confirmed.isEmpty()) return new Result(month,vendor,today,"COP","UNAVAILABLE","INCOMPLETE_SYNC",null,
                "UNAVAILABLE","INCOMPLETE_SYNC",null,accumulation.month(),coverage,source,
                date == null ? null : new Daily(date, "UNAVAILABLE", "INCOMPLETE_SYNC", null));
        var result = accumulatedComplete ? calculation.calculateVendorThrough(month,vendor,end)
                : calculation.calculateVendorThrough(month,vendor,end,confirmed);
        if(!result.month().equals(month)||!result.accumulatedFrom().equals(accumulation.month())||result.vendors().size()!=1
                ||!vendor.equals(result.vendors().getFirst().vendorDocument()))
            throw new IllegalStateException("Incentive calculation scope mismatch");
        var value=result.vendors().getFirst();
        boolean monthRules=value.unresolved().isEmpty();
        boolean accumulatedRules=value.accumulatedUnresolvedUnits()==0;
        Daily daily = null;
        if (date != null) {
            if (!confirmed.contains(date)) daily = new Daily(date, "UNAVAILABLE", "INCOMPLETE_SYNC", null);
            else {
                var day = calculation.calculateVendorThrough(month, vendor, date, Set.of(date)).vendors().getFirst();
                daily = day.unresolved().isEmpty() ? new Daily(date, "AVAILABLE", null, day.monthTotal())
                        : new Daily(date, "UNAVAILABLE", "UNRESOLVED_RULES", null);
            }
        }
        return new Result(month, vendor, today, "COP",
                !monthRules || monthlyCount == 0 ? "UNAVAILABLE" : monthComplete ? "AVAILABLE" : "PARTIAL",
                !monthRules ? "UNRESOLVED_RULES" : monthComplete ? null : "INCOMPLETE_SYNC",
                monthRules && monthlyCount > 0 ? value.monthTotal() : null,
                !accumulatedRules ? "UNAVAILABLE" : accumulatedComplete ? "AVAILABLE" : "PARTIAL",
                !accumulatedRules ? "UNRESOLVED_RULES" : accumulatedComplete ? null : "INCOMPLETE_SYNC",
                accumulatedRules ? value.accumulatedTotal() : null, accumulation.month(), coverage, source, daily);
    }
}
