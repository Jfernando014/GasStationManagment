package com.edu.unicauca.gasstation.backend.sales.application;
import com.edu.unicauca.gasstation.backend.sales.*;
import com.edu.unicauca.gasstation.backend.sales.domain.calculation.DistributionCalculation.*;
import com.edu.unicauca.gasstation.backend.sales.domain.repositories.*;
import com.edu.unicauca.gasstation.backend.sales.domain.models.*;
import com.edu.unicauca.gasstation.backend.sales.domain.services.SalesTargetService;
import com.edu.unicauca.gasstation.backend.sales.exception.SalesTargetRevisionConflictException;
import com.edu.unicauca.gasstation.backend.sales.infrastructure.adapters.PublicShiftCoverageResolver;
import com.edu.unicauca.gasstation.backend.shifts.daystaff.DayStaffQuery;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
class TargetProjectionServiceTest {
 final SalesTargetService targets=mock(SalesTargetService.class);
 final DistributionProfileRepository profiles=mock(DistributionProfileRepository.class);
 final SalesAssignmentReadPort planned=mock(SalesAssignmentReadPort.class);
 final PublicShiftCoverageResolver resolver=mock(PublicShiftCoverageResolver.class);
 final DayStaffQuery staff=mock(DayStaffQuery.class);
 final IndividualTargetApprovalPort approval=mock(IndividualTargetApprovalPort.class);
 TargetProjectionService service;
 final LocalDate from=LocalDate.of(2026,8,1),to=from.withDayOfMonth(31);
 @BeforeEach void setup() {
  var beans=new StaticListableBeanFactory(); beans.addBean("planned",planned); beans.addBean("approval",approval);
  service=new TargetProjectionService(targets,profiles,beans.getBeanProvider(SalesAssignmentReadPort.class),resolver,staff,beans.getBeanProvider(IndividualTargetApprovalPort.class));
  var stored=new StoredSalesTarget(1L,new SalesTarget(new SalesTargetIdentity(SalesTargetPeriod.monthly(2026,8),SalesTargetCategory.FUEL_AGGREGATE),new BigDecimal("3100"),SalesTargetUnit.GALLONS),Instant.EPOCH,0);
  when(targets.findById(1L)).thenReturn(Optional.of(stored)); when(targets.lock(1L)).thenReturn(stored);
  when(profiles.findById(1L)).thenReturn(Optional.of(new DistributionProfileRepository.StoredProfile(1L,SalesTargetDistributionTestData.workbook(),Instant.EPOCH)));
  var activeProfile=profiles.findById(1L);
  when(profiles.findEffective(YearMonth.of(2026,8))).thenReturn(activeProfile);
  when(planned.findAssignments(YearMonth.of(2026,8))).thenReturn(SalesTargetDistributionTestData.fullMonth().stream().map(Coverage::assignment).toList());
  when(resolver.resolve(anyList())).thenReturn(SalesTargetDistributionTestData.fullMonth());
 }
 @Test void explicitWeekIsTheSumOfItsAllocatedDatesAndNeverMonthlyDividedByFour() {
  var month=service.project(1,1,TargetProjectionService.Source.PLANNED,from,to,null,2);
  var start=from.plusDays(2); var end=from.plusDays(8);
  var week=service.project(1,1,TargetProjectionService.Source.PLANNED,start,end,null,2);
  var expected=month.byDate().entrySet().stream().filter(row->!row.getKey().isBefore(start)&&!row.getKey().isAfter(end)).map(row->row.getValue().official()).reduce(BigDecimal.ZERO,BigDecimal::add);
  assertThat(week.total().official()).isEqualByComparingTo(expected);
  assertThat(month.total().official()).isEqualByComparingTo("3100"); assertThat(week.state()).isEqualTo("PROJECTION");
  assertThat(week.byShift()).isNotEmpty(); verifyNoInteractions(approval);
 }
 @Test void aProfileOutsideItsEffectiveMonthCannotProduceOrApproveTargets() {
  when(profiles.findEffective(YearMonth.of(2026,8))).thenReturn(Optional.empty());
  var result=service.project(1,1,TargetProjectionService.Source.PLANNED,from,to,null,2);
  assertThat(result.state()).isEqualTo("UNAVAILABLE");
  assertThat(result.reason()).isEqualTo("DISTRIBUTION_PROFILE_NOT_EFFECTIVE_FOR_MONTH");
  assertThat(result.total()).isNull();
  assertThatThrownBy(() -> service.approve(1,1,TargetProjectionService.Source.PLANNED,from,to,null,2,0,null,true,"Fixture","admin"))
   .isInstanceOf(IllegalArgumentException.class);
  verifyNoInteractions(approval);
 }
 @Test void explicitApprovalFreezesAnExactShiftWindowAndRecordsTheConfiguredRevision() {
  var result=service.approve(1,1,TargetProjectionService.Source.PLANNED,from,to,"NOCHE",2,0,new UUID(0,2),true,"TEST ONLY reviewed budget","admin");
  assertThat(result).singleElement().satisfies(row->{assertThat(row.workedCode()).isEqualTo("NOCHE");assertThat(row.source()).contains("REVISION:0","APPROVED");});
  verify(approval).approve(result,"admin");
 }
 @Test void staleConfigurationAndPartialCoverageCannotBeApproved() {
  assertThatThrownBy(()->service.approve(1,1,TargetProjectionService.Source.PLANNED,from,to,null,2,1,null,true,"TEST ONLY","admin")).isInstanceOf(SalesTargetRevisionConflictException.class);
  var first = SalesTargetDistributionTestData.fullMonth().getFirst();
  when(planned.findAssignments(YearMonth.of(2026,8))).thenReturn(List.of(first.assignment()));
  when(resolver.resolve(anyList())).thenReturn(List.of(first));
  assertThatThrownBy(()->service.approve(1,1,TargetProjectionService.Source.PLANNED,from,from,null,2,0,null,true,"TEST ONLY","admin")).isInstanceOf(IllegalArgumentException.class);
  verifyNoInteractions(approval);
 }
 @Test void missingEffectiveConfirmationCannotFallBackToPlanning() {
  when(staff.getDayStaff(from,to)).thenReturn(List.of());
  var result=service.project(1,1,TargetProjectionService.Source.EFFECTIVE,from,to,null,2);
  assertThat(result.state()).isEqualTo("UNAVAILABLE"); assertThat(result.reason()).isEqualTo("EFFECTIVE_STAFF_INCOMPLETE");
  verifyNoInteractions(planned,resolver,approval);
 }
}
