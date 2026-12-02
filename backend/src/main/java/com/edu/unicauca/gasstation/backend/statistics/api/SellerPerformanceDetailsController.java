package com.edu.unicauca.gasstation.backend.statistics.api;

import com.edu.unicauca.gasstation.backend.statistics.application.ScopedSellerComplianceService;
import com.edu.unicauca.gasstation.backend.statistics.domain.calculation.SellerPerformance.*;
import com.edu.unicauca.gasstation.backend.statistics.domain.models.ShiftSaleHistory.EffectiveRole;
import com.edu.unicauca.gasstation.backend.statistics.exception.SellerPerformanceSourceException;
import com.edu.unicauca.gasstation.backend.incentives.MonthlyIncentiveQuery;
import java.time.*;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController @RequiredArgsConstructor
@RequestMapping("/api/v1/statistics/seller-performance")
public class SellerPerformanceDetailsController {
    private final ScopedSellerComplianceService compliance;
    private final ObjectProvider<MonthlyIncentiveQuery> incentives;
    @GetMapping("/compliance")
    public ScopedSellerComplianceService.Result compliance(
            @RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam Measure measure,@RequestParam(required=false) UUID workerId,
            @RequestParam(required=false) String workedCode,@RequestParam(required=false) EffectiveRole effectiveRole,
            @RequestParam(defaultValue="2") int outputScale,Authentication authentication) {
        SellerPerformanceController.requireAdmin(authentication);
        return compliance.read(new Window(from,to),measure,workerId,workedCode,effectiveRole,outputScale);
    }
    @GetMapping("/incentives")
    public MonthlyIncentiveQuery.Result incentives(
            @RequestParam @DateTimeFormat(pattern="yyyy-MM") YearMonth month,
            @RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam String vendorDocument,Authentication authentication) {
        SellerPerformanceController.requireAdmin(authentication);
        var source=incentives.getIfAvailable();
        if(source==null) throw new SellerPerformanceSourceException(new IllegalStateException("Incentive source unavailable"));
        try { return date == null ? source.read(month,vendorDocument) : source.read(month,vendorDocument,date); }
        catch(IllegalArgumentException invalid) { throw invalid; }
        catch(RuntimeException failure) { throw new SellerPerformanceSourceException(failure); }
    }
}
