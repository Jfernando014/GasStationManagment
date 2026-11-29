package com.edu.unicauca.gasstation.backend.sales.application;

import com.edu.unicauca.gasstation.backend.sales.ConfirmedSalesQuery;
import com.edu.unicauca.gasstation.backend.sales.api.dto.SalesStatisticsResponse;
import com.edu.unicauca.gasstation.backend.sales.domain.calculation.HistoricalDayAverages;
import com.edu.unicauca.gasstation.backend.sales.domain.calculation.SalesJourneyStatistics;
import com.edu.unicauca.gasstation.backend.sales.domain.calculation.SalesJourneyStatistics.*;
import com.edu.unicauca.gasstation.backend.sales.domain.calculation.StatisticsPeriod;
import com.edu.unicauca.gasstation.backend.sales.domain.models.SalesTargetCategory;
import com.edu.unicauca.gasstation.backend.sales.domain.repositories.SalesHistoryReadPort;
import com.edu.unicauca.gasstation.backend.sales.api.dto.StatisticsChartResponse;
import com.edu.unicauca.gasstation.backend.sales.api.dto.StatisticsChartResponse.*;
import com.edu.unicauca.gasstation.backend.sales.exception.StatisticsSourceException;
import com.edu.unicauca.gasstation.backend.sales.domain.calculation.StatisticsSeries;
import java.util.Map;
import java.util.Objects;
import com.edu.unicauca.gasstation.backend.shifts.catalog.WorkedShiftPeriod;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import org.springframework.stereotype.Service;

/** Calendar-complete confirmed sales. Classifies stored worked codes through the historical public contract, never the current catalog. */
@Service
public class HistoricalSalesAnalysisService {
    private final ConfirmedSalesQuery history;
    public HistoricalSalesAnalysisService(ConfirmedSalesQuery history) { this.history = history; }
    public record Observation(LocalDate date, Journey journey, BigDecimal value) { }
    public record Report(String availability, String reason, List<ConfirmedSalesQuery.Coverage> coverage,
                         SalesStatisticsResponse analysis, List<Observation> observations) { }
    public record WeekdayAverage(DayOfWeek dayOfWeek, BigDecimal average, SalesStatisticsResponse.Fraction exactAverage) { }
    public record Baseline(String availability, String reason, List<ConfirmedSalesQuery.Coverage> coverage,
                           String unit, String denominatorPolicy, List<WeekdayAverage> weekdays) { }

