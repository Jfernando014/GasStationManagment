package com.edu.unicauca.gasstation.backend.statistics.infrastructure.adapters;
import com.edu.unicauca.gasstation.backend.sales.IndividualTargetApprovalPort;
import com.edu.unicauca.gasstation.backend.statistics.infrastructure.persistence.PersistedSellerPerformanceParameters;
import com.edu.unicauca.gasstation.backend.statistics.domain.calculation.SellerPerformance;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
@Component @RequiredArgsConstructor @Transactional(readOnly=true)
public class IndividualTargetApprovalAdapter implements IndividualTargetApprovalPort {
 private final PersistedSellerPerformanceParameters parameters;
 @Override @Transactional public void approve(List<Approval> targets,String actor) {
  for(var target:targets) parameters.registerTarget(new PersistedSellerPerformanceParameters.TargetInput(target.workerId(),target.from(),target.to(),SellerPerformance.Measure.valueOf(target.measure().name()),target.unit(),target.amount(),target.source(),target.workedCode()),actor);
 }
 @Override public List<Approval> read(LocalDate from,LocalDate to,Measure measure,String code) {
  return parameters.approvedTargets(new SellerPerformance.Window(from,to),SellerPerformance.Measure.valueOf(measure.name()),code).stream()
    .map(row->new Approval(row.workerId(),from,to,measure,measure==Measure.BASKET_COP?"COP":"GALLONS",row.amount(),code,row.source())).toList();
 }
}
