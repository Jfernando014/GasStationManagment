package com.edu.unicauca.gasstation.backend.statistics.api;

import com.edu.unicauca.gasstation.backend.statistics.infrastructure.persistence.PersistedSellerPerformanceParameters;
import com.edu.unicauca.gasstation.backend.statistics.infrastructure.persistence.PersistedSellerPerformanceParameters.*;
import com.edu.unicauca.gasstation.backend.statistics.domain.calculation.SellerPerformance.Window;
import java.time.LocalDate;
import java.util.Map;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/statistics/seller-performance/parameters")
public class SellerPerformanceParametersController {
    private final PersistedSellerPerformanceParameters parameters;
    public SellerPerformanceParametersController(PersistedSellerPerformanceParameters parameters) { this.parameters = parameters; }
    @GetMapping public Map<String, Object> read(@RequestParam LocalDate from, @RequestParam LocalDate to, Authentication auth) {
        SellerPerformanceController.requireAdmin(auth); return parameters.list(new Window(from,to));
    }
    @PostMapping("/targets") @ResponseStatus(org.springframework.http.HttpStatus.CREATED)
    public Map<String, Object> target(@RequestBody TargetInput input, Authentication auth) { SellerPerformanceController.requireAdmin(auth); return parameters.registerTarget(input,auth.getName()); }
    @PostMapping("/multipliers") @ResponseStatus(org.springframework.http.HttpStatus.CREATED)
    public Map<String, Object> multiplier(@RequestBody MultiplierInput input, Authentication auth) { SellerPerformanceController.requireAdmin(auth); return parameters.registerMultiplier(input,auth.getName()); }
    @PostMapping("/classifications") @ResponseStatus(org.springframework.http.HttpStatus.CREATED)
    public Map<String, Object> classification(@RequestBody ClassificationInput input, Authentication auth) { SellerPerformanceController.requireAdmin(auth); return parameters.registerClassification(input,auth.getName()); }
}
