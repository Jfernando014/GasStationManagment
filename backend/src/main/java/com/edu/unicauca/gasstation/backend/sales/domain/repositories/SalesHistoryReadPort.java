package com.edu.unicauca.gasstation.backend.sales.domain.repositories;

import com.edu.unicauca.gasstation.backend.sales.domain.models.SalesTargetCategory;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Exact daily station totals from complete confirmed SCRUM-107 history. Missing coverage must fail, never imply zero. */
public interface SalesHistoryReadPort {
    List<DailySale> findDailySales(LocalDate fromInclusive, LocalDate toInclusive, SalesTargetCategory category);
    record DailySale(LocalDate date, BigDecimal value) { }
}
