package com.edu.unicauca.gasstation.backend.sales.domain.calculation;

import com.edu.unicauca.gasstation.backend.sales.domain.models.SalesTargetCategory;
import com.edu.unicauca.gasstation.backend.sales.domain.models.SalesTargetUnit;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.*;

/**
 * HU-16/HU-17 mathematics over explicitly supplied, homogeneous journey totals.
 * No live-sales source, hour classification, adjustments or holiday rules are inferred.
 * ESCENARIOS B3:B16 averages numeric observations, including zero, unlike E2:E8.
 */
public final class SalesJourneyStatistics {
    public enum Journey { DAY, NIGHT }
    public enum DayType { ALL, REGULAR, HOLIDAY }

    /** One already consolidated sale amount per calendar date/journey, in the requested category. */
    public record JourneySale(LocalDate date, Journey journey, BigDecimal value) {
        public JourneySale {
            Objects.requireNonNull(date, "date");
            Objects.requireNonNull(journey, "journey");
            Objects.requireNonNull(value, "value");
        }
    }

    public record Scenario(DayOfWeek dayOfWeek, Journey journey, DayType dayType) {
        public Scenario(DayOfWeek dayOfWeek, Journey journey) { this(dayOfWeek, journey, DayType.ALL); }
        public Scenario {
            if (dayType == null) dayType = DayType.ALL;
            if (dayType != DayType.HOLIDAY) Objects.requireNonNull(dayOfWeek, "dayOfWeek");
            Objects.requireNonNull(journey, "journey");
        }
    }

    /** An empty average means no observations; a recorded zero is an observation. */
    public record Summary(BigDecimal total, int observations, Optional<ExactFraction> average) { }
    public record JourneyAverages(LocalDate from, LocalDate to, SalesTargetCategory category,
                                  SalesTargetUnit unit, Map<Journey, Summary> journeys) {
        public JourneyAverages { journeys = Map.copyOf(journeys); }
    }
    public record ScenarioResult(Scenario scenario, Summary sales) { }
    public record ScenarioComparison(LocalDate from, LocalDate to, SalesTargetCategory category,
                                     SalesTargetUnit unit, ScenarioResult first, ScenarioResult second) { }

    public JourneyAverages averages(LocalDate from, LocalDate to, SalesTargetCategory category,
                                    List<JourneySale> explicitSales) {
        var selected = select(from, to, category, explicitSales);
        var summaries = new EnumMap<Journey, Summary>(Journey.class);
        for (var journey : Journey.values())
            summaries.put(journey, summarize(selected.stream().filter(s -> s.journey() == journey).toList()));
        return new JourneyAverages(from, to, category, unit(category), summaries);
    }

    public ScenarioComparison compare(LocalDate from, LocalDate to, SalesTargetCategory category,
                                       Scenario first, Scenario second, List<JourneySale> explicitSales) {
        if (first.dayType() != DayType.ALL || second.dayType() != DayType.ALL)
            throw new IllegalArgumentException("La comparación por tipo de día requiere la clasificación histórica de festivos.");
        return compare(from, to, category, first, second, explicitSales, Set.of());
    }

    public ScenarioComparison compare(LocalDate from, LocalDate to, SalesTargetCategory category,
                                       Scenario first, Scenario second, List<JourneySale> explicitSales, Set<LocalDate> holidays) {
        Objects.requireNonNull(first, "first");
        Objects.requireNonNull(second, "second");
        var selected = select(from, to, category, explicitSales);
        return new ScenarioComparison(from, to, category, unit(category),
                scenarioResult(first, selected, holidays), scenarioResult(second, selected, holidays));
    }

    private ScenarioResult scenarioResult(Scenario scenario, List<JourneySale> sales, Set<LocalDate> holidays) {
        return new ScenarioResult(scenario, summarize(sales.stream()
                .filter(sale -> sale.journey() == scenario.journey())
                .filter(sale -> scenario.dayType() == DayType.HOLIDAY ? holidays.contains(sale.date())
                        : sale.date().getDayOfWeek() == scenario.dayOfWeek()
                          && (scenario.dayType() == DayType.ALL || !holidays.contains(sale.date())))
                .toList()));
    }

    private Summary summarize(List<JourneySale> sales) {
        var total = sales.stream().map(JourneySale::value).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new Summary(total, sales.size(), sales.isEmpty() ? Optional.empty()
                : Optional.of(ExactFraction.of(total).divide(ExactFraction.of(BigDecimal.valueOf(sales.size())))));
    }

    private List<JourneySale> select(LocalDate from, LocalDate to, SalesTargetCategory category,
                                     List<JourneySale> sales) {
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        Objects.requireNonNull(category, "category");
        Objects.requireNonNull(sales, "explicitSales");
        if (to.isBefore(from)) throw new IllegalArgumentException("Invalid sales date range");
        var selected = new ArrayList<JourneySale>();
        var seen = new HashMap<LocalDate, Set<Journey>>();
        for (var sale : sales) {
            Objects.requireNonNull(sale, "sale");
            if (sale.date().isBefore(from) || sale.date().isAfter(to)) continue;
            if (!seen.computeIfAbsent(sale.date(), ignored -> EnumSet.noneOf(Journey.class)).add(sale.journey()))
                throw new IllegalArgumentException("Duplicate date/journey total: " + sale.date() + "/" + sale.journey());
            selected.add(sale);
        }
        return List.copyOf(selected);
    }

    private SalesTargetUnit unit(SalesTargetCategory category) {
        return switch (category) {
            case FUEL_AGGREGATE -> SalesTargetUnit.GALLONS;
            case BASKET -> SalesTargetUnit.COP;
        };
    }
}
