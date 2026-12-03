package com.edu.unicauca.gasstation.backend.statistics.infrastructure.adapters;

import com.edu.unicauca.gasstation.backend.sales.ConfirmedSalesQuery;
import com.edu.unicauca.gasstation.backend.statistics.domain.repositories.ShiftSaleHistoryRepository;
import java.time.LocalDate;
import org.springframework.stereotype.Component;

/** Reads confirmed immutable values; pending and absent calendar dates remain explicit. */
@Component
@org.springframework.transaction.annotation.Transactional(readOnly = true, isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
public class ConfirmedSalesQueryAdapter implements ConfirmedSalesQuery {
    private final ShiftSaleHistoryRepository history;
    public ConfirmedSalesQueryAdapter(ShiftSaleHistoryRepository history) { this.history = history; }
    @Override public Range read(LocalDate from, LocalDate to) {
        var range = history.readRange(from, to);
        return new Range(range.days().stream().map(day -> new Coverage(day.date(), day.status().name())).toList(),
                range.sales().stream().map(sale -> new SellerShift(sale.identity().journalDate(), sale.workerId(),
                        sale.identity().vendorDocument(), sale.workedCode(),
                        sale.sales().motorGallons().add(sale.sales().dieselGallons()).add(sale.sales().extraGallons())
                                .add(sale.sales().maxproGallons()), sale.sales().basketDominusAmountCop(),
                        sale.identity().shiftName(), sale.vendorName())).toList()).validateFor(from, to);
    }
}
