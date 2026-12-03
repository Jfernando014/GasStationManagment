package com.edu.unicauca.gasstation.backend.sales.api;
import com.edu.unicauca.gasstation.backend.sales.IndividualTargetApprovalPort;
import com.edu.unicauca.gasstation.backend.sales.application.*;
import com.edu.unicauca.gasstation.backend.sales.domain.models.SalesTargetCategory;
import java.time.LocalDate;
import java.util.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
@RestController @RequestMapping("/api/v1/sales/targets") @RequiredArgsConstructor
public class TargetPlanningController {
 private final TargetProjectionService projections;
 private final SalesTargetComplianceService compliance;
 private final org.springframework.beans.factory.ObjectProvider<IndividualTargetApprovalPort> registry;
 public record ApprovedTargets(String state,String reason,List<IndividualTargetApprovalPort.Approval> targets) { }
 @GetMapping("/individual") public ApprovedTargets individual(@RequestParam LocalDate from,@RequestParam LocalDate to,@RequestParam IndividualTargetApprovalPort.Measure measure,@RequestParam(required=false) String workedCode,Authentication auth) {
  SalesAdminAuthorization.requireAdmin(auth); com.edu.unicauca.gasstation.backend.sales.domain.calculation.StatisticsPeriod.validate(from,to,2);
  var port=registry.getIfAvailable(); if(port==null) return new ApprovedTargets("UNAVAILABLE","APPROVAL_SOURCE_NOT_CONNECTED",List.of());
  var found=port.read(from,to,measure,workedCode); return new ApprovedTargets(found.isEmpty()?"NO_APPROVED_TARGETS":"APPROVED",found.isEmpty()?"NO_APPROVED_TARGET_FOR_EXACT_SCOPE":null,found);
 }
 public record ApprovalRequest(@Min(1) long profileId,@NotNull TargetProjectionService.Source source,
    @NotNull LocalDate from,@NotNull LocalDate to,String workedCode,@Min(0) @Max(12) int outputScale,
    @NotNull @Min(0) Long expectedRevision,UUID workerId,@AssertTrue boolean approved,@NotBlank @Size(max=200) String reason) { }
 @GetMapping("/{id}/distribution/view")
 public TargetProjectionService.View view(@PathVariable long id,@RequestParam long profileId,@RequestParam TargetProjectionService.Source source,
    @RequestParam(required=false) LocalDate from,@RequestParam(required=false) LocalDate to,@RequestParam(required=false) String workedCode,
    @RequestParam(defaultValue="2") int outputScale,Authentication auth) {
  SalesAdminAuthorization.requireAdmin(auth); return projections.project(id,profileId,source,from,to,workedCode,outputScale);
 }
 @PostMapping("/{id}/distribution/approvals")
 public ApprovedTargets approve(@PathVariable long id,@Valid @RequestBody ApprovalRequest input,Authentication auth) {
  SalesAdminAuthorization.requireAdmin(auth); return new ApprovedTargets("APPROVED",null,projections.approve(id,input.profileId(),input.source(),input.from(),input.to(),input.workedCode(),input.outputScale(),input.expectedRevision(),input.workerId(),input.approved(),input.reason(),auth.getName()));
 }
 @GetMapping("/compliance")
 public SalesTargetComplianceService.Report compliance(@RequestParam LocalDate from,@RequestParam LocalDate to,@RequestParam SalesTargetCategory category,
   @RequestParam(required=false) UUID workerId,@RequestParam(required=false) String workedCode,@RequestParam(defaultValue="2") int outputScale,Authentication auth) {
  SalesAdminAuthorization.requireAdmin(auth); return compliance.read(from,to,category,workerId,workedCode,outputScale);
 }
}
