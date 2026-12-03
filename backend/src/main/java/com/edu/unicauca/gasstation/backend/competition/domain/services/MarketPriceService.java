package com.edu.unicauca.gasstation.backend.competition.domain.services;

import com.edu.unicauca.gasstation.backend.competition.domain.models.*;
import com.edu.unicauca.gasstation.backend.competition.domain.models.PriceCalculations.*;
import com.edu.unicauca.gasstation.backend.competition.domain.repositories.ObservationRepository;
import com.edu.unicauca.gasstation.backend.inventory.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MarketPriceService {
    private static final ZoneId STATION_ZONE = ZoneId.of("America/Bogota");
    private final ObservationRepository observations;
    private final FuelPriceQuery bellavista;

    public record FuelComparison(FuelType fuelType, BigDecimal bellavistaPrice, LocalDate bellavistaValidFrom,
            Summary competition, Difference versusAverage, Difference versusMinimum, List<PriceObservation> observations) { }
    public record Comparison(Instant asOf, LocalDate bellavistaDate, String mode, String unit,
            boolean activeCompetitorsOnly, List<FuelComparison> fuels) { }
    public record Simulation(Instant asOf, FuelType fuelType, String unit, BigDecimal proposedPrice,
            BigDecimal acquisitionCost, Summary competition, Difference versusAverage, Difference versusMinimum,
            Margin estimatedMargin, List<PriceObservation> observations) { }

    public Comparison compare(FuelType fuelType, Instant requested) {
        var asOf = CompetitionService.cutoff(requested);
        var date = asOf.atZone(STATION_ZONE).toLocalDate();
        var latest = observations.findLatest(null, fuelType, asOf, false);
        var types = fuelType == null ? List.of(FuelType.values()) : List.of(fuelType);
        var fuels = types.stream().map(type -> {
            var selected = latest.stream().filter(o -> o.fuelType() == type).toList();
            var summary = PriceCalculations.summarize(selected);
            var own = bellavista.findEffectivePrice(type, date);
            var price = own.map(FuelPriceInfo::getPricePerGallon).orElse(null);
            return new FuelComparison(type, price, own.map(FuelPriceInfo::getValidFrom).orElse(null), summary,
                    PriceCalculations.difference(price, summary.average()), PriceCalculations.difference(price, summary.minimum()), selected);
        }).toList();
        return new Comparison(asOf, date, requested == null ? "CURRENT_LATEST" : "AS_OF", "COP_PER_GALLON", true, fuels);
    }


    public record ChartPoint(String key, Instant at, BigDecimal value, Long observationId) { }
    public record ChartSeries(String id, String label, String chartType, String unit, FuelType fuelType,
                              Long competitorId, List<ChartPoint> points) {
        public ChartSeries { points = List.copyOf(points); }
    }
    public record Charts(Instant from, Instant to, String availability, String source,
                         String comparisonPolicy, boolean historyIncludesInactive, List<ChartSeries> series) {
        public Charts { series = List.copyOf(series); }
    }

    /** Raw recorded history, without interpolation or fabricated own-station historical observations. */
    @Transactional(readOnly = true, isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    public Charts charts(Instant from, Instant to, FuelType fuelType) {
        Objects.requireNonNull(from, "from"); Objects.requireNonNull(to, "to");
        var start = CompetitionService.cutoff(from); var end = CompetitionService.cutoff(to);
        if (start.isAfter(end)) throw new IllegalArgumentException("from must not be after to");
        record Key(long competitor, FuelType fuel, Instant observedAt) { }
        var recorded = new HashMap<Key, PriceObservation>();
        var seen = new HashSet<Long>();
        long received = 0;
        for (int page = 0; ; page++) {
            var batch = observations.findHistory(null, fuelType, start, end, page, 200);
            if (batch == null || batch.content() == null) throw new IllegalStateException("Missing price history page");
            for (var row : batch.content()) {
                if (row.id() == null || !seen.add(row.id()) || row.observedAt().isBefore(start) || row.observedAt().isAfter(end)
                        || (fuelType != null && row.fuelType() != fuelType)) throw new IllegalStateException("Invalid price history source");
                var key = new Key(row.competitorId(), row.fuelType(), row.observedAt());
                recorded.merge(key, row, (a, b) -> a.id() > b.id() ? a : b);
            }
            received += batch.content().size();
            if (received == batch.totalElements()) break;
            if (batch.content().isEmpty() || received > batch.totalElements()) throw new IllegalStateException("Truncated price history");
        }
        var series = new ArrayList<ChartSeries>();
        record SellerFuel(long competitor, FuelType fuel) { }
        var groups = new HashMap<SellerFuel, List<PriceObservation>>();
        recorded.values().forEach(row -> groups.computeIfAbsent(new SellerFuel(row.competitorId(), row.fuelType()), ignored -> new ArrayList<>()).add(row));
        groups.entrySet().stream().sorted(Comparator.comparingLong((Map.Entry<SellerFuel, List<PriceObservation>> entry) -> entry.getKey().competitor())
                .thenComparing(entry -> entry.getKey().fuel())).forEach(entry -> {
            var key = entry.getKey();
            series.add(new ChartSeries("history/" + key.competitor() + "/" + key.fuel(), "Competidor " + key.competitor(), "LINE", "COP_PER_GALLON", key.fuel(), key.competitor(),
                    entry.getValue().stream().sorted(Comparator.comparing(PriceObservation::observedAt).thenComparing(PriceObservation::id))
                            .map(row -> new ChartPoint(row.id().toString(), row.observedAt(), row.pricePerGallon(), row.id())).toList()));
        });
        for (var comparison : compare(fuelType, end).fuels()) {
            var points = new ArrayList<ChartPoint>();
            points.add(new ChartPoint("BELLAVISTA", end, comparison.bellavistaPrice(), null));
            comparison.observations().forEach(row -> points.add(new ChartPoint("COMPETITOR/" + row.competitorId(), row.observedAt(), row.pricePerGallon(), row.id())));
            points.add(new ChartPoint("COMPETITION_AVERAGE", end, comparison.competition().average(), null));
            points.add(new ChartPoint("COMPETITION_MINIMUM", end, comparison.competition().minimum(), null));
            series.add(new ChartSeries("difference/" + comparison.fuelType(), "Diferencia de Bellavista frente a competencia", "BAR", "PERCENT", comparison.fuelType(), null,
                    List.of(new ChartPoint("VERSUS_AVERAGE", end, comparison.versusAverage().percentage(), null),
                            new ChartPoint("VERSUS_MINIMUM", end, comparison.versusMinimum().percentage(), null))));
            series.add(new ChartSeries("comparison/" + comparison.fuelType(), "Comparación a la fecha de corte", "BAR", "COP_PER_GALLON", comparison.fuelType(), null, points));
        }
        boolean available = series.stream().flatMap(row -> row.points().stream()).anyMatch(point -> point.value() != null);
        return new Charts(start, end, available ? "AVAILABLE" : "NO_DATA", "RECORDED_COMPETITOR_OBSERVATIONS_AND_EFFECTIVE_STATION_PRICES",
                "LATEST_AS_OF_END_CURRENTLY_ACTIVE_COMPETITORS_NO_MAXIMUM_SURVEY_AGE", true, series);
    }

    public Simulation simulate(FuelType fuelType, BigDecimal proposedPrice, BigDecimal acquisitionCost, Instant requested) {
        if (fuelType == null) throw new IllegalArgumentException("fuelType is required");
        PriceCalculations.money(proposedPrice, false);
        var margin = PriceCalculations.margin(proposedPrice, acquisitionCost);
        var asOf = CompetitionService.cutoff(requested);
        var latest = observations.findLatest(null, fuelType, asOf, false);
        var summary = PriceCalculations.summarize(latest);
        return new Simulation(asOf, fuelType, "COP_PER_GALLON", proposedPrice, acquisitionCost, summary,
                PriceCalculations.difference(proposedPrice, summary.average()), PriceCalculations.difference(proposedPrice, summary.minimum()), margin, latest);
    }
}
