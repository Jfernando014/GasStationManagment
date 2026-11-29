package com.edu.unicauca.gasstation.backend.sales.application;
import com.edu.unicauca.gasstation.backend.sales.*;
import com.edu.unicauca.gasstation.backend.sales.domain.models.*;
import com.edu.unicauca.gasstation.backend.sales.domain.calculation.*;
import com.edu.unicauca.gasstation.backend.sales.domain.services.SalesTargetService;
import com.edu.unicauca.gasstation.backend.sales.exception.StatisticsSourceException;
import java.math.*;
import java.time.*;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
@Service @RequiredArgsConstructor @Transactional(readOnly=true,isolation=org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
public class SalesTargetComplianceService {
 private final ConfirmedSalesQuery history;
 private final ObjectProvider<IndividualTargetApprovalPort> approvals;
 private final ObjectProvider<WorkedShiftsReadPort> attendance;
 private final SalesTargetService configured;
 public record Row(UUID workerId,BigDecimal sales,BigDecimal approvedTarget,ExactFraction ratio,BigDecimal percent,String state,String reason,String source) { }
 public record Global(BigDecimal sales,BigDecimal target,ExactFraction ratio,BigDecimal percent,String reason,Long revision) { }
 public record Report(LocalDate from,LocalDate to,String unit,String state,String reason,List<ConfirmedSalesQuery.Coverage> coverage,String attendanceReason,Global global,List<Row> workers) { }
 public Report read(LocalDate from,LocalDate to,SalesTargetCategory category,UUID worker,String code,int scale) {
  StatisticsPeriod.validate(from,to,scale); Objects.requireNonNull(category);
  if(new UUID(0,0).equals(worker)||code!=null&&code.isBlank()) throw new IllegalArgumentException("Invalid worker or worked code");
  var measure=category==SalesTargetCategory.BASKET?IndividualTargetApprovalPort.Measure.BASKET_COP:IndividualTargetApprovalPort.Measure.FUEL_GALLONS;
  String unit=category==SalesTargetCategory.BASKET?"COP":"GALLONS";
  ConfirmedSalesQuery.Range range;
  try { range=Objects.requireNonNull(history.read(from,to)).validateFor(from,to); } catch(RuntimeException invalid) { throw new StatisticsSourceException("Invalid confirmed goal sales",invalid); }
  var port=approvals.getIfAvailable();
  var goals=port==null?List.<IndividualTargetApprovalPort.Approval>of():port.read(from,to,measure,code);
  var selected=range.sales().stream().filter(row->(worker==null||worker.equals(row.workerId()))&&(code==null||code.equals(row.workedCode()))).toList();
  var sales=selected.stream().collect(Collectors.groupingBy(ConfirmedSalesQuery.SellerShift::workerId));
  var targets=goals.stream().collect(Collectors.toMap(IndividualTargetApprovalPort.Approval::workerId,Function.identity()));
  if(goals.stream().anyMatch(goal->!goal.from().equals(from)||!goal.to().equals(to)||goal.measure()!=measure||!goal.unit().equals(unit)||!Objects.equals(goal.workedCode(),code))) throw new StatisticsSourceException("Approved target scope mismatch");
  String coverageReason=range.complete()?null:range.coverage().stream().allMatch(day->day.status().equals("ABSENT"))?"NO_CONFIRMED_HISTORY":"INCOMPLETE_HISTORY";
  String attendanceReason=null;
  if(range.complete()) {
   var attendancePort=attendance.getIfAvailable();
   if(attendancePort==null) attendanceReason="ATTENDANCE_SOURCE_NOT_CONNECTED";
   else {
    var snapshot=attendancePort.read(from,to);
    if(snapshot==null) throw new StatisticsSourceException("Attendance snapshot required");
    if(!snapshot.available()) attendanceReason=snapshot.reason()==null?"ATTENDANCE_INCOMPLETE":snapshot.reason();
    else {
     record WorkerDate(UUID worker,LocalDate date) { }
     var seen=new HashSet<String>(); var days=new HashSet<WorkerDate>();
     for(var row:snapshot.shifts()) {
      if(!seen.add(row.id())||row.date().isBefore(from)||row.date().isAfter(to)) throw new StatisticsSourceException("Invalid attendance scope");
      days.add(new WorkerDate(row.workerId(),row.date()));
     }
     if(selected.stream().anyMatch(row->!days.contains(new WorkerDate(row.workerId(),row.date())))) attendanceReason="SALES_WITHOUT_VERIFIED_ATTENDANCE";
    }
   }
  }
  var ids=new TreeSet<UUID>(); ids.addAll(sales.keySet()); ids.addAll(targets.keySet()); if(worker!=null) { ids.clear(); ids.add(worker); }
  var rows=new ArrayList<Row>();
  for(var id:ids) {
   var observed=sales.getOrDefault(id,List.of()); var goal=targets.get(id);
   BigDecimal amount=coverageReason!=null||observed.isEmpty()?null:observed.stream().map(row->category==SalesTargetCategory.BASKET?row.basketCop():row.fuelGallons()).reduce(BigDecimal.ZERO,BigDecimal::add);
   String reason=coverageReason!=null?coverageReason:observed.isEmpty()?"NO_RECORDED_SELLER_CLOSES":observed.stream().anyMatch(row->(category==SalesTargetCategory.BASKET?row.basketCop():row.fuelGallons()).signum()<0)?"ADJUSTMENT_POLICY_REQUIRED":goal==null?"TARGET_NOT_APPROVED_FOR_EXACT_SCOPE":goal.amount().signum()==0?"ZERO_TARGET":attendanceReason;
   var ratio=reason==null?ExactFraction.of(amount).divide(ExactFraction.of(goal.amount())):null;
   rows.add(new Row(id,amount,goal==null?null:goal.amount(),ratio,percent(ratio,scale),reason==null?"AVAILABLE":"UNAVAILABLE",reason,goal==null?null:goal.source()));
  }
  rows.sort(Comparator.comparing(Row::ratio,Comparator.nullsLast(Comparator.reverseOrder())).thenComparing(Row::workerId));
  var global=global(from,to,category,worker,code,coverageReason,range,scale);
  String reason=coverageReason!=null?coverageReason:port==null?"APPROVAL_SOURCE_NOT_CONNECTED":rows.isEmpty()?"NO_RECORDED_SELLER_CLOSES":null;
  String state=reason!=null?"UNAVAILABLE":rows.stream().allMatch(row->row.reason()==null)?"AVAILABLE":rows.stream().anyMatch(row->row.reason()==null)?"PARTIAL":"UNAVAILABLE";
  if(reason==null&&!"AVAILABLE".equals(state)) reason=attendanceReason!=null?attendanceReason:"INCOMPLETE_OR_UNAPPROVED_TARGETS";
  return new Report(from,to,unit,state,reason,range.coverage(),attendanceReason,global,List.copyOf(rows));
 }
 private Global global(LocalDate from,LocalDate to,SalesTargetCategory category,UUID worker,String code,String historyReason,ConfirmedSalesQuery.Range range,int scale) {
  if(worker!=null||code!=null) return new Global(null,null,null,null,"GLOBAL_TARGET_NOT_EQUIVALENT_TO_FILTER",null);
  SalesTargetPeriod period=null;
  if(from.getDayOfMonth()==1&&YearMonth.from(from).equals(YearMonth.from(to))&&to.equals(YearMonth.from(from).atEndOfMonth())) period=SalesTargetPeriod.monthly(from.getYear(),from.getMonthValue());
  else if(from.equals(LocalDate.of(from.getYear(),1,1))&&to.equals(LocalDate.of(from.getYear(),12,31))) period=SalesTargetPeriod.annual(from.getYear());
  var stored=period==null?Optional.<StoredSalesTarget>empty():configured.findByIdentity(new SalesTargetIdentity(period,category));
  var amount=historyReason==null?range.sales().stream().map(row->category==SalesTargetCategory.BASKET?row.basketCop():row.fuelGallons()).reduce(BigDecimal.ZERO,BigDecimal::add):null;
  String reason=historyReason!=null?historyReason:stored.isEmpty()?"NO_GLOBAL_TARGET_FOR_EXACT_PERIOD":range.sales().stream().anyMatch(row->(category==SalesTargetCategory.BASKET?row.basketCop():row.fuelGallons()).signum()<0)?"ADJUSTMENT_POLICY_REQUIRED":stored.get().target().value().signum()==0?"ZERO_TARGET":null;
  var ratio=reason==null?ExactFraction.of(amount).divide(ExactFraction.of(stored.get().target().value())):null;
  return new Global(amount,stored.map(row->row.target().value()).orElse(null),ratio,percent(ratio,scale),reason,stored.map(StoredSalesTarget::revision).orElse(null));
 }
 private static BigDecimal percent(ExactFraction ratio,int scale) { return ratio==null?null:new BigDecimal(ratio.numerator()).multiply(BigDecimal.valueOf(100)).divide(new BigDecimal(ratio.denominator()),scale,RoundingMode.HALF_EVEN); }
}
