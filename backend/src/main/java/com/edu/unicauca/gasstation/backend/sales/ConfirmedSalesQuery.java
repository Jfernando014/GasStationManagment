package com.edu.unicauca.gasstation.backend.sales;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Public read contract implemented by the owner of immutable SCRUM-107 snapshots. */
public interface ConfirmedSalesQuery {
    Range read(LocalDate fromInclusive, LocalDate toInclusive);

    record Coverage(LocalDate date, String status) { }
    record SellerShift(LocalDate date, UUID workerId, String vendorDocument, String workedCode,
                       BigDecimal fuelGallons, BigDecimal basketCop) { }
    record Range(List<Coverage> coverage, List<SellerShift> sales) {
        public Range { coverage = List.copyOf(coverage); sales = List.copyOf(sales); }
        public boolean complete() {
            return !coverage.isEmpty() && coverage.stream().allMatch(day ->
                    day.status().equals("PROCESSED") || day.status().equals("PROCESSED_EMPTY"));
        }
    }
}
