package com.edu.unicauca.gasstation.backend.sales.infrastructure.adapters;
import com.edu.unicauca.gasstation.backend.inventory.*;
import com.edu.unicauca.gasstation.backend.sales.application.MonthlyFuelTargetService;
import com.edu.unicauca.gasstation.backend.sales.domain.repositories.FuelMonthlyTargetReader;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
/** One recorded source for fuel profit and inventory variation. Missing entries stay absent, including blank Excel cells. */
@Component @RequiredArgsConstructor
public class RecordedFuelMonthlyTargetReader implements FuelMonthlyTargetReader,FuelMonthlyTargetPort {
 private final MonthlyFuelTargetService targets;
 @Override public Map<FuelType,BigDecimal> findGallonTargets(YearMonth month) {
  var result=new EnumMap<FuelType,BigDecimal>(FuelType.class);
  targets.list(month.getYear(),month.getMonthValue()).forEach(row->result.put(row.fuelType(),row.amount())); return Collections.unmodifiableMap(result);
 }
 @Override public Optional<BigDecimal> findTargetGallons(FuelType fuel,YearMonth month) { return Optional.ofNullable(findGallonTargets(month).get(fuel)); }
}
