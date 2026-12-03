package com.edu.unicauca.gasstation.backend.sales.domain.services;

import com.edu.unicauca.gasstation.backend.sales.domain.models.*;
import com.edu.unicauca.gasstation.backend.sales.domain.repositories.SalesTargetRepository;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class SalesTargetService {
    private final SalesTargetRepository repository;

    @Transactional
    public StoredSalesTarget register(SalesTarget target) {
        Objects.requireNonNull(target, "target");
        SalesTargetStoragePolicy.validate(target.value());
        if (target.maximumSale() != null) SalesTargetStoragePolicy.validate(target.maximumSale());
        return repository.register(target);
    }

    @Transactional public StoredSalesTarget lock(Long id) { return repository.lock(id); }
    @Transactional public StoredSalesTarget update(Long id,long revision,java.math.BigDecimal amount,java.math.BigDecimal maximum,String actor,String reason) {
        if(revision<0 || actor==null || actor.isBlank() || actor.length()>120 || reason==null || reason.isBlank() || reason.length()>500) throw new IllegalArgumentException("Revision, actor and review reason required");
        var current=repository.findById(id).orElseThrow(com.edu.unicauca.gasstation.backend.sales.exception.SalesTargetNotFoundException::new).target();
        if(current.identity().period().isAnnual()) throw new IllegalArgumentException("La meta anual está bloqueada para este período (HU-14). No admite revisiones.");
        var target=new SalesTarget(current.identity(),amount,current.unit(),maximum);
        SalesTargetStoragePolicy.validate(amount); if(maximum!=null) SalesTargetStoragePolicy.validate(maximum);
        return repository.update(id,revision,target,actor,reason.trim());
    }
    @Transactional(readOnly=true) public java.util.List<?> revisions(Long id) { repository.findById(id).orElseThrow(com.edu.unicauca.gasstation.backend.sales.exception.SalesTargetNotFoundException::new); return repository.revisions(id); }

    @Transactional(readOnly = true)
    public Optional<StoredSalesTarget> findById(Long id) {
        return repository.findById(Objects.requireNonNull(id, "id"));
    }

    @Transactional(readOnly = true)
    public Optional<StoredSalesTarget> findByIdentity(SalesTargetIdentity identity) {
        return repository.findByIdentity(Objects.requireNonNull(identity, "identity"));
    }

    @Transactional(readOnly = true)
    public List<StoredSalesTarget> findByYear(int year) {
        return repository.findByYear(year);
    }
}
