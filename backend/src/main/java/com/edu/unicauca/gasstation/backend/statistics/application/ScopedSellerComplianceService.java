package com.edu.unicauca.gasstation.backend.statistics.application;

import com.edu.unicauca.gasstation.backend.sales.IndividualTargetApprovalPort;
import com.edu.unicauca.gasstation.backend.sales.IndividualTargetQuery;
import com.edu.unicauca.gasstation.backend.statistics.domain.calculation.SellerPerformance.*;
import com.edu.unicauca.gasstation.backend.statistics.domain.calculation.SellerPerformanceCalculator;
import com.edu.unicauca.gasstation.backend.statistics.domain.models.ShiftSaleHistory.EffectiveRole;
import com.edu.unicauca.gasstation.backend.statistics.domain.repositories.ShiftSaleHistoryRepository;
import com.edu.unicauca.gasstation.backend.statistics.exception.SellerPerformanceSourceException;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
@Transactional(readOnly=true, isolation=Isolation.REPEATABLE_READ)
public class ScopedSellerComplianceService {
    private final ShiftSaleHistoryRepository history;
    private final ObjectProvider<IndividualTargetApprovalPort> approvals;
    private final Clock clock;
    private final IndividualTargetQuery configured;
    @org.springframework.beans.factory.annotation.Autowired
    public ScopedSellerComplianceService(ShiftSaleHistoryRepository history,
            ObjectProvider<IndividualTargetApprovalPort> approvals, Optional<Clock> clock, IndividualTargetQuery configured) {
        this.history=history; this.approvals=approvals; this.configured=configured;
        this.clock=clock.orElseGet(()->Clock.systemUTC()).withZone(ZoneId.of("America/Bogota"));
    }
    public ScopedSellerComplianceService(ShiftSaleHistoryRepository history,
            ObjectProvider<IndividualTargetApprovalPort> approvals, Optional<Clock> clock) {
        this(history, approvals, clock, (from, to, measure) -> List.of());
    }
    public record Result(UUID workerId, String workedCode, EffectiveRole effectiveRole,
                         String approvedRoleScope, LocalDate asOf, ComplianceReport compliance) { }
    public Result read(Window window, Measure measure, UUID worker, String code, EffectiveRole role, int scale) {
        Objects.requireNonNull(window); Objects.requireNonNull(measure);
        com.edu.unicauca.gasstation.backend.statistics.domain.calculation.SellerPerformance.validateScale(scale);
        if(worker!=null && worker.equals(new UUID(0,0)) || code!=null && (code.isBlank()||code.length()>100))
            throw new IllegalArgumentException("Valid worker and exact worked code required");
        var today=LocalDate.now(clock);
        var coverage=window.from().datesUntil(window.to().plusDays(1))
                .map(date->new Coverage(date,date.isAfter(today)?CoverageStatus.FUTURE:CoverageStatus.ABSENT)).toList();
        // Approvals currently cover every effective role of their exact worker/code/window.
        // A narrower role must never reuse the broader approved denominator.
        if(role!=null) return unavailable(window,measure,worker,code,role,today,List.of(),Reason.APPROVAL_ROLE_SCOPE_MISMATCH);
        if(window.from().isAfter(today)) return unavailable(window,measure,worker,code,role,today,coverage,Reason.FUTURE_PERIOD);
        try {
            var port=approvals.getIfAvailable();
            if(port==null) return unavailable(window,measure,worker,code,role,today,List.of(),Reason.APPROVAL_SOURCE_NOT_CONNECTED);
            var effective=new Window(window.from(),window.to().isAfter(today)?today:window.to());
            var observed=Objects.requireNonNull(history.readRange(effective.from(),effective.to()));
            if(!observed.from().equals(effective.from())||!observed.to().equals(effective.to()))
                throw new IllegalStateException("History scope mismatch");
            var automatic = configured.findIndividualTargets(window.from(), window.to(), IndividualTargetQuery.Measure.valueOf(measure.name()), code);
            var approved=automatic.isEmpty() ? Objects.requireNonNull(port.read(window.from(),window.to(),
                    IndividualTargetApprovalPort.Measure.valueOf(measure.name()),code)) : List.<IndividualTargetApprovalPort.Approval>of();
            var ids=new HashSet<UUID>();
            for(var target:approved) {
                if(!window.from().equals(target.from())||!window.to().equals(target.to())
                        ||!measure.name().equals(target.measure().name())||!measure.unit().equals(target.unit())
                        ||!Objects.equals(code,target.workedCode())||!ids.add(target.workerId()))
                    throw new IllegalStateException("Ambiguous or mismatched approved scope");
            }
            var targets=java.util.stream.Stream.concat(automatic.stream().map(row->new IndividualTarget(row.workerId(),window,measure,row.amount(),row.source())),
                    approved.stream().map(row->new IndividualTarget(row.workerId(),window,measure,row.amount(),row.source())))
                    .filter(row->worker==null||worker.equals(row.workerId())).toList();
            var report=new SellerPerformanceCalculator().complianceForPeriod(observed,measure,targets,scale,window,
                    row->(worker==null||worker.equals(row.workerId()))&&(code==null||code.equals(row.workedCode())));
            var actualCoverage=new ArrayList<>(report.coverage());
            effective.to().plusDays(1).datesUntil(window.to().plusDays(1))
                    .forEach(date->actualCoverage.add(new Coverage(date,CoverageStatus.FUTURE)));
            return new Result(worker,code,role,"ALL_ROLES",today,new ComplianceReport(window,measure,
                    report.availability(),report.reason(),actualCoverage,report.sellers()));
        } catch(RuntimeException failure) { throw new SellerPerformanceSourceException(failure); }
    }
    private Result unavailable(Window window,Measure measure,UUID worker,String code,EffectiveRole role,
            LocalDate today,List<Coverage> coverage,Reason reason) {
        return new Result(worker,code,role,"ALL_ROLES",today,
                new ComplianceReport(window,measure,Availability.UNAVAILABLE,reason,coverage,List.of()));
    }
}
