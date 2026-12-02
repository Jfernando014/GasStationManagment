package com.edu.unicauca.gasstation.backend.sales.application;
import com.edu.unicauca.gasstation.backend.sales.*;
import com.edu.unicauca.gasstation.backend.sales.domain.models.SalesTargetCategory;
import com.edu.unicauca.gasstation.backend.sales.domain.services.SalesTargetService;
import com.edu.unicauca.gasstation.backend.sales.exception.StatisticsSourceException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
class SalesTargetComplianceServiceTest {
 final LocalDate date=LocalDate.of(2026,8,3); final UUID worker=UUID.randomUUID();
 final ConfirmedSalesQuery history=mock(ConfirmedSalesQuery.class);
 final IndividualTargetApprovalPort approval=mock(IndividualTargetApprovalPort.class);
 final IndividualTargetQueryService configured=mock(IndividualTargetQueryService.class);
 SalesTargetComplianceService service;
 @BeforeEach void setup() {
  var beans=new StaticListableBeanFactory();beans.addBean("approval",approval);
  service=new SalesTargetComplianceService(history,beans.getBeanProvider(IndividualTargetApprovalPort.class),mock(SalesTargetService.class),configured);
  when(configured.resolve(date,date,IndividualTargetQuery.Measure.FUEL_GALLONS,null))
      .thenReturn(new IndividualTargetQueryService.Resolution(List.of(),"MONTHLY_TARGET_MISSING"));
  when(approval.read(date,date,IndividualTargetApprovalPort.Measure.FUEL_GALLONS,null)).thenReturn(List.of(new IndividualTargetApprovalPort.Approval(worker,date,date,IndividualTargetApprovalPort.Measure.FUEL_GALLONS,"GALLONS",BigDecimal.TEN,null,"TEST ONLY approved")));
 }
 @Test void aRecordedZeroHasZeroPercentButAnAbsentCloseDoesNot() {
  when(history.read(date,date)).thenReturn(new ConfirmedSalesQuery.Range(List.of(new ConfirmedSalesQuery.Coverage(date,"PROCESSED")),List.of(new ConfirmedSalesQuery.SellerShift(date,worker,"001","DIA",BigDecimal.ZERO,BigDecimal.ZERO))));
  var recorded=service.read(date,date,SalesTargetCategory.FUEL_AGGREGATE,worker,null,2).workers().getFirst();
  assertThat(recorded.percent()).isZero();assertThat(recorded.state()).isEqualTo("AVAILABLE");
  when(history.read(date,date)).thenReturn(new ConfirmedSalesQuery.Range(List.of(new ConfirmedSalesQuery.Coverage(date,"PROCESSED_EMPTY")),List.of()));
  var absent=service.read(date,date,SalesTargetCategory.FUEL_AGGREGATE,worker,null,2).workers().getFirst();
  assertThat(absent.sales()).isNull();assertThat(absent.percent()).isNull();assertThat(absent.reason()).isEqualTo("NO_RECORDED_SELLER_CLOSES");
 }
 @Test void missingTargetDoesNotHideObservedSalesAndConfiguredTargetNeedsNoExtraApproval() {
  when(history.read(date,date)).thenReturn(new ConfirmedSalesQuery.Range(List.of(new ConfirmedSalesQuery.Coverage(date,"PROCESSED")),List.of(new ConfirmedSalesQuery.SellerShift(date,worker,"001","DIA",BigDecimal.ONE,BigDecimal.ZERO))));
  when(approval.read(date,date,IndividualTargetApprovalPort.Measure.FUEL_GALLONS,null)).thenReturn(List.of());
  var result=service.read(date,date,SalesTargetCategory.FUEL_AGGREGATE,worker,null,2);
  assertThat(result.state()).isEqualTo("PARTIAL");
  assertThat(result.workers().getFirst().sales()).isEqualByComparingTo("1");
  assertThat(result.workers().getFirst().reason()).isEqualTo("MONTHLY_TARGET_MISSING");
  when(configured.resolve(date,date,IndividualTargetQuery.Measure.FUEL_GALLONS,null))
      .thenReturn(new IndividualTargetQueryService.Resolution(List.of(),"MONTHLY_SCHEDULE_INCOMPLETE"));
  var incomplete=service.read(date,date,SalesTargetCategory.FUEL_AGGREGATE,worker,null,2).workers().getFirst();
  assertThat(incomplete.sales()).isEqualByComparingTo("1");
  assertThat(incomplete.reason()).isEqualTo("MONTHLY_SCHEDULE_INCOMPLETE");
  verify(approval,times(1)).read(date,date,IndividualTargetApprovalPort.Measure.FUEL_GALLONS,null);
  when(configured.resolve(date,date,IndividualTargetQuery.Measure.FUEL_GALLONS,null))
      .thenReturn(new IndividualTargetQueryService.Resolution(
          List.of(new IndividualTargetQuery.IndividualTargetInfo(worker,BigDecimal.TEN,"Workbook fixture")),null));
  assertThat(service.read(date,date,SalesTargetCategory.FUEL_AGGREGATE,worker,null,2).workers().getFirst().percent())
      .isEqualByComparingTo("10");
 }
 @Test void periodAndMeasureMismatchIsASourceErrorInsteadOfAProration() {
  when(history.read(date,date)).thenReturn(new ConfirmedSalesQuery.Range(List.of(new ConfirmedSalesQuery.Coverage(date,"PROCESSED_EMPTY")),List.of()));
  when(approval.read(date,date,IndividualTargetApprovalPort.Measure.FUEL_GALLONS,null)).thenReturn(List.of(new IndividualTargetApprovalPort.Approval(worker,date,date.plusDays(1),IndividualTargetApprovalPort.Measure.FUEL_GALLONS,"GALLONS",BigDecimal.TEN,null,"TEST ONLY")));
  assertThatThrownBy(()->service.read(date,date,SalesTargetCategory.FUEL_AGGREGATE,worker,null,2)).isInstanceOf(StatisticsSourceException.class);
 }
}
