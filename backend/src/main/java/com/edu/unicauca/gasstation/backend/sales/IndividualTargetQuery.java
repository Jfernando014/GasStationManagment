package com.edu.unicauca.gasstation.backend.sales;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Public query for the individual sales targets of the sellers, for other modules (Statistics).
 *
 * <p>Individual amounts derive from monthly targets, a configured distribution profile and the persisted roster.
 * Inclusive ranges select the relevant allocations from each configured month.
 */
public interface IndividualTargetQuery {

    /** Metric of a target: fuel gallons or basket pesos. */
    enum Measure { FUEL_GALLONS, BASKET_COP }

    /**
     * Individual targets of the inclusive period for the metric.
     *
     * @return one target per seller, or an empty list when the requested scope cannot be resolved.
     */
    List<IndividualTargetInfo> findIndividualTargets(LocalDate from, LocalDate to, Measure measure);
    default List<IndividualTargetInfo> findIndividualTargets(LocalDate from, LocalDate to, Measure measure, String workedCode) {
        return workedCode == null ? findIndividualTargets(from, to, measure) : List.of();
    }

    /**
     * @param workerId worker identifier, the same as in the {@code workers} module
     * @param amount   target of the worker for the requested range, in gallons or pesos according to the metric
     * @param source   provenance of the figure: the target, the profile and the way the staff was taken
     */
    record IndividualTargetInfo(UUID workerId, BigDecimal amount, String source) {}
}
