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
    private final com.edu.unicauca.gasstation.backend.shifts.holidays.HolidayQuery holidays;
    public HistoricalSalesAnalysisService(ConfirmedSalesQuery history) { this(history, null); }
    @org.springframework.beans.factory.annotation.Autowired
    public HistoricalSalesAnalysisService(ConfirmedSalesQuery history, com.edu.unicauca.gasstation.backend.shifts.holidays.HolidayQuery holidays) {
        this.history = history; this.holidays = holidays;
    }
    public record Observation(LocalDate date, Journey journey, BigDecimal value, BigDecimal fuelGallons, BigDecimal basketCop) { }
    public record Report(String availability, String reason, List<ConfirmedSalesQuery.Coverage> coverage,
                         SalesStatisticsResponse analysis, List<Observation> observations,
                         List<ConfirmedSalesQuery.SellerShift> sellers, BigDecimal totalBasket) { }
    public record WeekdayAverage(DayOfWeek dayOfWeek, BigDecimal average, SalesStatisticsResponse.Fraction exactAverage) { }
    public record Baseline(String availability, String reason, List<ConfirmedSalesQuery.Coverage> coverage,
                           String unit, String denominatorPolicy, List<WeekdayAverage> weekdays) { }

    public Report read(LocalDate from, LocalDate to, SalesTargetCategory category, int scale, Scenario first, Scenario second) {
        StatisticsPeriod.validate(from, to, scale);
        Objects.requireNonNull(category, "category");
        var range = readRange(from, to);
        if ((first == null) != (second == null)) throw new IllegalArgumentException("Both scenarios are required");
        if (!range.hasConfirmedDays()) return new Report("UNAVAILABLE", coverageReason(range), range.coverage(), null, List.of(), List.of(), null);
        var totalBasket = range.sales().stream().map(ConfirmedSalesQuery.SellerShift::basketCop).reduce(BigDecimal.ZERO, BigDecimal::add);
        var adjustments = range.sales().stream().filter(sale -> value(sale, category).signum() < 0)
                .map(ConfirmedSalesQuery.SellerShift::date).collect(java.util.stream.Collectors.toSet());
        var unclassified = range.sales().stream().filter(sale -> WorkedShiftPeriod.of(sale.workedCode()).isEmpty())
                .map(ConfirmedSalesQuery.SellerShift::date).collect(java.util.stream.Collectors.toSet());
        String reason = !adjustments.isEmpty() ? "ADJUSTMENT_POLICY_REQUIRED"
                : !unclassified.isEmpty() ? "WORKED_SHIFT_CLASSIFICATION_MISSING" : !range.complete() ? coverageReason(range) : null;
        record Key(LocalDate date, Journey journey) implements Comparable<Key> {
            @Override public int compareTo(Key other) { int cmp = date.compareTo(other.date); return cmp == 0 ? journey.compareTo(other.journey) : cmp; }
        }
        record Amounts(BigDecimal fuel, BigDecimal basket) {
            Amounts add(Amounts other) { return new Amounts(fuel.add(other.fuel), basket.add(other.basket)); }
        }
        var totals = new TreeMap<Key, Amounts>();
        for (var sale : range.sales()) {
            if (adjustments.contains(sale.date()) || unclassified.contains(sale.date())) continue;
            var period = WorkedShiftPeriod.of(sale.workedCode()).orElseThrow();
            totals.merge(new Key(sale.date(), Journey.valueOf(period)), new Amounts(sale.fuelGallons(), sale.basketCop()), Amounts::add);
        }
        var consolidated = totals.entrySet().stream().map(row -> {
            var amounts = row.getValue();
            return new Observation(row.getKey().date(), row.getKey().journey(),
                    category == SalesTargetCategory.BASKET ? amounts.basket() : amounts.fuel(), amounts.fuel(), amounts.basket());
        }).toList();
        if (consolidated.isEmpty() && reason != null)
            return new Report("PARTIAL", reason, range.coverage(), null, List.of(), range.sales(), totalBasket);
        var observations = consolidated.stream().map(row -> new JourneySale(row.date(), row.journey(), row.value())).toList();
        var math = new SalesJourneyStatistics();
        var calculated = first == null ? SalesStatisticsResponse.from(math.averages(from, to, category, observations), scale)
                : SalesStatisticsResponse.from(math.compare(from, to, category, first, second, observations,
                        first.dayType() == DayType.ALL && second.dayType() == DayType.ALL ? java.util.Set.of()
                                : holidayDates(from, to)), scale);
        var response = new SalesStatisticsResponse(calculated.from(), calculated.to(), calculated.category(), calculated.unit(),
                "REAL_HISTORICAL_SALES", scale, calculated.roundingMode(), calculated.series());
        return new Report(reason != null ? "PARTIAL" : observations.isEmpty() ? "NO_DATA" : "AVAILABLE",
                observations.isEmpty() ? "NO_RECORDED_SELLER_SHIFTS" : reason,
                range.coverage(), response, consolidated, range.sales(), totalBasket);
    }

    private java.util.Set<LocalDate> holidayDates(LocalDate from, LocalDate to) {
        if (holidays == null) throw new StatisticsSourceException("No está disponible la clasificación histórica de festivos", new IllegalStateException("HolidayQuery unavailable"));
        var dates = new java.util.HashSet<LocalDate>();
        for (var start = from; !start.isAfter(to); start = start.plusYears(1).withDayOfYear(1)) {
            var end = LocalDate.of(start.getYear(), 12, 31);
            dates.addAll(holidays.getHolidays(start, end.isAfter(to) ? to : end));
        }
        return dates;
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
        if (!range.hasConfirmedDays()) return StatisticsChartResponse.of(Source.REAL_HISTORICAL_SALES, Availability.UNAVAILABLE,
                coverageReason(range), from, to, scale, List.of());
        var adjustments = range.sales().stream().filter(sale -> value(sale, category).signum() < 0)
                .map(ConfirmedSalesQuery.SellerShift::date).collect(java.util.stream.Collectors.toSet());
        var series = new ArrayList<Series>();
        var unit = category == SalesTargetCategory.BASKET ? Unit.COP : Unit.GALLONS;
        var daily = dailyTotals(range, category);
        adjustments.forEach(daily::remove);
        appendSeries(series, "station", "Estación / días confirmados", daily, period, unit, scale);
        var journeys = new TreeMap<String, TreeMap<LocalDate, BigDecimal>>();
        var codes = new TreeMap<String, TreeMap<LocalDate, BigDecimal>>();
        var unclassified = range.sales().stream().filter(sale -> WorkedShiftPeriod.of(sale.workedCode()).isEmpty())
                .map(ConfirmedSalesQuery.SellerShift::date).collect(java.util.stream.Collectors.toSet());
        for (var sale : range.sales()) {
            if (adjustments.contains(sale.date())) continue;
            var journey = WorkedShiftPeriod.of(sale.workedCode());
            if (!unclassified.contains(sale.date()))
                journeys.computeIfAbsent(journey.orElseThrow(), ignored -> new TreeMap<>()).merge(sale.date(), value(sale, category), BigDecimal::add);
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
        String reason = !adjustments.isEmpty() ? "ADJUSTMENT_POLICY_REQUIRED"
                : !unclassified.isEmpty() ? "WORKED_SHIFT_CLASSIFICATION_MISSING" : range.complete() ? null : coverageReason(range);
        if (daily.isEmpty()) return StatisticsChartResponse.of(Source.REAL_HISTORICAL_SALES,
                Availability.UNAVAILABLE, reason, from, to, scale, List.of());
        return StatisticsChartResponse.of(Source.REAL_HISTORICAL_SALES, Availability.AVAILABLE, reason, from, to, scale, series);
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
        range.coverage().stream().filter(ConfirmedSalesQuery.Range::confirmed).forEach(day -> totals.put(day.date(), BigDecimal.ZERO));
        range.sales().forEach(sale -> totals.merge(sale.date(), value(sale, category), BigDecimal::add));
        return totals;
    }

    private static String coverageReason(ConfirmedSalesQuery.Range range) {
        return range.coverage().stream().allMatch(row -> row.status().equals("ABSENT")) ? "NO_CONFIRMED_HISTORY" : "INCOMPLETE_HISTORY";
    }
}
