package com.edu.unicauca.gasstation.backend.sales.infrastructure.adapters;

import com.edu.unicauca.gasstation.backend.sales.*;
import com.edu.unicauca.gasstation.backend.sales.application.HistoricalSalesAnalysisService;
import com.edu.unicauca.gasstation.backend.sales.domain.models.SalesTargetCategory;
import com.edu.unicauca.gasstation.backend.shifts.catalog.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class RealSalesAdaptersTest {
    private static final LocalDate DAY = LocalDate.of(2026, 8, 3);
    private static final UUID WORKER = UUID.randomUUID();
    private final ConfirmedSalesQuery history = mock(ConfirmedSalesQuery.class);
    private final SellerCloseQuery closes = mock(SellerCloseQuery.class);
    private final ShiftExternalService shifts = mock(ShiftExternalService.class);
    private final RecordedBasketSalesAdapter basket = new RecordedBasketSalesAdapter(history, closes);
    private ConfirmedSalesQuery.SellerShift sale(String fuel, String amount) {
        return new ConfirmedSalesQuery.SellerShift(DAY, WORKER, "001001", "DIA", new BigDecimal(fuel), new BigDecimal(amount));
    }
    private void confirmed(String amount, List<SellerCloseQuery.ProductSaleSummary> lines) {
        when(history.read(DAY, DAY)).thenReturn(new ConfirmedSalesQuery.Range(List.of(new ConfirmedSalesQuery.Coverage(DAY, "PROCESSED")), List.of(sale("0", amount))));
        var close = mock(SellerCloseQuery.VendorCloseSummary.class);
        when(close.vendorDocument()).thenReturn("001001"); when(close.shiftName()).thenReturn("DIA"); when(close.products()).thenReturn(lines);
        when(closes.findVendorClosesByDate(DAY)).thenReturn(List.of(close));
    }
    @Test void dailySourceSumsSellerShiftsExactlyAndPreservesOnlyCertifiedZeroDays() {
        var end = DAY.plusDays(1);
        when(history.read(DAY, end)).thenReturn(new ConfirmedSalesQuery.Range(List.of(new ConfirmedSalesQuery.Coverage(DAY, "PROCESSED"),
                new ConfirmedSalesQuery.Coverage(end, "PROCESSED_EMPTY")), List.of(sale("0.100000000001", "10.01"), new ConfirmedSalesQuery.SellerShift(DAY, UUID.randomUUID(), "002", "DIA", new BigDecimal("0.200000000002"), new BigDecimal("20.02")))));
        var rows = new ConfirmedSalesHistoryAdapter(history).findDailySales(DAY, end, SalesTargetCategory.FUEL_AGGREGATE);
        assertThat(rows.getFirst().value()).isEqualByComparingTo("0.300000000003"); assertThat(rows.getLast().value()).isZero();
    }
    @Test void missingDateCannotBeTurnedIntoZeroOrPartialHistoricalAverage() {
        when(history.read(DAY, DAY)).thenReturn(new ConfirmedSalesQuery.Range(List.of(new ConfirmedSalesQuery.Coverage(DAY, "ABSENT")), List.of()));
        assertThatThrownBy(() -> new ConfirmedSalesHistoryAdapter(history).findDailySales(DAY, DAY, SalesTargetCategory.BASKET)).isInstanceOf(IllegalStateException.class);
        var result = new HistoricalSalesAnalysisService(history).read(DAY, DAY, SalesTargetCategory.BASKET, 2, null, null);
        assertThat(result.reason()).isEqualTo("NO_CONFIRMED_HISTORY"); assertThat(result.analysis()).isNull(); verifyNoInteractions(shifts);
    }
    @Test void historicalJourneyAverageGroupsSellerAmountsBeforeCountingDaysAndDoesNotInventNightZeros() {
        when(history.read(DAY, DAY)).thenReturn(new ConfirmedSalesQuery.Range(List.of(new ConfirmedSalesQuery.Coverage(DAY, "PROCESSED")), List.of(sale("10.125", "0"), new ConfirmedSalesQuery.SellerShift(DAY, UUID.randomUUID(), "002", "DIA", new BigDecimal("20.125"), BigDecimal.ZERO))));
        when(shifts.getActiveCatalog()).thenReturn(List.of(new ShiftCodeInfo(UUID.randomUUID(), "DIA", "Renamed display", null, "DAY", List.of(), 12, false, null, true)));
        var result = new HistoricalSalesAnalysisService(history).read(DAY, DAY, SalesTargetCategory.FUEL_AGGREGATE, 2, null, null);
        assertThat(result.analysis().source()).isEqualTo("REAL_HISTORICAL_SALES");
        var day = result.analysis().series().getFirst();
        assertThat(day.observations()).isEqualTo(1); assertThat(day.average()).isEqualByComparingTo("30.25");
        assertThat(result.analysis().series().getLast().available()).isFalse(); assertThat(result.analysis().series().getLast().average()).isNull();
    }
    @Test void unclassifiedWorkedCodeIsUnavailableInsteadOfGuessedByCodeName() {
        when(history.read(DAY, DAY)).thenReturn(new ConfirmedSalesQuery.Range(List.of(new ConfirmedSalesQuery.Coverage(DAY, "PROCESSED")),
                List.of(new ConfirmedSalesQuery.SellerShift(DAY, WORKER, "001001", "UNKNOWN", BigDecimal.ZERO, BigDecimal.ZERO))));
        assertThat(new HistoricalSalesAnalysisService(history).read(DAY, DAY, SalesTargetCategory.BASKET, 2, null, null).reason()).isEqualTo("WORKED_SHIFT_CLASSIFICATION_MISSING");
    }
    @Test void basketTotalCannotStandInForDetailedProductLines() {
        confirmed("25", List.of()); assertThat(basket.read(DAY, DAY).reason()).isEqualTo("BASKET_DETAIL_INCOMPLETE");
    }
    @Test void oldSkuWithoutCapturedProductIdentityIsNotRetrofittedFromCurrentCatalog() {
        confirmed("25", List.of(new SellerCloseQuery.ProductSaleSummary("sku", "Old", "ADITIVO", 2, new BigDecimal("12.5"), new BigDecimal("25"))));
        assertThat(basket.read(DAY, DAY).reason()).isEqualTo("HISTORICAL_PRODUCT_IDENTITY_MISSING");
    }
    @Test void recordedLineUsesItsStableIdsCategoryQuantityAndNetAmountNotUnitPriceReconstruction() {
        UUID line = UUID.randomUUID();
        confirmed("24.95", List.of(new SellerCloseQuery.ProductSaleSummary("renamed", "Old", "ADITIVO", 2, new BigDecimal("99"), new BigDecimal("24.95"), line, 42L)));
        var result = basket.read(DAY, DAY); assertThat(result.available()).isTrue();
        var sale = result.sales().getFirst(); assertThat(sale.id()).isEqualTo(line.toString()); assertThat(sale.productId()).isEqualTo(42);
        assertThat(sale.workerId()).isEqualTo(WORKER); assertThat(sale.amount()).isEqualByComparingTo("24.95"); assertThat(sale.quantity()).isEqualByComparingTo("2");
    }
    @Test void certifiedZeroBasketWithNoProductLinesIsCompleteEmptySales() {
        confirmed("0", List.of()); var result = basket.read(DAY, DAY); assertThat(result.available()).isTrue(); assertThat(result.sales()).isEmpty();
    }
    @Test void processedEmptyPlusAbsentPeriodIsIncompleteNotNoHistory() {
        var end = DAY.plusDays(1);
        when(history.read(DAY, end)).thenReturn(new ConfirmedSalesQuery.Range(List.of(new ConfirmedSalesQuery.Coverage(DAY, "PROCESSED_EMPTY"), new ConfirmedSalesQuery.Coverage(end, "ABSENT")), List.of()));
        assertThat(basket.read(DAY, end).reason()).isEqualTo("INCOMPLETE_HISTORY"); verifyNoInteractions(closes);
    }

    @Test void productDetailsJoinTheOriginalSourceShiftNameRatherThanTheWorkedCode() {
        UUID line=UUID.randomUUID();
        confirmed("25", List.of(new SellerCloseQuery.ProductSaleSummary("sku","Recorded", "ADITIVO",2,
                new BigDecimal("12.5"),new BigDecimal("25"),line,42L)));
        when(history.read(DAY,DAY)).thenReturn(new ConfirmedSalesQuery.Range(
                List.of(new ConfirmedSalesQuery.Coverage(DAY,"PROCESSED")),
                List.of(new ConfirmedSalesQuery.SellerShift(DAY,WORKER,"001001","AP_18-24",
                        BigDecimal.ZERO,new BigDecimal("25"),"DIA"))));
        assertThat(basket.read(DAY,DAY).sales()).singleElement().satisfies(sale->
                assertThat(sale.recordedProductName()).isEqualTo("Recorded"));
    }
}
