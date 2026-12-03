package com.edu.unicauca.gasstation.backend.sales.domain.repositories;

import com.edu.unicauca.gasstation.backend.sales.domain.calculation.DistributionProfile;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Optional;

public interface DistributionProfileRepository {
    StoredProfile register(DistributionProfile profile);
    StoredProfile register(DistributionProfile profile, YearMonth effectiveFrom);
    Optional<StoredProfile> findEffective(YearMonth month);
    Optional<StoredProfile> findById(long id);
    java.util.List<StoredProfile> findAll();
    /** The most recently registered profile, if any. */
    Optional<StoredProfile> findLatest();
    record StoredProfile(long id, DistributionProfile profile, Instant createdAt, LocalDate effectiveFromMonth) {
        public StoredProfile(long id, DistributionProfile profile, Instant createdAt) {
            this(id, profile, createdAt, null);
        }
    }
}
