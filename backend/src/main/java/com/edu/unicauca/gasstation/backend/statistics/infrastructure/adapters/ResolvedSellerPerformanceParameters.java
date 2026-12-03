package com.edu.unicauca.gasstation.backend.statistics.infrastructure.adapters;

import com.edu.unicauca.gasstation.backend.sales.IndividualTargetQuery;
import com.edu.unicauca.gasstation.backend.statistics.domain.calculation.SellerPerformance.*;
import com.edu.unicauca.gasstation.backend.statistics.domain.ports.SellerPerformanceParameterSource;
import com.edu.unicauca.gasstation.backend.statistics.infrastructure.persistence.PersistedSellerPerformanceParameters;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** One injection source. Compliance uses approved targets only; calculated classifications and factors keep their provenance. */
@Component
public class ResolvedSellerPerformanceParameters implements SellerPerformanceParameterSource {
    private final PersistedSellerPerformanceParameters approved;
    private final PublicContractsSellerPerformanceParameterSource calculated;
    private final IndividualTargetQuery configured;

    @org.springframework.beans.factory.annotation.Autowired
    public ResolvedSellerPerformanceParameters(PersistedSellerPerformanceParameters approved,
                                               PublicContractsSellerPerformanceParameterSource calculated, IndividualTargetQuery configured) {
        this.approved = approved;
        this.calculated = calculated;
        this.configured = configured;
    }
    public ResolvedSellerPerformanceParameters(PersistedSellerPerformanceParameters approved,
                                               PublicContractsSellerPerformanceParameterSource calculated) {
        this(approved, calculated, (from, to, measure) -> List.of());
    }

    @Override
    public Snapshot read(Window window, Measure measure) {
        Snapshot registered = approved.read(window, measure);
        Snapshot derived = calculated.read(window, measure);
        var calculatedClassifications = derived.classifications().stream()
                .collect(Collectors.toMap(ShiftClassification::identity, Function.identity()));
        boolean changedClassification = registered.classifications().stream().anyMatch(row -> {
            var original = calculatedClassifications.get(row.identity());
            return original == null || original.period() != row.period() || original.dayType() != row.dayType();
        });
        // A factor computed using another classification cannot be reused after an approved reclassification.
        var factors = changedClassification ? List.<ShiftMultiplier>of() : derived.multipliers();
        var targets = configured.findIndividualTargets(window.from(), window.to(), IndividualTargetQuery.Measure.valueOf(measure.name()))
                .stream().map(row -> new IndividualTarget(row.workerId(), window, measure, row.amount(), row.source())).toList();
        return new Snapshot(
                targets.isEmpty() ? registered.targets() : targets,
                overlay(derived.classifications(), registered.classifications(), ShiftClassification::identity),
                overlay(factors, registered.multipliers(), ShiftMultiplier::period));
    }

    private static <T, K> List<T> overlay(List<T> calculated, List<T> approved, Function<T, K> key) {
        var approvedKeys = approved.stream().map(key).collect(Collectors.toSet());
        var result = new ArrayList<T>();
        calculated.stream().filter(row -> !approvedKeys.contains(key.apply(row))).forEach(result::add);
        result.addAll(approved);
        return List.copyOf(result);
    }
}
