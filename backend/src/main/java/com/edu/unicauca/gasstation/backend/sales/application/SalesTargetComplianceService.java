package com.edu.unicauca.gasstation.backend.sales.application;

import com.edu.unicauca.gasstation.backend.sales.ConfirmedSalesQuery;
import com.edu.unicauca.gasstation.backend.sales.IndividualTargetApprovalPort;
import com.edu.unicauca.gasstation.backend.sales.IndividualTargetQuery;
import com.edu.unicauca.gasstation.backend.sales.domain.calculation.ExactFraction;
import com.edu.unicauca.gasstation.backend.sales.domain.calculation.StatisticsPeriod;
import com.edu.unicauca.gasstation.backend.sales.domain.models.*;
import com.edu.unicauca.gasstation.backend.sales.domain.services.SalesTargetService;
import com.edu.unicauca.gasstation.backend.sales.exception.StatisticsSourceException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class SalesTargetComplianceService {
    private final ConfirmedSalesQuery history;
    private final ObjectProvider<IndividualTargetApprovalPort> approvals;
    private final SalesTargetService configured;
    private final IndividualTargetQueryService individualTargets;

    public record Row(UUID workerId, BigDecimal sales, BigDecimal approvedTarget, ExactFraction ratio,
                      BigDecimal percent, String state, String reason, String source) { }
    public record Global(BigDecimal sales, BigDecimal target, ExactFraction ratio, BigDecimal percent, String reason, Long revision) { }
    public record Report(LocalDate from, LocalDate to, String unit, String state, String reason,
                         List<ConfirmedSalesQuery.Coverage> coverage, String attendanceReason, Global global, List<Row> workers) { }

    public Report read(LocalDate from, LocalDate to, SalesTargetCategory category, UUID worker, String code, int scale) {
        StatisticsPeriod.validate(from, to, scale);
        Objects.requireNonNull(category);
        if (new UUID(0, 0).equals(worker) || code != null && code.isBlank()) throw new IllegalArgumentException("Invalid worker or worked code");
        var measure = category == SalesTargetCategory.BASKET ? IndividualTargetQuery.Measure.BASKET_COP : IndividualTargetQuery.Measure.FUEL_GALLONS;
        String unit = category == SalesTargetCategory.BASKET ? "COP" : "GALLONS";
        ConfirmedSalesQuery.Range range;
        try { range = history.read(from, to).validateFor(from, to); }
        catch (RuntimeException invalid) { throw new StatisticsSourceException("Invalid confirmed goal sales", invalid); }
        var selected = range.sales().stream().filter(row -> (worker == null || worker.equals(row.workerId()))
                && (code == null || code.equals(row.workedCode()))).collect(Collectors.groupingBy(ConfirmedSalesQuery.SellerShift::workerId));
        var resolution = individualTargets.resolve(from, to, measure, code);
        var targets = resolution.targets().stream()
                .collect(Collectors.toMap(IndividualTargetQuery.IndividualTargetInfo::workerId, row -> row));
        if ("MONTHLY_TARGET_MISSING".equals(resolution.missingReason())) {
            var port = approvals.getIfAvailable();
            var legacyMeasure = IndividualTargetApprovalPort.Measure.valueOf(measure.name());
            if (port != null) for (var row : port.read(from, to, legacyMeasure, code)) {
                if (!row.from().equals(from) || !row.to().equals(to) || row.measure() != legacyMeasure ||
                        !row.unit().equals(unit) || !Objects.equals(row.workedCode(), code) ||
                        targets.putIfAbsent(row.workerId(), new IndividualTargetQuery.IndividualTargetInfo(row.workerId(), row.amount(), row.source())) != null)
                    throw new StatisticsSourceException("Invalid legacy target scope");
            }
        }
        var ids = new TreeSet<>(selected.keySet());
        ids.addAll(targets.keySet());
        if (worker != null) { ids.clear(); ids.add(worker); }
        var rows = new ArrayList<Row>();
        for (var id : ids) {
            var observed = selected.getOrDefault(id, List.of());
            var target = targets.get(id);
            BigDecimal amount = observed.isEmpty() ? null : sum(observed, category);
            String reason = amount == null ? "NO_RECORDED_SELLER_CLOSES"
                    : observed.stream().anyMatch(sale -> value(sale, category).signum() < 0) ? "ADJUSTMENT_POLICY_REQUIRED"
                    : target == null ? Objects.toString(resolution.missingReason(), "TARGET_NOT_CONFIGURED_FOR_SCOPE")
                    : target.amount().signum() == 0 ? "ZERO_TARGET" : null;
            var ratio = reason == null ? ExactFraction.of(amount).divide(ExactFraction.of(target.amount())) : null;
            rows.add(new Row(id, amount, target == null ? null : target.amount(), ratio, percent(ratio, scale),
                    reason == null ? "AVAILABLE" : "UNAVAILABLE", reason, target == null ? null : target.source()));
        }
        rows.sort(Comparator.comparing(Row::ratio, Comparator.nullsLast(Comparator.reverseOrder())).thenComparing(Row::workerId));
        var global = global(from, to, category, worker, code, range, scale);
        String reason = !range.hasConfirmedDays() ? "NO_CONFIRMED_HISTORY" : !range.complete() ? "INCOMPLETE_HISTORY"
                : rows.isEmpty() ? "NO_RECORDED_SELLER_CLOSES"
                : rows.stream().anyMatch(row -> row.reason() != null) ? "INCOMPLETE_OR_MISSING_TARGETS" : null;
        boolean observed = global.sales() != null || rows.stream().anyMatch(row -> row.sales() != null);
        return new Report(from, to, unit, reason == null ? "AVAILABLE" : observed ? "PARTIAL" : "UNAVAILABLE",
                reason, range.coverage(), null, global, List.copyOf(rows));
    }

    private Global global(LocalDate from, LocalDate to, SalesTargetCategory category, UUID worker, String code,
                          ConfirmedSalesQuery.Range range, int scale) {
        if (worker != null || code != null) return new Global(null, null, null, null, "GLOBAL_TARGET_NOT_EQUIVALENT_TO_FILTER", null);
        var month = YearMonth.from(from);
        SalesTargetPeriod period = null;
        int divisor = 1;
        if (from.equals(LocalDate.of(from.getYear(), 1, 1)) && to.equals(LocalDate.of(from.getYear(), 12, 31))) {
            period = SalesTargetPeriod.annual(from.getYear());
        } else if (month.equals(YearMonth.from(to))) {
            if (from.equals(to)) divisor = month.lengthOfMonth();
            else if (ChronoUnit.DAYS.between(from, to) == 6) divisor = 4;
            else if (!from.equals(month.atDay(1)) || !to.equals(month.atEndOfMonth())) divisor = 0;
            if (divisor > 0) period = SalesTargetPeriod.monthly(month.getYear(), month.getMonthValue());
        }
        var stored = period == null ? Optional.<StoredSalesTarget>empty() : configured.findByIdentity(new SalesTargetIdentity(period, category));
        BigDecimal amount = range.hasConfirmedDays() ? sum(range.sales(), category) : null;
        BigDecimal budget = stored.map(row -> row.target().value()).orElse(null);
        String reason = amount == null ? "NO_CONFIRMED_HISTORY" : budget == null ? "NO_GLOBAL_TARGET_FOR_EXACT_PERIOD"
                : range.sales().stream().anyMatch(sale -> value(sale, category).signum() < 0) ? "ADJUSTMENT_POLICY_REQUIRED"
                : budget.signum() == 0 ? "ZERO_TARGET" : null;
        var ratio = reason == null ? ExactFraction.of(amount.multiply(BigDecimal.valueOf(divisor))).divide(ExactFraction.of(budget)) : null;
        var displayedTarget = budget == null || divisor == 1 ? budget : budget.divide(BigDecimal.valueOf(divisor), Math.max(scale, 8), RoundingMode.HALF_EVEN);
        return new Global(amount, displayedTarget, ratio, percent(ratio, scale),
                reason == null && !range.complete() ? "INCOMPLETE_HISTORY" : reason, stored.map(StoredSalesTarget::revision).orElse(null));
    }

    private static BigDecimal sum(List<ConfirmedSalesQuery.SellerShift> rows, SalesTargetCategory category) {
        return rows.stream().map(row -> value(row, category)).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static BigDecimal value(ConfirmedSalesQuery.SellerShift row, SalesTargetCategory category) {
        return category == SalesTargetCategory.BASKET ? row.basketCop() : row.fuelGallons();
    }

    private static BigDecimal percent(ExactFraction ratio, int scale) {
        return ratio == null ? null : new BigDecimal(ratio.numerator()).movePointRight(2)
                .divide(new BigDecimal(ratio.denominator()), scale, RoundingMode.HALF_EVEN);
    }
}
