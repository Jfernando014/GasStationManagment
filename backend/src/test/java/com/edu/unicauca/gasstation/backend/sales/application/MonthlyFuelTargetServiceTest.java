package com.edu.unicauca.gasstation.backend.sales.application;
import com.edu.unicauca.gasstation.backend.inventory.FuelType;
import com.edu.unicauca.gasstation.backend.sales.domain.services.SalesTargetService;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
class MonthlyFuelTargetServiceTest {
 @Test void invalidAmountsPeriodsAndUnknownSourcesNeverReachPersistence() {
  var jdbc=mock(JdbcTemplate.class);var service=new MonthlyFuelTargetService(jdbc,mock(SalesTargetService.class));
  for(var amount:new String[]{"-1","1E18","0.0000000000001"}) assertThatThrownBy(()->service.save(2026,8,FuelType.MOTOR,new BigDecimal(amount),"TEST ONLY",null,"admin")).isInstanceOf(IllegalArgumentException.class);
  assertThatThrownBy(()->service.save(2026,13,FuelType.MOTOR,BigDecimal.ONE,"TEST ONLY",null,"admin")).isInstanceOf(IllegalArgumentException.class);
  assertThatThrownBy(()->service.save(2026,8,FuelType.MOTOR,BigDecimal.ONE," ",null,"admin")).isInstanceOf(IllegalArgumentException.class);
  verifyNoInteractions(jdbc);
 }
 @Test void incompleteFuelBudgetsAreNotSummedAsIfMissingProductsHadZeroTargets() {
  var jdbc=mock(JdbcTemplate.class);var configured=mock(SalesTargetService.class);
  var service=spy(new MonthlyFuelTargetService(jdbc,configured));
  doReturn(java.util.List.of(new MonthlyFuelTargetService.Target(1,2026,8,FuelType.MOTOR,BigDecimal.ONE,"TEST ONLY",0,"admin",java.time.Instant.EPOCH))).when(service).list(2026,8);
  when(configured.findByIdentity(any())).thenReturn(java.util.Optional.empty());
  var status=service.status(2026,8);assertThat(status.state()).isEqualTo("INCOMPLETE_FUEL_TARGETS");assertThat(status.completeFuelTotal()).isNull();verifyNoInteractions(jdbc);
 }

}
