package com.edu.unicauca.gasstation.backend.incentives;

import java.math.BigDecimal;
import java.time.*;
import java.util.List;

/** Read-only public projection of the existing calculation, certified by synchronization coverage. */
public interface MonthlyIncentiveQuery {
    record Day(LocalDate date,String state) { }
    record Result(YearMonth month,String vendorDocument,LocalDate asOf,String unit,
            String state,String reason,BigDecimal monthTotal,
            String accumulatedState,String accumulatedReason,BigDecimal accumulatedTotal,
            YearMonth accumulatedFrom,List<Day> coverage,String source, Daily daily) {
        public Result(YearMonth month,String vendorDocument,LocalDate asOf,String unit,
                String state,String reason,BigDecimal monthTotal,String accumulatedState,String accumulatedReason,
                BigDecimal accumulatedTotal,YearMonth accumulatedFrom,List<Day> coverage,String source) {
            this(month,vendorDocument,asOf,unit,state,reason,monthTotal,accumulatedState,accumulatedReason,
                    accumulatedTotal,accumulatedFrom,coverage,source,null);
        }
    }
    record Daily(LocalDate date, String state, String reason, BigDecimal total) { }
    Result read(YearMonth month,String vendorDocument);
    default Result read(YearMonth month, String vendorDocument, LocalDate date) { return read(month, vendorDocument); }
}
