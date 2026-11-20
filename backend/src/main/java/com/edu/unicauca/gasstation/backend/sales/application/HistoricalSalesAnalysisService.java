package com.edu.unicauca.gasstation.backend.sales.application;

import com.edu.unicauca.gasstation.backend.sales.ConfirmedSalesQuery;
import com.edu.unicauca.gasstation.backend.sales.api.dto.SalesStatisticsResponse;
import com.edu.unicauca.gasstation.backend.sales.domain.calculation.HistoricalDayAverages;
import com.edu.unicauca.gasstation.backend.sales.domain.calculation.SalesJourneyStatistics;
import com.edu.unicauca.gasstation.backend.sales.domain.calculation.SalesJourneyStatistics.*;
import com.edu.unicauca.gasstation.backend.sales.domain.calculation.StatisticsPeriod;
import com.edu.unicauca.gasstation.backend.sales.domain.models.SalesTargetCategory;
import com.edu.unicauca.gasstation.backend.sales.domain.repositories.SalesHistoryReadPort;
import com.edu.unicauca.gasstation.backend.shifts.catalog.ShiftExternalService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

/** Calendar-complete confirmed sales. Classifies exact worked codes through the public catalog, never by name/hour guesses. */
@Service
public class HistoricalSalesAnalysisService {
    private final ConfirmedSalesQuery history;
    private final SalesHistoryReadPort daily;
    private final ShiftExternalService shifts;
    public HistoricalSalesAnalysisService(ConfirmedSalesQuery history, SalesHistoryReadPort daily, ShiftExternalService shifts) {
        this.history = history; this.daily = daily; this.shifts = shifts;
    }
    public record Observation(LocalDate date, Journey journey, BigDecimal value) { }
    public record Report(String availability, String reason, List<ConfirmedSalesQuery.Coverage> coverage,
                         SalesStatisticsResponse analysis, List<Observation> observations) { }
    public record WeekdayAverage(DayOfWeek dayOfWeek, BigDecimal average, SalesStatisticsResponse.Fraction exactAverage) { }
    public record Baseline(String availability, String reason, List<ConfirmedSalesQuery.Coverage> coverage,
                           String unit, String denominatorPolicy, List<WeekdayAverage> weekdays) { }

    public Report read(LocalDate from, LocalDate to, SalesTargetCategory category, int scale, Scenario first, Scenario second) {
        StatisticsPeriod.validate(from, to, scale);
        var range = history.read(from, to);
        if (!range.complete()) return new Report("UNAVAILABLE", coverageReason(range), range.coverage(), null, List.of());
        var catalog = shifts.getActiveCatalog().stream().collect(Collectors.toMap(row -> row.code(), Function.identity()));
        record Key(LocalDate date, Journey journey) implements Comparable<Key> {
            @Override public int compareTo(Key other) { int cmp = date.compareTo(other.date); return cmp == 0 ? journey.compareTo(other.journey) : cmp; }
        }
        var totals = new TreeMap<Key, BigDecimal>();
        for (var sale : range.sales()) {
            var code = catalog.get(sale.workedCode());
            if (code == null || !("DAY".equals(code.period()) || "NIGHT".equals(code.period())))
                return new Report("UNAVAILABLE", "WORKED_SHIFT_CLASSIFICATION_MISSING", range.coverage(), null, List.of());
            totals.merge(new Key(sale.date(), Journey.valueOf(code.period())),
                    category == SalesTargetCategory.BASKET ? sale.basketCop() : sale.fuelGallons(), BigDecimal::add);
        }
        var observations = totals.entrySet().stream().map(row -> new JourneySale(row.getKey().date(), row.getKey().journey(), row.getValue())).toList();
        var math = new SalesJourneyStatistics();
        var calculated = first == null ? SalesStatisticsResponse.from(math.averages(from, to, category, observations), scale)
                : SalesStatisticsResponse.from(math.compare(from, to, category, first, second, observations), scale);
        var response = new SalesStatisticsResponse(calculated.from(), calculated.to(), calculated.category(), calculated.unit(),
                "REAL_HISTORICAL_SALES", scale, calculated.roundingMode(), calculated.series());
        return new Report(observations.isEmpty() ? "NO_DATA" : "AVAILABLE", observations.isEmpty() ? "NO_RECORDED_SELLER_SHIFTS" : null,
                range.coverage(), response, observations.stream().map(row -> new Observation(row.date(), row.journey(), row.value())).toList());
    }

    public Baseline baseline(LocalDate from, LocalDate to, SalesTargetCategory category, int scale) {
        StatisticsPeriod.validate(from, to, scale);
        var range = history.read(from, to);
        String unit = category == SalesTargetCategory.BASKET ? "COP" : "GALLONS";
        if (!range.complete()) return new Baseline("UNAVAILABLE", coverageReason(range), range.coverage(), unit,
                "RECORDED_NONZERO_STATION_DAYS", List.of());
        var averages = new HistoricalDayAverages(daily).read(from, to, category);
        var rows = new ArrayList<WeekdayAverage>();
        for (var day : DayOfWeek.values()) {
            var average = averages.get(day);
            rows.add(new WeekdayAverage(day, average.map(value -> new BigDecimal(value.numerator()).divide(new BigDecimal(value.denominator()), scale, RoundingMode.HALF_EVEN)).orElse(null),
                    average.map(value -> new SalesStatisticsResponse.Fraction(value.numerator().toString(), value.denominator().toString())).orElse(null)));
        }
        return new Baseline(rows.stream().anyMatch(row -> row.average() != null) ? "AVAILABLE" : "NO_DATA", null,
                range.coverage(), unit, "RECORDED_NONZERO_STATION_DAYS", rows);
    }
    private static String coverageReason(ConfirmedSalesQuery.Range range) {
        return range.coverage().stream().allMatch(row -> row.status().equals("ABSENT")) ? "NO_CONFIRMED_HISTORY" : "INCOMPLETE_HISTORY";
    }
}
