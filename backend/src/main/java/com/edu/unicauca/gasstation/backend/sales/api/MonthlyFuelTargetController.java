package com.edu.unicauca.gasstation.backend.sales.api;
import com.edu.unicauca.gasstation.backend.inventory.FuelType;
import com.edu.unicauca.gasstation.backend.sales.application.MonthlyFuelTargetService;
import java.math.BigDecimal;
import java.util.List;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
@RestController @RequestMapping("/api/v1/sales/fuel-targets/monthly") @RequiredArgsConstructor
public class MonthlyFuelTargetController {
 private final MonthlyFuelTargetService service;
 public record Input(@NotNull @DecimalMin("0") BigDecimal amount,@NotBlank @Size(max=500) String source,@Min(0) Long expectedRevision) { }
 @GetMapping public List<MonthlyFuelTargetService.Target> list(@RequestParam int year,@RequestParam int month,Authentication auth) { SalesAdminAuthorization.requireAdmin(auth); return service.list(year,month); }
 @GetMapping("/status") public MonthlyFuelTargetService.Status status(@RequestParam int year,@RequestParam int month,Authentication auth) { SalesAdminAuthorization.requireAdmin(auth); return service.status(year,month); }
 @GetMapping("/{fuel}/history") public List<MonthlyFuelTargetService.Target> history(@PathVariable FuelType fuel,@RequestParam int year,@RequestParam int month,Authentication auth) { SalesAdminAuthorization.requireAdmin(auth); return service.history(year,month,fuel); }
 @PostMapping("/{fuel}") @ResponseStatus(org.springframework.http.HttpStatus.CREATED)
 public MonthlyFuelTargetService.Target create(@PathVariable FuelType fuel,@RequestParam int year,@RequestParam int month,@Valid @RequestBody Input input,Authentication auth) {
  SalesAdminAuthorization.requireAdmin(auth); if(input.expectedRevision()!=null) throw new IllegalArgumentException("Initial registration has no previous revision");
  return service.save(year,month,fuel,input.amount(),input.source(),null,auth.getName());
 }
 @PutMapping("/{fuel}") public MonthlyFuelTargetService.Target update(@PathVariable FuelType fuel,@RequestParam int year,@RequestParam int month,@Valid @RequestBody Input input,Authentication auth) {
  SalesAdminAuthorization.requireAdmin(auth); if(input.expectedRevision()==null) throw new IllegalArgumentException("Current revision required");
  return service.save(year,month,fuel,input.amount(),input.source(),input.expectedRevision(),auth.getName());
 }
}
