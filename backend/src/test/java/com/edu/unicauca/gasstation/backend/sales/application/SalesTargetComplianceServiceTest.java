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
 final WorkedShiftsReadPort attendance=mock(WorkedShiftsReadPort.class);
 SalesTargetComplianceService service;
 @BeforeEach void setup() {
  var beans=new StaticListableBeanFactory();beans.addBean("approval",approval);beans.addBean("attendance",attendance);
  service=new SalesTargetComplianceService(history,beans.getBeanProvider(IndividualTargetApprovalPort.class),beans.getBeanProvider(WorkedShiftsReadPort.class),mock(SalesTargetService.class));
  when(approval.read(date,date,IndividualTargetApprovalPort.Measure.FUEL_GALLONS,null)).thenReturn(List.of(new IndividualTargetApprovalPort.Approval(worker,date,date,IndividualTargetApprovalPort.Measure.FUEL_GALLONS,"GALLONS",BigDecimal.TEN,null,"TEST ONLY approved")));
  when(attendance.read(date,date)).thenReturn(new WorkedShiftsReadPort.Snapshot(true,List.of(new WorkedShiftsReadPort.WorkedShift("recorded",worker,date))));
 }
 @Test void aRecordedZeroHasZeroPercentButAnAbsentCloseDoesNot() {
  when(history.read(date,date)).thenReturn(new ConfirmedSalesQuery.Range(List.of(new ConfirmedSalesQuery.Coverage(date,"PROCESSED")),List.of(new ConfirmedSalesQuery.SellerShift(date,worker,"001","DIA",BigDecimal.ZERO,BigDecimal.ZERO))));
  var recorded=service.read(date,date,SalesTargetCategory.FUEL_AGGREGATE,worker,null,2).workers().getFirst();
  assertThat(recorded.percent()).isZero();assertThat(recorded.state()).isEqualTo("AVAILABLE");
  when(history.read(date,date)).thenReturn(new ConfirmedSalesQuery.Range(List.of(new ConfirmedSalesQuery.Coverage(date,"PROCESSED_EMPTY")),List.of()));
  var absent=service.read(date,date,SalesTargetCategory.FUEL_AGGREGATE,worker,null,2).workers().getFirst();
  assertThat(absent.sales()).isNull();assertThat(absent.percent()).isNull();assertThat(absent.reason()).isEqualTo("NO_RECORDED_SELLER_CLOSES");
 }
 @Test void projectionsNeverSubstituteAnAbsentApprovalAndAttendanceMustBeVerified() {
  when(history.read(date,date)).thenReturn(new ConfirmedSalesQuery.Range(List.of(new ConfirmedSalesQuery.Coverage(date,"PROCESSED")),List.of(new ConfirmedSalesQuery.SellerShift(date,worker,"001","DIA",BigDecimal.ONE,BigDecimal.ZERO))));
  when(approval.read(date,date,IndividualTargetApprovalPort.Measure.FUEL_GALLONS,null)).thenReturn(List.of());
  assertThat(service.read(date,date,SalesTargetCategory.FUEL_AGGREGATE,worker,null,2).workers().getFirst().reason()).isEqualTo("TARGET_NOT_APPROVED_FOR_EXACT_SCOPE");
 }
 @Test void periodAndMeasureMismatchIsASourceErrorInsteadOfAProration() {
  when(history.read(date,date)).thenReturn(new ConfirmedSalesQuery.Range(List.of(new ConfirmedSalesQuery.Coverage(date,"PROCESSED_EMPTY")),List.of()));
  when(approval.read(date,date,IndividualTargetApprovalPort.Measure.FUEL_GALLONS,null)).thenReturn(List.of(new IndividualTargetApprovalPort.Approval(worker,date,date.plusDays(1),IndividualTargetApprovalPort.Measure.FUEL_GALLONS,"GALLONS",BigDecimal.TEN,null,"TEST ONLY")));
  assertThatThrownBy(()->service.read(date,date,SalesTargetCategory.FUEL_AGGREGATE,worker,null,2)).isInstanceOf(StatisticsSourceException.class);
 }
}
