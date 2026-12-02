package com.edu.unicauca.gasstation.backend.sales.domain.repositories;

import com.edu.unicauca.gasstation.backend.sales.domain.models.*;
import java.util.List;
import java.util.Optional;

/** Configuration revisions preserve identity and never rewrite approved individual snapshots. */
public interface SalesTargetRepository {
    StoredSalesTarget register(SalesTarget target);
    StoredSalesTarget update(Long id,long expectedRevision,SalesTarget target,String actor,String reason);
    StoredSalesTarget lock(Long id);
    java.util.List<?> revisions(Long id);
    Optional<StoredSalesTarget> findById(Long id);
    Optional<StoredSalesTarget> findByIdentity(SalesTargetIdentity identity);
    List<StoredSalesTarget> findByYear(int year);
}
