package com.edu.unicauca.gasstation.backend.sales.application;
import com.edu.unicauca.gasstation.backend.sales.IndividualTargetApprovalPort;
import com.edu.unicauca.gasstation.backend.sales.domain.calculation.*;
import com.edu.unicauca.gasstation.backend.sales.domain.calculation.DistributionCalculation.*;
import com.edu.unicauca.gasstation.backend.sales.domain.repositories.*;
import com.edu.unicauca.gasstation.backend.sales.domain.services.SalesTargetService;
import com.edu.unicauca.gasstation.backend.sales.domain.models.*;
import com.edu.unicauca.gasstation.backend.sales.exception.*;
import com.edu.unicauca.gasstation.backend.sales.infrastructure.adapters.PublicShiftCoverageResolver;
import com.edu.unicauca.gasstation.backend.shifts.daystaff.DayStaffQuery;
import java.time.*;
import java.math.BigDecimal;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
@Service @RequiredArgsConstructor @Transactional(readOnly=true,isolation=org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
public class TargetProjectionService {
 public enum Source { PLANNED,EFFECTIVE }
 private final SalesTargetService targets;
 private final DistributionProfileRepository profiles;
 private final ObjectProvider<SalesAssignmentReadPort> assignments;
 private final PublicShiftCoverageResolver plannedCoverage;
 private final DayStaffQuery staff;
 private final ObjectProvider<IndividualTargetApprovalPort> approvals;
 public record ShiftTotal(UUID workerId,String workedCode,boolean support,Totals totals) { }
 public record View(String state,String reason,long targetId,long revision,long profileId,Source source,LocalDate from,LocalDate to,String workedCode,
                    String unit,Totals total,Map<LocalDate,Totals> byDate,Map<UUID,Totals> byWorker,List<ShiftTotal> byShift,List<HourKey> uncoveredHours,String parameterSource) { }
 public View project(long id,long profileId,Source source,LocalDate from,LocalDate to,String code,int scale) {
  Objects.requireNonNull(source,"source");
  if(scale<0||scale>12||id<=0||profileId<=0) throw new IllegalArgumentException("Valid target, profile and output scale required");
  var stored=targets.findById(id).orElseThrow(SalesTargetNotFoundException::new); var target=stored.target(); var period=target.identity().period();
  if(period.isAnnual()) throw new IllegalArgumentException("ANNUAL_TARGET_IS_NOT_A_MONTHLY_DISTRIBUTION");
  var month=YearMonth.of(period.year(),period.month());
  if(from==null) from=month.atDay(1); if(to==null) to=month.atEndOfMonth();
  if(to.isBefore(from)||!YearMonth.from(from).equals(month)||!YearMonth.from(to).equals(month)||code!=null&&code.isBlank()) throw new IllegalArgumentException("Explicit dates must belong to the target month; no partial-week rule is inferred");
  var profile=profiles.findById(profileId).orElseThrow(SalesTargetNotFoundException::new);
  if(profiles.findEffective(month).filter(active -> active.id()==profileId).isEmpty())
   return missing(stored,profileId,source,from,to,code,"DISTRIBUTION_PROFILE_NOT_EFFECTIVE_FOR_MONTH");
  try {
   List<Coverage> coverage;
   boolean missingScheduleDates = false;
   if(source==Source.EFFECTIVE) coverage=EffectiveDistributionCoverage.resolve(month.atDay(1),month.atEndOfMonth(),staff.getDayStaff(month.atDay(1),month.atEndOfMonth()));
   else {
    var port=assignments.getIfAvailable(); if(port==null) return missing(stored,profileId,source,from,to,code,"SCHEDULE_SOURCE_NOT_CONNECTED");
    var rows=port.findAssignments(month); if(rows.isEmpty()) return missing(stored,profileId,source,from,to,code,"NO_PERSISTED_ASSIGNMENTS");
    missingScheduleDates = rows.stream().map(Assignment::date).distinct().count() != month.lengthOfMonth();
    coverage=plannedCoverage.resolve(rows);
   }
   var result=new SalesTargetDistributionEngine().calculate(new Input(target,profile.profile(),coverage,scale));
   record WorkerDate(LocalDate date,UUID worker) { }
   var byAssignment=new HashMap<WorkerDate,Assignment>(); coverage.forEach(row->byAssignment.put(new WorkerDate(row.assignment().date(),row.assignment().workerId()),row.assignment()));
   var byDate=new TreeMap<LocalDate,Totals>(); var byWorker=new TreeMap<UUID,Totals>();
   record ShiftKey(UUID worker,String code,boolean support) { }
   var byShift=new LinkedHashMap<ShiftKey,Totals>(); Totals total=new Totals(BigDecimal.ZERO,BigDecimal.ZERO);
   for(var row:result.allocations()) {
    var assignment=byAssignment.get(new WorkerDate(row.date(),row.workerId()));
    if(row.date().isBefore(from)||row.date().isAfter(to)||code!=null&&!code.equals(assignment.shiftCode())) continue;
    var amount=new Totals(row.official(),row.reference()); total=total.add(amount);
    byDate.merge(row.date(),amount,Totals::add); byWorker.merge(row.workerId(),amount,Totals::add);
    byShift.merge(new ShiftKey(row.workerId(),assignment.shiftCode(),assignment.support()),amount,Totals::add);
   }
   if(byWorker.isEmpty()) return missing(stored,profileId,source,from,to,code,"NO_ASSIGNMENTS_FOR_EXACT_SCOPE");
   String state=missingScheduleDates?"PARTIAL_PROJECTION":"PROJECTION";
   String reason=missingScheduleDates?"INCOMPLETE_PERSISTED_SCHEDULE"
           :result.uncoveredHours().isEmpty()?null:"UNCOVERED_WEIGHTED_HOURS_REDISTRIBUTED";
   return new View(state,reason,id,stored.revision(),profileId,source,from,to,code,target.unit().name(),total,Collections.unmodifiableMap(byDate),Collections.unmodifiableMap(byWorker),byShift.entrySet().stream().map(row->new ShiftTotal(row.getKey().worker(),row.getKey().code(),row.getKey().support(),row.getValue())).toList(),result.uncoveredHours(),result.parameterSource());
  } catch(IllegalArgumentException unresolved) { return missing(stored,profileId,source,from,to,code,unresolved.getMessage()); }
 }
 private View missing(StoredSalesTarget target,long profile,Source source,LocalDate from,LocalDate to,String code,String reason) {
  return new View("UNAVAILABLE",reason,target.id(),target.revision(),profile,source,from,to,code,target.target().unit().name(),null,Map.of(),Map.of(),List.of(),List.of(),null);
 }
 @Transactional(isolation=org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
 public List<IndividualTargetApprovalPort.Approval> approve(long id,long profile,Source source,LocalDate from,LocalDate to,String code,int scale,long expectedRevision,UUID worker,boolean approved,String reason,String actor) {
  if(!approved||reason==null||reason.isBlank()||reason.length()>200) throw new IllegalArgumentException("Explicit approval and source (up to 200 chars) required");
  var target=targets.lock(id); if(target.revision()!=expectedRevision) throw new SalesTargetRevisionConflictException();
  var view=project(id,profile,source,from,to,code,scale);
  if(!"PROJECTION".equals(view.state())) throw new IllegalArgumentException("Only a complete projection can be explicitly approved: "+view.reason());
  var port=approvals.getIfAvailable(); if(port==null) throw new IllegalArgumentException("APPROVAL_SOURCE_NOT_CONNECTED");
  var measure=target.target().identity().category()==SalesTargetCategory.BASKET?IndividualTargetApprovalPort.Measure.BASKET_COP:IndividualTargetApprovalPort.Measure.FUEL_GALLONS;
  var selected=view.byWorker().entrySet().stream().filter(row->worker==null||worker.equals(row.getKey())).map(row->new IndividualTargetApprovalPort.Approval(row.getKey(),view.from(),view.to(),measure,view.unit(),row.getValue().official(),code,
    "APPROVED; TARGET:"+id+"; REVISION:"+expectedRevision+"; PROFILE:"+profile+"; SOURCE:"+source+"; EXACT_ALLOCATION_WINDOW; "+reason)).toList();
  if(selected.isEmpty()) throw new IllegalArgumentException("No projected worker amounts for this exact scope");
  port.approve(selected,actor); return selected;
 }
}
