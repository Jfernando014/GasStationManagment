package com.edu.unicauca.gasstation.backend.statistics.infrastructure.adapters;
import com.edu.unicauca.gasstation.backend.sales.IndividualTargetApprovalPort;
import com.edu.unicauca.gasstation.backend.statistics.infrastructure.persistence.PersistedSellerPerformanceParameters;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
class IndividualTargetApprovalAdapterTest {
 @Test void shiftScopedApprovalReusesExistingRevisionStorageInsteadOfCreatingAnotherTargetStore() {
  var parameters=mock(PersistedSellerPerformanceParameters.class);var adapter=new IndividualTargetApprovalAdapter(parameters);
  var date=LocalDate.of(2026,8,3);var worker=UUID.randomUUID();
  var approved=new IndividualTargetApprovalPort.Approval(worker,date,date,IndividualTargetApprovalPort.Measure.BASKET_COP,"COP",new BigDecimal("12.500000000001"),"AP_18-24","TEST ONLY reviewed");
  adapter.approve(List.of(approved),"admin");
  var capture=org.mockito.ArgumentCaptor.forClass(PersistedSellerPerformanceParameters.TargetInput.class);
  verify(parameters).registerTarget(capture.capture(),eq("admin"));
  assertThat(capture.getValue().workedCode()).isEqualTo("AP_18-24");assertThat(capture.getValue().amount()).isEqualByComparingTo("12.500000000001");
 }
}
