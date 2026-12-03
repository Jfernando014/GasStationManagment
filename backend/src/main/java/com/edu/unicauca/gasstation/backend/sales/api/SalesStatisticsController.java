package com.edu.unicauca.gasstation.backend.sales.api;

import com.edu.unicauca.gasstation.backend.sales.api.dto.*;
import com.edu.unicauca.gasstation.backend.sales.domain.calculation.SalesJourneyStatistics;
import com.edu.unicauca.gasstation.backend.sales.domain.calculation.SalesJourneyStatistics.Scenario;
import com.edu.unicauca.gasstation.backend.sales.domain.models.SalesTargetCategory;
import com.edu.unicauca.gasstation.backend.sales.application.HistoricalSalesAnalysisService;
import java.time.LocalDate;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/sales")
@RequiredArgsConstructor
public class SalesStatisticsController {
    private final SalesJourneyStatistics statistics = new SalesJourneyStatistics();
    private final HistoricalSalesAnalysisService history;

    @GetMapping("/averages")
    public HistoricalSalesAnalysisService.Report historicalAverages(
            @RequestParam LocalDate from, @RequestParam LocalDate to,
            @RequestParam SalesTargetCategory category,
            @RequestParam(defaultValue = "2") int outputScale, Authentication authentication) {
        SalesAdminAuthorization.requireAdmin(authentication);
        return history.read(from, to, category, outputScale, null, null);
    }

    @GetMapping("/historical-day-averages")
    public HistoricalSalesAnalysisService.Baseline historicalBaseline(
            @RequestParam LocalDate from, @RequestParam LocalDate to,
            @RequestParam SalesTargetCategory category,
            @RequestParam(defaultValue = "2") int outputScale, Authentication authentication) {
        SalesAdminAuthorization.requireAdmin(authentication);
        return history.baseline(from, to, category, outputScale);
    }

    public record HistoricalComparison(@NotNull LocalDate from, @NotNull LocalDate to,
            @NotNull SalesTargetCategory category, int outputScale, @NotNull @Valid Scenario first, @NotNull @Valid Scenario second) { }

    @PostMapping("/scenarios/compare")
    public HistoricalSalesAnalysisService.Report historicalCompare(
            @Valid @RequestBody HistoricalComparison request, Authentication authentication) {
        SalesAdminAuthorization.requireAdmin(authentication);
        return history.read(request.from(), request.to(), request.category(), request.outputScale(), request.first(), request.second());
    }

    @PostMapping("/averages/explicit")
    @Operation(summary = "Calculate day/night averages from explicit observations", description = "ADMIN only. Uses client data, not server sales history. DAY=diurna, NIGHT=nocturna. Empty observations produce unavailable averages.")
    public SalesStatisticsResponse averages(@Valid @RequestBody ExplicitSalesStatisticsRequest request, Authentication authentication) {
        SalesAdminAuthorization.requireAdmin(authentication);
        return SalesStatisticsResponse.from(statistics.averages(request.from(), request.to(), request.category(), request.toDomain()), request.outputScale());
    }

    @PostMapping("/scenarios/compare/explicit")
    @Operation(summary = "Compare two weekday/journey scenarios from explicit observations", description = "ADMIN only. Returns labelled chart data, not a graph or a server-history query.")
    public SalesStatisticsResponse compare(@Valid @RequestBody CompareSalesScenariosRequest request, Authentication authentication) {
        SalesAdminAuthorization.requireAdmin(authentication);
        var sales = request.sales();
        return SalesStatisticsResponse.from(statistics.compare(sales.from(), sales.to(), sales.category(),
                request.first().toDomain(), request.second().toDomain(), sales.toDomain()), sales.outputScale());
    }
}
