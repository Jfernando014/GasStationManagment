package com.edu.unicauca.gasstation.backend.sales;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Objects;
import java.time.temporal.ChronoUnit;

/** Public read contract implemented by the owner of immutable SCRUM-107 snapshots. */
public interface ConfirmedSalesQuery {
    Range read(LocalDate fromInclusive, LocalDate toInclusive);

    record Coverage(LocalDate date, String status) { }
    record SellerShift(LocalDate date, UUID workerId, String vendorDocument, String workedCode,
                       BigDecimal fuelGallons, BigDecimal basketCop, String sourceShiftName, String vendorName) {
        public SellerShift(LocalDate date, UUID workerId, String vendorDocument, String workedCode,
                           BigDecimal fuelGallons, BigDecimal basketCop, String sourceShiftName) {
            this(date, workerId, vendorDocument, workedCode, fuelGallons, basketCop, sourceShiftName, null);
        }
        public SellerShift(LocalDate date, UUID workerId, String vendorDocument, String workedCode,
                           BigDecimal fuelGallons, BigDecimal basketCop) {
            this(date, workerId, vendorDocument, workedCode, fuelGallons, basketCop, workedCode);
        }
    }
    record Range(List<Coverage> coverage, List<SellerShift> sales) {
        public Range { coverage = List.copyOf(coverage); sales = List.copyOf(sales); }
        /** Reject truncated calendars, duplicate closes and sales exposed for unconfirmed dates. */
        public Range validateFor(LocalDate from, LocalDate to) {
            Objects.requireNonNull(from); Objects.requireNonNull(to);
            if (to.isBefore(from) || coverage.size() != ChronoUnit.DAYS.between(from, to) + 1)
                throw new IllegalStateException("Confirmed history must represent every requested date");
            var status = new HashMap<LocalDate, String>();
            for (int i = 0; i < coverage.size(); i++) {
                var day = coverage.get(i);
                if (!from.plusDays(i).equals(day.date()) || !java.util.Set.of(
                        "PROCESSED", "PROCESSED_EMPTY", "PENDING", "ABSENT").contains(day.status()))
                    throw new IllegalStateException("Invalid confirmed history coverage");
                status.put(day.date(), day.status());
            }
            record Identity(LocalDate date, String vendor, String shift) { }
            record WorkedShift(LocalDate date, UUID worker, String code) { }
            var identities = new HashSet<Identity>();
            var worked = new HashSet<WorkedShift>();
            var observedDates = new HashSet<LocalDate>();
            for (var sale : sales) {
                if (sale.date() == null || !"PROCESSED".equals(status.get(sale.date()))
                        || sale.workerId() == null || sale.workerId().equals(new UUID(0, 0))
                        || sale.vendorDocument() == null || sale.vendorDocument().isBlank()
                        || sale.workedCode() == null || sale.workedCode().isBlank()
                        || sale.sourceShiftName() == null || sale.sourceShiftName().isBlank()
                        || sale.fuelGallons() == null || sale.basketCop() == null
                        || !identities.add(new Identity(sale.date(), sale.vendorDocument(), sale.sourceShiftName()))
                        || !worked.add(new WorkedShift(sale.date(), sale.workerId(), sale.workedCode())))
                    throw new IllegalStateException("Invalid or duplicate confirmed seller close");
                observedDates.add(sale.date());
            }
            if (coverage.stream().anyMatch(day -> "PROCESSED".equals(day.status()) && !observedDates.contains(day.date())))
                throw new IllegalStateException("Processed history is missing its seller closes");
            return this;
        }
        public boolean complete() {
            return !coverage.isEmpty() && coverage.stream().allMatch(day ->
                    day.status().equals("PROCESSED") || day.status().equals("PROCESSED_EMPTY"));
        }
        public boolean hasConfirmedDays() {
            return coverage.stream().anyMatch(Range::confirmed);
        }
        public static boolean confirmed(Coverage day) {
            return "PROCESSED".equals(day.status()) || "PROCESSED_EMPTY".equals(day.status());
        }
    }
}
