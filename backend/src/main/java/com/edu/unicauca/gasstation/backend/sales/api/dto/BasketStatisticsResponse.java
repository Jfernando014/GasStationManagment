package com.edu.unicauca.gasstation.backend.sales.api.dto;

import com.edu.unicauca.gasstation.backend.inventory.ProductCategory;
import com.edu.unicauca.gasstation.backend.sales.domain.calculation.StatisticsPeriod;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record BasketStatisticsResponse(LocalDate from, LocalDate to, UUID workerId, ProductCategory category,
        StatisticsPeriod period, String moneyUnit, String quantityUnit,
        StatisticsChartResponse.Availability workedShiftsAvailability, String workedShiftsReason,
        Summary summary, List<Group> groups, StatisticsChartResponse charts, List<ProductGroup> products,
        ConfirmedAmounts confirmedAmounts) {
    public BasketStatisticsResponse(LocalDate from, LocalDate to, UUID workerId, ProductCategory category,
            StatisticsPeriod period, String moneyUnit, String quantityUnit,
            StatisticsChartResponse.Availability workedShiftsAvailability, String workedShiftsReason,
            Summary summary, List<Group> groups, StatisticsChartResponse charts, List<ProductGroup> products) {
        this(from, to, workerId, category, period, moneyUnit, quantityUnit, workedShiftsAvailability,
                workedShiftsReason, summary, groups, charts, products, null);
    }
    public BasketStatisticsResponse(LocalDate from, LocalDate to, UUID workerId, ProductCategory category,
            StatisticsPeriod period, String moneyUnit, String quantityUnit,
            StatisticsChartResponse.Availability workedShiftsAvailability, String workedShiftsReason,
            Summary summary, List<Group> groups, StatisticsChartResponse charts) {
        this(from, to, workerId, category, period, moneyUnit, quantityUnit, workedShiftsAvailability,
                workedShiftsReason, summary, groups, charts, List.of());
    }
    public record Summary(BigDecimal amount, BigDecimal quantity, int saleLines, Long workedShifts,
                          BigDecimal averageAmountPerWorkedShift) { }
    public record Group(UUID workerId, String workerName, ProductCategory category,
                        BigDecimal amount, BigDecimal quantity, int saleLines, BigDecimal participationPercent,
                        Long workedShifts, BigDecimal averageAmountPerWorkedShift) { }
    public record ConfirmedAmounts(String availability, String sellerAvailability, BigDecimal amount, List<SellerAmount> sellers,
            List<com.edu.unicauca.gasstation.backend.sales.ConfirmedSalesQuery.Coverage> coverage,
            List<StatisticsChartResponse.Series> series) { }
    public record SellerAmount(UUID workerId, String workerName, String document, BigDecimal amount,
            long recordedShifts, BigDecimal averagePerRecordedShift, BigDecimal participationPercent) { }
    public record ProductGroup(long productId, ProductCategory category, List<String> recordedNames,
                               BigDecimal amount, BigDecimal quantity, int saleLines) {
        public ProductGroup { recordedNames = List.copyOf(recordedNames); }
    }
    public BasketStatisticsResponse { groups = List.copyOf(groups); products = List.copyOf(products); }
}
