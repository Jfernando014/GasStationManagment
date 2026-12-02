package com.edu.unicauca.gasstation.backend.sales;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
/** Sales-owned port. The parameter owner persists approved revisions; projections are never returned by read. */
public interface IndividualTargetApprovalPort {
 enum Measure { FUEL_GALLONS,BASKET_COP }
 record Approval(UUID workerId,LocalDate from,LocalDate to,Measure measure,String unit,BigDecimal amount,String workedCode,String source) { }
 void approve(List<Approval> targets,String actor);
 List<Approval> read(LocalDate from,LocalDate to,Measure measure,String workedCode);
}
