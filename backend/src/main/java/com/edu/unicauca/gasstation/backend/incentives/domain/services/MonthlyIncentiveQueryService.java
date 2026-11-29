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
        Objects.requireNonNull(month);
        if(document==null||document.isBlank()) throw new IllegalArgumentException("Vendor document required");
        var today=LocalDate.now(clock.withZone(ZoneId.of("America/Bogota")));
        if(month.isBefore(accumulation.month())||month.isAfter(YearMonth.from(today)))
            throw new IllegalArgumentException("Month outside configured incentive period");
        String vendor=document.strip();
        var end=month.atEndOfMonth().isAfter(today)?today:month.atEndOfMonth();
        var start=accumulation.month().atDay(1);
        var states=journals.read(start,end).stream().collect(Collectors.toMap(JournalStateQuery.Day::date,Function.identity()));
        var sync=synchronization.findBetween(start,end).stream().collect(Collectors.toMap(JournalSync::journalDate,Function.identity()));
        if(states.keySet().stream().anyMatch(date->date.isBefore(start)||date.isAfter(end))
                ||sync.keySet().stream().anyMatch(date->date.isBefore(start)||date.isAfter(end)))
            throw new IllegalStateException("Incentive coverage scope mismatch");
        var coverage=start.datesUntil(end.plusDays(1)).map(date->{
            var journal=states.get(date);var marker=sync.get(date);
            String state=journal==null?"ABSENT_JOURNAL":journal.state()!=JournalStateQuery.State.CLOSED?"OPEN_JOURNAL"
                    :marker==null?"ABSENT_SYNC":marker.status()!=SyncStatus.PROCESSED?"PENDING_SYNC"
                    :marker.journalId()==null||marker.consecutive()==null||marker.closedAt()==null
                        ||marker.processedAt()==null?"INVALID_SYNC":"PROCESSED";
            return new Day(date,state);
        }).toList();
        var monthly=coverage.stream().filter(day->!day.date().isBefore(month.atDay(1))).toList();
        boolean monthComplete=monthly.stream().allMatch(day->day.state().equals("PROCESSED"));
        boolean accumulatedComplete=coverage.stream().allMatch(day->day.state().equals("PROCESSED"));
        if(!monthComplete) return new Result(month,vendor,today,"COP","UNAVAILABLE","INCOMPLETE_SYNC",null,
                "UNAVAILABLE","INCOMPLETE_SYNC",null,accumulation.month(),coverage,"RECORDED_ADDITIVE_UNITS_AND_EFFECTIVE_DATED_RULES");
        var result=calculation.calculateVendorThrough(month,vendor,end);
        if(!result.month().equals(month)||!result.accumulatedFrom().equals(accumulation.month())||result.vendors().size()!=1
                ||!vendor.equals(result.vendors().getFirst().vendorDocument()))
            throw new IllegalStateException("Incentive calculation scope mismatch");
        var value=result.vendors().getFirst();
        boolean monthRules=value.unresolved().isEmpty();
        boolean accumulatedRules=value.accumulatedUnresolvedUnits()==0;
        return new Result(month,vendor,today,"COP",monthRules?"AVAILABLE":"UNAVAILABLE",monthRules?null:"UNRESOLVED_RULES",
                monthRules?value.monthTotal():null,
                accumulatedComplete&&accumulatedRules?"AVAILABLE":"UNAVAILABLE",
                !accumulatedComplete?"INCOMPLETE_SYNC":!accumulatedRules?"UNRESOLVED_RULES":null,
                accumulatedComplete&&accumulatedRules?value.accumulatedTotal():null,
                accumulation.month(),coverage,"RECORDED_ADDITIVE_UNITS_AND_EFFECTIVE_DATED_RULES");
    }
}
