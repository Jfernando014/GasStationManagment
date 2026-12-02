package com.edu.unicauca.gasstation.backend.sales.infrastructure.adapters;

import com.edu.unicauca.gasstation.backend.sales.ConfirmedSalesQuery;
import com.edu.unicauca.gasstation.backend.sales.domain.models.SalesTargetCategory;
import com.edu.unicauca.gasstation.backend.sales.domain.repositories.SalesHistoryReadPort;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.TreeMap;
import org.springframework.stereotype.Component;

@Component
public class ConfirmedSalesHistoryAdapter implements SalesHistoryReadPort {
    private final ConfirmedSalesQuery history;
    public ConfirmedSalesHistoryAdapter(ConfirmedSalesQuery history) { this.history = history; }
    @Override public List<DailySale> findDailySales(LocalDate from, LocalDate to, SalesTargetCategory category) {
        var range = history.read(from, to).validateFor(from, to);
        if (!range.complete()) throw new IllegalStateException("INCOMPLETE_CONFIRMED_HISTORY");
        var totals = new TreeMap<LocalDate, BigDecimal>();
        // Only explicitly certified empty days can contribute a recorded zero.
        range.coverage().forEach(day -> totals.put(day.date(), BigDecimal.ZERO));
        range.sales().forEach(sale -> totals.merge(sale.date(), category == SalesTargetCategory.BASKET
                ? sale.basketCop() : sale.fuelGallons(), BigDecimal::add));
        return totals.entrySet().stream().map(entry -> new DailySale(entry.getKey(), entry.getValue())).toList();
    }
}
