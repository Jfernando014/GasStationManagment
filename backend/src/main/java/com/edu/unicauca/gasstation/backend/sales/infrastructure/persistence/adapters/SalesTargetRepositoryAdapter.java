package com.edu.unicauca.gasstation.backend.sales.infrastructure.persistence.adapters;

import com.edu.unicauca.gasstation.backend.sales.domain.models.*;
import com.edu.unicauca.gasstation.backend.sales.domain.repositories.SalesTargetRepository;
import com.edu.unicauca.gasstation.backend.sales.domain.services.SalesTargetStoragePolicy;
import com.edu.unicauca.gasstation.backend.sales.exception.DuplicateSalesTargetException;
import com.edu.unicauca.gasstation.backend.sales.infrastructure.persistence.entities.SalesTargetEntity;
import com.edu.unicauca.gasstation.backend.sales.infrastructure.persistence.mappers.SalesTargetPersistenceMapper;
import com.edu.unicauca.gasstation.backend.sales.infrastructure.persistence.repositories.JpaSalesTargetRepository;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SalesTargetRepositoryAdapter implements SalesTargetRepository {
    private final JpaSalesTargetRepository repository;
    private final SalesTargetPersistenceMapper mapper;
    private final EntityManager entityManager;

    @Override
    @Transactional
    public StoredSalesTarget register(SalesTarget target) {
        // Defense for callers of the port that bypass the service.
        SalesTargetStoragePolicy.validate(target.value());
        if (target.maximumSale() != null) SalesTargetStoragePolicy.validate(target.maximumSale());
        try {
            SalesTargetEntity saved = repository.saveAndFlush(mapper.toEntity(target));
            // Read the database default timestamp and the stored numeric representation.
            entityManager.refresh(saved);
            return mapper.toDomain(saved);
        } catch (DataIntegrityViolationException ex) {
            for (Throwable cause = ex; cause != null; cause = cause.getCause()) {
                if (cause instanceof ConstraintViolationException violation
                        && "23505".equals(violation.getSQLState())
                        && ("uq_sales_targets_annual".equals(violation.getConstraintName())
                        || "uq_sales_targets_monthly".equals(violation.getConstraintName()))) {
                    throw new DuplicateSalesTargetException(target.identity(), ex);
                }
            }
            throw ex;
        }
    }

    @Override @Transactional
    public StoredSalesTarget lock(Long id) {
        return mapper.toDomain(repository.findLockedById(id).orElseThrow(com.edu.unicauca.gasstation.backend.sales.exception.SalesTargetNotFoundException::new));
    }
    @Override @Transactional
    public StoredSalesTarget update(Long id,long expectedRevision,SalesTarget target,String actor,String reason) {
        if(expectedRevision<0||actor==null||actor.isBlank()||actor.length()>120||reason==null||reason.isBlank()||reason.length()>500) throw new IllegalArgumentException("Valid revision and audit metadata required");
        SalesTargetStoragePolicy.validate(target.value());
        if(target.maximumSale()!=null) SalesTargetStoragePolicy.validate(target.maximumSale());
        var entity=repository.findLockedById(id).orElseThrow(com.edu.unicauca.gasstation.backend.sales.exception.SalesTargetNotFoundException::new);
        if(entity.getRevision()!=expectedRevision) throw new com.edu.unicauca.gasstation.backend.sales.exception.SalesTargetRevisionConflictException();
        if(!mapper.toDomain(entity).target().identity().equals(target.identity()) || entity.getUnit()!=target.unit()) throw new IllegalArgumentException("Target identity and unit cannot change");
        var previous=entity.getTargetValue(); var previousMaximum=entity.getMaximumSale();
        if(previous.compareTo(target.value())==0 && (previousMaximum==null ? target.maximumSale()==null : target.maximumSale()!=null && previousMaximum.compareTo(target.maximumSale())==0)) return mapper.toDomain(entity);
        // Audit the expected next revision before flushing the versioned entity, in the same transaction.
        entityManager.createNativeQuery("INSERT INTO sales_target_revision(target_id,revision,old_value,new_value,old_maximum,new_maximum,actor,reason) VALUES (?,?,?,?,?,?,?,?)")
            .setParameter(1,id).setParameter(2,expectedRevision+1).setParameter(3,previous).setParameter(4,target.value())
            .setParameter(5,previousMaximum).setParameter(6,target.maximumSale()).setParameter(7,actor).setParameter(8,reason).executeUpdate();
        entity.setTargetValue(target.value()); entity.setMaximumSale(target.maximumSale());
        repository.saveAndFlush(entity);
        return mapper.toDomain(entity);
    }
    public record Revision(long revision,java.math.BigDecimal previousValue,java.math.BigDecimal value,java.math.BigDecimal previousMaximum,java.math.BigDecimal maximum,String actor,String reason,java.time.Instant changedAt) { }
    @Override public java.util.List<Revision> revisions(Long id) {
        java.util.List<?> rows=entityManager.createNativeQuery("SELECT revision,old_value,new_value,old_maximum,new_maximum,actor,reason,changed_at FROM sales_target_revision WHERE target_id=? ORDER BY revision")
                .setParameter(1,id).getResultList();
        return rows.stream().map(raw->{ var row=(Object[])raw; var at=row[7];
            java.time.Instant instant=at instanceof java.time.Instant value?value:at instanceof java.time.OffsetDateTime value?value.toInstant():((java.sql.Timestamp)at).toInstant();
            return new Revision(((Number)row[0]).longValue(),(java.math.BigDecimal)row[1],(java.math.BigDecimal)row[2],(java.math.BigDecimal)row[3],(java.math.BigDecimal)row[4],(String)row[5],(String)row[6],instant);
        }).toList();
    }

    @Override
    public Optional<StoredSalesTarget> findById(Long id) {
        return repository.findById(id).map(mapper::toDomain);
    }

    @Override
    public Optional<StoredSalesTarget> findByIdentity(SalesTargetIdentity identity) {
        SalesTargetPeriod period = identity.period();
        Short month = period.month() == null ? null : period.month().shortValue();
        return repository.findByTargetYearAndTargetMonthAndCategory(period.year(), month, identity.category())
                .map(mapper::toDomain);
    }

    @Override
    public List<StoredSalesTarget> findByYear(int year) {
        return repository.findByTargetYearOrderByTargetMonthAscCategoryAsc(year).stream().map(mapper::toDomain).toList();
    }
}
