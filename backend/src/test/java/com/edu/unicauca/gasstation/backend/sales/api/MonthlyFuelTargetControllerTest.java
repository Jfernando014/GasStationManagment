package com.edu.unicauca.gasstation.backend.sales.api;
import com.edu.unicauca.gasstation.backend.sales.application.MonthlyFuelTargetService;
import com.edu.unicauca.gasstation.backend.inventory.FuelType;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
class MonthlyFuelTargetControllerTest {
 @Test void explicitRecordedBudgetRequiresAdminAndDoesNotDefaultMissingRevisionOnUpdate() throws Exception {
  var service=mock(MonthlyFuelTargetService.class);var mvc=MockMvcBuilders.standaloneSetup(new MonthlyFuelTargetController(service)).setControllerAdvice(new SalesTargetExceptionHandler()).build();
  var admin=new UsernamePasswordAuthenticationToken("admin","unused",List.of(new SimpleGrantedAuthority("ADMIN")));
  var user=new UsernamePasswordAuthenticationToken("user","unused",List.of(new SimpleGrantedAuthority("USER")));
  when(service.save(eq(2026),eq(8),eq(FuelType.MOTOR),any(),anyString(),isNull(),eq("admin"))).thenReturn(new MonthlyFuelTargetService.Target(1,2026,8,FuelType.MOTOR,BigDecimal.ONE,"TEST ONLY",0,"admin",Instant.EPOCH));
  String url="/api/v1/sales/fuel-targets/monthly/MOTOR?year=2026&month=8";
  String body="{\"amount\":1,\"source\":\"TEST ONLY\"}";
  mvc.perform(post(url).principal(admin).contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isCreated()).andExpect(jsonPath("$.unit").value("GALLONS"));
  clearInvocations(service);
  mvc.perform(post(url).principal(user).contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isForbidden());
  mvc.perform(put(url).principal(admin).contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isBadRequest());
  verifyNoInteractions(service);
 }
}
