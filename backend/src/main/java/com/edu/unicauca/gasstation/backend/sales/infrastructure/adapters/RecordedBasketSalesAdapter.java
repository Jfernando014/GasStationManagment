package com.edu.unicauca.gasstation.backend.sales.infrastructure.adapters;

import com.edu.unicauca.gasstation.backend.inventory.ProductCategory;
import com.edu.unicauca.gasstation.backend.sales.BasketSalesReadPort;
import com.edu.unicauca.gasstation.backend.sales.ConfirmedSalesQuery;
import com.edu.unicauca.gasstation.backend.sales.SellerCloseQuery;
import com.edu.unicauca.gasstation.backend.sales.exception.StatisticsSourceException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/** Closed line UUID, captured product identity, recorded category/quantity/net COP; no current-price lookup. */
@Component
public class RecordedBasketSalesAdapter implements BasketSalesReadPort {
    private final ConfirmedSalesQuery history;
    private final SellerCloseQuery closes;
    public RecordedBasketSalesAdapter(ConfirmedSalesQuery history, SellerCloseQuery closes) {
        this.history = history; this.closes = closes;
    }
    @Override public Snapshot read(LocalDate from, LocalDate to) {
        var range = history.read(from, to).validateFor(from, to);
        if (!range.complete()) return missing(range.coverage().stream().allMatch(day -> day.status().equals("ABSENT")) ? "NO_CONFIRMED_HISTORY" : "INCOMPLETE_HISTORY");
        var result = new ArrayList<Sale>();
        for (var day : range.coverage()) {
            var source = closes.findVendorClosesByDate(day.date());
            var certified = range.sales().stream().filter(row -> row.date().equals(day.date())).toList();
            if (source.size() != certified.size()) throw new StatisticsSourceException("Closed sales and certified history disagree");
            for (var sale : certified) {
                var matches = source.stream().filter(row -> row.vendorDocument().equals(sale.vendorDocument())
                        && row.shiftName().equals(sale.sourceShiftName())).toList();
                if (matches.size() != 1) throw new StatisticsSourceException("Certified seller shift has no unique source close");
                var lines = matches.getFirst().products();
                if (lines == null || lines.stream().anyMatch(line -> line == null || line.totalAmount() == null))
                    return missing("BASKET_DETAIL_INCOMPLETE");
                var amount = lines.stream().map(SellerCloseQuery.ProductSaleSummary::totalAmount)
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
                // Completeness, not allocation: a COP subtotal cannot be split into fictitious category lines.
                if (amount.compareTo(sale.basketCop()) != 0) return missing("BASKET_DETAIL_INCOMPLETE");
                for (var line : lines) {
                    if (line.lineId() == null || line.productId() == null) return missing("HISTORICAL_PRODUCT_IDENTITY_MISSING");
                    ProductCategory category;
                    try { category = ProductCategory.valueOf(line.category()); }
                    catch (IllegalArgumentException | NullPointerException failure) { return missing("RECORDED_PRODUCT_CATEGORY_UNSUPPORTED"); }
                    if (line.unitsSold() < 0 || line.totalAmount().signum() < 0) return missing("ADJUSTMENT_POLICY_REQUIRED");
                    result.add(new Sale(line.lineId().toString(), sale.date(), sale.workerId(), line.productId(),
                            category, line.totalAmount(), BigDecimal.valueOf(line.unitsSold()), line.productName()));
                }
            }
        }
        return new Snapshot(true, result);
    }
    private static Snapshot missing(String reason) { return new Snapshot(false, List.of(), reason); }
}
