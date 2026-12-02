package com.edu.unicauca.gasstation.backend.reports.application;

import com.edu.unicauca.gasstation.backend.reports.domain.models.ReportDay;
import com.edu.unicauca.gasstation.backend.reports.exception.ReportGenerationException;
import com.edu.unicauca.gasstation.backend.sales.ConfirmedSalesQuery;
import com.edu.unicauca.gasstation.backend.sales.JournalStateQuery;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** A balance is final data. The daily report preview remains available separately in ReportDataService. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class ConfirmedReportDataService {
    private final ReportDataService data;
    private final ConfirmedSalesQuery history;
    private final JournalStateQuery journals;

    public List<ReportDay> findDays(LocalDate from, LocalDate to) {
        try {
            var range = history.read(from, to).validateFor(from, to);
            var states = journals.read(from, to).stream().collect(Collectors.toMap(JournalStateQuery.Day::date, Function.identity()));
            var sales = range.sales().stream().collect(Collectors.groupingBy(ConfirmedSalesQuery.SellerShift::date));
            var result = new ArrayList<ReportDay>();
            for (var coverage : range.coverage()) {
                var state = states.get(coverage.date());
                if (state != null && state.state() == JournalStateQuery.State.OPEN) continue;
                if (state == null) {
                    if ("PENDING".equals(coverage.status())) continue;
                    // Frozen migrated data is allowed only when there is no live journal to supersede it.
                    data.findMigratedDay(coverage.date()).ifPresent(result::add);
                    continue;
                }
                if (!List.of("PROCESSED", "PROCESSED_EMPTY").contains(coverage.status())) continue;
                var confirmed = sales.getOrDefault(coverage.date(), List.of());
                var day = data.findDay(coverage.date()).orElseGet(() -> emptyDay(coverage.date()));
                if (day.source() != ReportDay.Source.LIVE && confirmed.isEmpty()) day = emptyDay(coverage.date());
                if (day.source() != ReportDay.Source.LIVE)
                    throw new IllegalStateException("A live closed journal cannot fall back to a migrated sales snapshot");
                if (!day.fuelSales().isEmpty() && day.fuelSales().stream().allMatch(row -> row.gallons() != null)) {
                    var reported = day.fuelSales().stream().map(ReportDay.FuelSale::gallons).reduce(BigDecimal.ZERO, BigDecimal::add);
                    var certified = confirmed.stream().map(ConfirmedSalesQuery.SellerShift::fuelGallons).reduce(BigDecimal.ZERO, BigDecimal::add);
                    if (reported.compareTo(certified) != 0) throw new IllegalStateException("Fuel series disagree with confirmed sales");
                }
                if (confirmed.isEmpty()) {
                    if (!day.vendors().isEmpty()) throw new IllegalStateException("Empty confirmed history has live seller closes");
                    day = new ReportDay(day.date(), day.source(), BigDecimal.ZERO, BigDecimal.ZERO, day.totalCash(),
                            BigDecimal.ZERO, BigDecimal.ZERO, day.fuelSales(), day.vendors(), day.variations(), day.cash(), day.alertCount());
                } else {
                    var gallons = confirmed.stream().map(ConfirmedSalesQuery.SellerShift::fuelGallons).reduce(BigDecimal.ZERO, BigDecimal::add);
                    var basket = confirmed.stream().map(ConfirmedSalesQuery.SellerShift::basketCop).reduce(BigDecimal.ZERO, BigDecimal::add);
                    if (day.totalGallons() == null || day.totalBasket() == null || gallons.compareTo(day.totalGallons()) != 0
                            || basket.compareTo(day.totalBasket()) != 0 || day.vendors().size() != confirmed.size())
                        throw new IllegalStateException("Live report totals disagree with confirmed history");
                    record Key(String vendor, String shift) { }
                    var expected = confirmed.stream().collect(Collectors.toMap(row -> new Key(row.vendorDocument(), row.sourceShiftName()), Function.identity()));
                    for (var vendor : day.vendors()) {
                        var sale = expected.remove(new Key(vendor.vendorDocument(), vendor.shiftName()));
                        if (sale == null || vendor.gallons() == null || vendor.basketAmount() == null
                                || vendor.gallons().compareTo(sale.fuelGallons()) != 0 || vendor.basketAmount().compareTo(sale.basketCop()) != 0)
                            throw new IllegalStateException("Live report seller differs from its confirmed close");
                    }
                }
                result.add(day);
            }
            return List.copyOf(result);
        } catch (RuntimeException failure) {
            throw new ReportGenerationException("No se pudo verificar el histórico confirmado del balance", failure);
        }
    }

    private static ReportDay emptyDay(LocalDate date) {
        return new ReportDay(date, ReportDay.Source.LIVE, BigDecimal.ZERO, BigDecimal.ZERO, null,
                BigDecimal.ZERO, BigDecimal.ZERO, List.of(), List.of(), List.of(), null, 0);
    }
}
