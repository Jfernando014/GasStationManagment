package com.edu.unicauca.gasstation.backend.sales.application;

import com.edu.unicauca.gasstation.backend.sales.domain.calculation.*;
import com.edu.unicauca.gasstation.backend.sales.domain.repositories.DistributionProfileRepository;
import com.edu.unicauca.gasstation.backend.sales.domain.repositories.SalesAssignmentReadPort;
import org.springframework.beans.factory.ObjectProvider;
import com.edu.unicauca.gasstation.backend.sales.domain.repositories.DistributionProfileRepository.StoredProfile;
import com.edu.unicauca.gasstation.backend.sales.domain.services.SalesTargetService;
import com.edu.unicauca.gasstation.backend.sales.exception.SalesTargetNotFoundException;
import com.edu.unicauca.gasstation.backend.sales.infrastructure.adapters.PublicShiftCoverageResolver;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly=true)
public class SalesDistributionService {
    private final DistributionProfileRepository profiles;
    private final SalesTargetService targets;
    private final PublicShiftCoverageResolver coverage;
    private final ObjectProvider<SalesAssignmentReadPort> assignments;
    public List<StoredProfile> profiles() { return profiles.findAll(); }
    public DistributionCalculation.Result scheduled(long targetId, long profileId, int scale) {
        var target = targets.findById(targetId).orElseThrow(SalesTargetNotFoundException::new).target();
        var period = target.identity().period();
        if (period.isAnnual()) throw new IllegalArgumentException("A configured monthly target is required");
        var port = assignments.getIfAvailable();
        if (port == null) throw new IllegalStateException("SCHEDULE_SOURCE_NOT_CONNECTED");
        var rows = port.findAssignments(java.time.YearMonth.of(period.year(), period.month()));
        if (rows.isEmpty()) throw new IllegalArgumentException("NO_PERSISTED_ASSIGNMENTS");
        var result = calculate(targetId, profileId, scale, rows);
        return new DistributionCalculation.Result(result.target(), result.outputScale(), result.decimalPolicy(), result.parameterSource(),
                result.monthlyTotal(), result.allocations(), result.byDate(), result.byHour(), result.byWorker(), result.uncoveredHours(),
                "PERSISTED_SCHEDULE_WORKSHEET_DATES");
    }
    @Transactional
    public StoredProfile register(DistributionProfile profile) {
        if (profiles.findLatest().isPresent()) throw new IllegalArgumentException("La revisión del perfil requiere definir su vigencia. Se conserva el perfil actual para no recalcular metas históricas con parámetros nuevos.");
        return profiles.register(profile);
    }
    @Transactional
    public StoredProfile register(DistributionProfile profile, java.time.YearMonth effectiveFrom) {
        return effectiveFrom == null ? register(profile) : profiles.register(profile, effectiveFrom);
    }
    public StoredProfile findById(long id) { return profiles.findById(id).orElseThrow(SalesTargetNotFoundException::new); }
    public DistributionCalculation.Result calculate(long targetId, long profileId, int outputScale,
                                                    List<DistributionCalculation.Assignment> assignments) {
        var target=targets.findById(targetId).orElseThrow(SalesTargetNotFoundException::new);
        var profile=findById(profileId);
        var period=target.target().identity().period();
        if (period.isAnnual() || profiles.findEffective(java.time.YearMonth.of(period.year(), period.month()))
                .filter(active -> active.id() == profileId).isEmpty())
            throw new IllegalArgumentException("DISTRIBUTION_PROFILE_NOT_EFFECTIVE_FOR_MONTH");
        return new SalesTargetDistributionEngine().calculate(new DistributionCalculation.Input(target.target(),profile.profile(),
                coverage.resolve(assignments),outputScale));
    }
}
