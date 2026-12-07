package com.edu.unicauca.gasstation.backend.sales.domain.models;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * One consolidated historical row: a journal day, a vendor and a shift, plus the card amounts of that vendor day.
 *
 * @author javiersolanop777
 */
public record HistoricalMigrationRow(
        int atrLineNumber,
        LocalDate atrDate,
        long atrConsecutive,
        String atrVendorDocument,
        String atrVendorName,
        String atrShiftName,
        Integer atrPumpNumber,
        BigDecimal atrCash,
        BigDecimal atrGa,
        BigDecimal atrCredibanco,
        BigDecimal atrQr,
        BigDecimal atrRedemptions,
        BigDecimal atrGallonsMotor,
        BigDecimal atrGallonsDiesel,
        BigDecimal atrGallonsExtra,
        BigDecimal atrGallonsMaxpro,
        BigDecimal atrBasketDominusAmount,
        BigDecimal atrDominusTirilla,
        BigDecimal atrTotalDelivered,
        BigDecimal atrRealDiscrepancy,
        String atrResultStatus,
        BigDecimal atrMastercard,
        BigDecimal atrVisa,
        BigDecimal atrAmex,
        BigDecimal atrPointsColombia) {

    public boolean hasCardAmounts() {
        return isPositive(atrMastercard) || isPositive(atrVisa) || isPositive(atrAmex);
    }

    public boolean hasCardColumns() {
        return atrMastercard != null || atrVisa != null || atrAmex != null;
    }

    private static boolean isPositive(BigDecimal prmValue) {
        return prmValue != null && prmValue.signum() > 0;
    }
}
