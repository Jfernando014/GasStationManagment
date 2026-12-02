package com.edu.unicauca.gasstation.backend.sales.infrastructure.adapters;
import com.edu.unicauca.gasstation.backend.inventory.FuelType;
import com.edu.unicauca.gasstation.backend.sales.application.MonthlyFuelTargetService;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
class RecordedFuelMonthlyTargetReaderTest {
 @Test void bothConsumersUseExactRecordedValuesAndMissingFuelRemainsAbsent() {
  var service=mock(MonthlyFuelTargetService.class);var reader=new RecordedFuelMonthlyTargetReader(service);var month=YearMonth.of(2026,8);
  when(service.list(2026,8)).thenReturn(List.of(new MonthlyFuelTargetService.Target(1,2026,8,FuelType.MOTOR,new BigDecimal("123.456789012345"),"TEST ONLY",0,"admin",Instant.EPOCH),new MonthlyFuelTargetService.Target(2,2026,8,FuelType.DIESEL,BigDecimal.ZERO,"TEST ONLY",0,"admin",Instant.EPOCH)));
  assertThat(reader.findGallonTargets(month)).containsEntry(FuelType.MOTOR,new BigDecimal("123.456789012345")).containsEntry(FuelType.DIESEL,BigDecimal.ZERO).doesNotContainKey(FuelType.EXTRA);
  assertThat(reader.findTargetGallons(FuelType.MOTOR,month)).contains(new BigDecimal("123.456789012345"));assertThat(reader.findTargetGallons(FuelType.EXTRA,month)).isEmpty();
 }
}