    public Report read(LocalDate from, LocalDate to, SalesTargetCategory category, int scale, Scenario first, Scenario second) {
        StatisticsPeriod.validate(from, to, scale);
        Objects.requireNonNull(category, "category");
        var range = readRange(from, to);
        if ((first == null) != (second == null)) throw new IllegalArgumentException("Both scenarios are required");
        if (!range.complete()) return new Report("UNAVAILABLE", coverageReason(range), range.coverage(), null, List.of());
        if (hasAdjustments(range, category)) return new Report("UNAVAILABLE", "ADJUSTMENT_POLICY_REQUIRED", range.coverage(), null, List.of());
        record Key(LocalDate date, Journey journey) implements Comparable<Key> {
            @Override public int compareTo(Key other) { int cmp = date.compareTo(other.date); return cmp == 0 ? journey.compareTo(other.journey) : cmp; }
        }
        var totals = new TreeMap<Key, BigDecimal>();
        for (var sale : range.sales()) {
            var period = WorkedShiftPeriod.of(sale.workedCode());
            if (period.isEmpty())
                return new Report("UNAVAILABLE", "WORKED_SHIFT_CLASSIFICATION_MISSING", range.coverage(), null, List.of());
            totals.merge(new Key(sale.date(), Journey.valueOf(period.orElseThrow())),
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
        Objects.requireNonNull(category, "category");
        var range = readRange(from, to);
        String unit = category == SalesTargetCategory.BASKET ? "COP" : "GALLONS";
        if (!range.complete()) return new Baseline("UNAVAILABLE", coverageReason(range), range.coverage(), unit,
                "RECORDED_NONZERO_STATION_DAYS", List.of());
        if (hasAdjustments(range, category)) return new Baseline("UNAVAILABLE", "ADJUSTMENT_POLICY_REQUIRED", range.coverage(), unit,
                "RECORDED_NONZERO_STATION_DAYS", List.of());
        // Reuse the same certified read for coverage and totals; do not ask a second source for another snapshot.
        SalesHistoryReadPort snapshot = (start, end, metric) -> dailyTotals(range, category).entrySet().stream()
                .map(row -> new SalesHistoryReadPort.DailySale(row.getKey(), row.getValue())).toList();
        var averages = new HistoricalDayAverages(snapshot).read(from, to, category);
        var rows = new ArrayList<WeekdayAverage>();
        for (var day : DayOfWeek.values()) {
            var average = averages.get(day);
            rows.add(new WeekdayAverage(day, average.map(value -> new BigDecimal(value.numerator()).divide(new BigDecimal(value.denominator()), scale, RoundingMode.HALF_EVEN)).orElse(null),
                    average.map(value -> new SalesStatisticsResponse.Fraction(value.numerator().toString(), value.denominator().toString())).orElse(null)));
        }
        boolean available = rows.stream().anyMatch(row -> row.average() != null);
        return new Baseline(available ? "AVAILABLE" : "NO_DATA", available ? null : "NO_NONZERO_STATION_DAYS",
                range.coverage(), unit, "RECORDED_NONZERO_STATION_DAYS", rows);
    }

    /** Real chart series. Missing dates/turns are never padded; only certified empty station days are zero. */
    public StatisticsChartResponse trends(LocalDate from, LocalDate to, SalesTargetCategory category,
                                           StatisticsPeriod period, int scale) {
        StatisticsPeriod.validate(from, to, scale);
        Objects.requireNonNull(category, "category"); Objects.requireNonNull(period, "period");
        var range = readRange(from, to);
        if (!range.complete()) return StatisticsChartResponse.of(Source.REAL_HISTORICAL_SALES, Availability.UNAVAILABLE,
                coverageReason(range), from, to, scale, List.of());
        if (hasAdjustments(range, category)) return StatisticsChartResponse.of(Source.REAL_HISTORICAL_SALES,
                Availability.UNAVAILABLE, "ADJUSTMENT_POLICY_REQUIRED", from, to, scale, List.of());
        var series = new ArrayList<Series>();
        var unit = category == SalesTargetCategory.BASKET ? Unit.COP : Unit.GALLONS;
        var daily = dailyTotals(range, category);
        appendSeries(series, "station", "Estación / días confirmados", daily, period, unit, scale);
        var journeys = new TreeMap<String, TreeMap<LocalDate, BigDecimal>>();
        var codes = new TreeMap<String, TreeMap<LocalDate, BigDecimal>>();
        for (var sale : range.sales()) {
            var journey = WorkedShiftPeriod.of(sale.workedCode());
            if (journey.isEmpty()) return StatisticsChartResponse.of(Source.REAL_HISTORICAL_SALES,
                    Availability.UNAVAILABLE, "WORKED_SHIFT_CLASSIFICATION_MISSING", from, to, scale, List.of());
            journeys.computeIfAbsent(journey.get(), ignored -> new TreeMap<>()).merge(sale.date(), value(sale, category), BigDecimal::add);
            codes.computeIfAbsent(sale.workedCode(), ignored -> new TreeMap<>()).merge(sale.date(), value(sale, category), BigDecimal::add);
        }
        journeys.forEach((key, totals) -> appendSeries(series, "journey/" + key, key, totals, period, unit, scale));
        codes.forEach((key, totals) -> appendSeries(series, "worked-code/" + key, "Turno " + key, totals, period, unit, scale));
        var weekdays = new ArrayList<Point>();
        for (var day : DayOfWeek.values()) {
            var values = daily.entrySet().stream().filter(row -> row.getKey().getDayOfWeek() == day).map(Map.Entry::getValue).toList();
            weekdays.add(new Point(day.name(), null, values.isEmpty() ? null : values.stream().reduce(BigDecimal.ZERO, BigDecimal::add)
                    .divide(BigDecimal.valueOf(values.size()), scale, RoundingMode.HALF_EVEN), values.size(), null, null));
        }
        series.add(new Series("station/weekday-average", "Promedio por día de semana / incluye ceros registrados", ChartType.BAR,
                Metric.AVERAGE_PER_DAY_OBSERVATION, unit, null, null, weekdays));
        return StatisticsChartResponse.of(Source.REAL_HISTORICAL_SALES, Availability.AVAILABLE, null, from, to, scale, series);
    }

    private static void appendSeries(List<Series> result, String id, String label, Map<LocalDate, BigDecimal> totals,
                                     StatisticsPeriod period, Unit unit, int scale) {
        var buckets = StatisticsSeries.aggregate(totals.entrySet().stream().map(row -> new StatisticsSeries.Value(row.getKey(), row.getValue())).toList(), period, scale);
        if (buckets.isEmpty()) return;
        result.add(new Series(id + "/total", label, ChartType.LINE, Metric.OBSERVED_TOTAL, unit, null, null,
                buckets.stream().map(row -> new Point(row.start().toString(), row.start(), row.total(), row.observations(), row.change(), row.changePercent())).toList()));
        result.add(new Series(id + "/average", label + " / promedio diario observado", ChartType.LINE, Metric.AVERAGE_PER_DAY_OBSERVATION, unit, null, null,
                buckets.stream().map(row -> new Point(row.start().toString(), row.start(), row.average(), row.observations(), null, null)).toList()));
    }

    private ConfirmedSalesQuery.Range readRange(LocalDate from, LocalDate to) {
        try { return Objects.requireNonNull(history.read(from, to), "Confirmed history response").validateFor(from, to); }
        catch (RuntimeException failure) { throw new StatisticsSourceException("Invalid confirmed history source", failure); }
    }
    private static BigDecimal value(ConfirmedSalesQuery.SellerShift sale, SalesTargetCategory category) {
        return category == SalesTargetCategory.BASKET ? sale.basketCop() : sale.fuelGallons();
    }
    private static boolean hasAdjustments(ConfirmedSalesQuery.Range range, SalesTargetCategory category) {
        return range.sales().stream().anyMatch(sale -> value(sale, category).signum() < 0);
    }
    private static TreeMap<LocalDate, BigDecimal> dailyTotals(ConfirmedSalesQuery.Range range, SalesTargetCategory category) {
        var totals = new TreeMap<LocalDate, BigDecimal>();
        range.coverage().forEach(day -> totals.put(day.date(), BigDecimal.ZERO));
        range.sales().forEach(sale -> totals.merge(sale.date(), value(sale, category), BigDecimal::add));
        return totals;
    }

    private static String coverageReason(ConfirmedSalesQuery.Range range) {
        return range.coverage().stream().allMatch(row -> row.status().equals("ABSENT")) ? "NO_CONFIRMED_HISTORY" : "INCOMPLETE_HISTORY";
    }
}
