package com.edu.unicauca.gasstation.backend.sales.application;

import com.edu.unicauca.gasstation.backend.sales.IndividualTargetQuery;
import com.edu.unicauca.gasstation.backend.sales.domain.calculation.StatisticsPeriod;
import com.edu.unicauca.gasstation.backend.sales.domain.models.SalesTargetCategory;
import com.edu.unicauca.gasstation.backend.sales.domain.models.SalesTargetIdentity;
import com.edu.unicauca.gasstation.backend.sales.domain.models.SalesTargetPeriod;
import com.edu.unicauca.gasstation.backend.sales.domain.repositories.DistributionProfileRepository;
import com.edu.unicauca.gasstation.backend.sales.domain.services.SalesTargetService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.TreeMap;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** Selects the official workbook allocations for the requested dates from the configured monthly roster. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class IndividualTargetQueryService implements IndividualTargetQuery {
    private static final int PUBLIC_OUTPUT_SCALE = 3;
    private static final int WORKBOOK_SCALE = 12;
    record Resolution(List<IndividualTargetInfo> targets, String missingReason) { }

    private final SalesTargetService targets;
    private final DistributionProfileRepository profiles;
    private final TargetProjectionService projections;

    @Override
    public List<IndividualTargetInfo> findIndividualTargets(LocalDate from, LocalDate to, Measure measure) {
        return findIndividualTargets(from, to, measure, null);
    }

    @Override
    public List<IndividualTargetInfo> findIndividualTargets(LocalDate from, LocalDate to, Measure measure, String workedCode) {
        return resolve(from, to, measure, workedCode, PUBLIC_OUTPUT_SCALE).targets();
    }

    Resolution resolve(LocalDate from, LocalDate to, Measure measure, String workedCode) {
        return resolve(from, to, measure, workedCode, WORKBOOK_SCALE);
    }

    private Resolution resolve(LocalDate from, LocalDate to, Measure measure, String workedCode, int scale) {
        StatisticsPeriod.validate(from, to, scale);
        Objects.requireNonNull(measure, "measure");
        var category = measure == Measure.BASKET_COP ? SalesTargetCategory.BASKET : SalesTargetCategory.FUEL_AGGREGATE;
        var amounts = new TreeMap<UUID, BigDecimal>();
        var sources = new ArrayList<String>();
        var endMonth = YearMonth.from(to);
        for (var month = YearMonth.from(from); !month.isAfter(endMonth); month = month.plusMonths(1)) {
            var profile = profiles.findEffective(month);
            var target = targets.findByIdentity(new SalesTargetIdentity(
                    SalesTargetPeriod.monthly(month.getYear(), month.getMonthValue()), category));
            if (target.isEmpty()) return new Resolution(List.of(), "MONTHLY_TARGET_MISSING");
            if (profile.isEmpty()) return new Resolution(List.of(), "DISTRIBUTION_PROFILE_MISSING");
            var start = from.isAfter(month.atDay(1)) ? from : month.atDay(1);
            var end = to.isBefore(month.atEndOfMonth()) ? to : month.atEndOfMonth();
            var view = projections.project(target.get().id(), profile.get().id(), TargetProjectionService.Source.PLANNED,
                    start, end, null, Math.max(scale, target.get().target().value().stripTrailingZeros().scale()));
            if (!"PROJECTION".equals(view.state())) {
                String missing = switch (Objects.toString(view.reason(), "")) {
                    case "NO_PERSISTED_ASSIGNMENTS", "SCHEDULE_SOURCE_NOT_CONNECTED" -> "MONTHLY_SCHEDULE_MISSING";
                    case "INCOMPLETE_PERSISTED_SCHEDULE" -> "MONTHLY_SCHEDULE_INCOMPLETE";
                    case "NO_ASSIGNMENTS_FOR_EXACT_SCOPE" -> "NO_ASSIGNMENTS_FOR_EXACT_SCOPE";
                    default -> "DISTRIBUTION_UNAVAILABLE";
                };
                return new Resolution(List.of(), missing);
            }
            if (workedCode == null) {
                view.byWorker().forEach((worker, total) -> amounts.merge(worker, total.official(), BigDecimal::add));
            } else {
                view.byShift().stream().filter(shift -> workedCode.equals(shift.workedCode()))
                        .forEach(shift -> amounts.merge(shift.workerId(), shift.totals().official(), BigDecimal::add));
            }
            sources.add("PERFIL " + profile.get().id() + " / META " + view.targetId() + " REV " + view.revision());
        }
        var source = "REPARTO OFICIAL DE MALLA / " + String.join(", ", sources);
        return new Resolution(amounts.entrySet().stream()
                .map(row -> new IndividualTargetInfo(row.getKey(), row.getValue(), source)).toList(), null);
    }
}
