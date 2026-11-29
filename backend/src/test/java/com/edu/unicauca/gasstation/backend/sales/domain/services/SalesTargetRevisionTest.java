package com.edu.unicauca.gasstation.backend.sales.domain.services;
import com.edu.unicauca.gasstation.backend.sales.domain.models.*;
import com.edu.unicauca.gasstation.backend.sales.domain.repositories.SalesTargetRepository;
import com.edu.unicauca.gasstation.backend.sales.exception.SalesTargetRevisionConflictException;
import com.edu.unicauca.gasstation.backend.sales.infrastructure.persistence.adapters.SalesTargetRepositoryAdapter;
import com.edu.unicauca.gasstation.backend.sales.infrastructure.persistence.entities.SalesTargetEntity;
import com.edu.unicauca.gasstation.backend.sales.infrastructure.persistence.mappers.SalesTargetPersistenceMapper;
import com.edu.unicauca.gasstation.backend.sales.infrastructure.persistence.repositories.JpaSalesTargetRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import jakarta.persistence.*;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
class SalesTargetRevisionTest {
 @Test void configurationUpdatesPreserveIdentityAndRequireAuditableMetadata() {
  var repository=mock(SalesTargetRepository.class);var service=new SalesTargetService(repository);
  var target=new SalesTarget(new SalesTargetIdentity(SalesTargetPeriod.annual(2026),SalesTargetCategory.BASKET),BigDecimal.TEN,SalesTargetUnit.COP,BigDecimal.TEN);
  when(repository.findById(1L)).thenReturn(Optional.of(new StoredSalesTarget(1L,target,Instant.EPOCH,2)));
  assertThatThrownBy(()->service.update(1L,2,BigDecimal.ONE,null,"admin","TEST ONLY")).isInstanceOf(IllegalArgumentException.class);
  service.update(1L,2,BigDecimal.ONE,BigDecimal.TEN,"admin","TEST ONLY");
  var capture=org.mockito.ArgumentCaptor.forClass(SalesTarget.class);
  verify(repository).update(eq(1L),eq(2L),capture.capture(),eq("admin"),eq("TEST ONLY"));
  assertThat(capture.getValue().identity()).isEqualTo(target.identity());assertThat(capture.getValue().unit()).isEqualTo(SalesTargetUnit.COP);
  verify(repository,never()).register(any());
 }
 @Test void repositoryAuditsOldValuesAndRejectsStaleVersionsBeforeAnUpdate() {
  var repository=mock(JpaSalesTargetRepository.class);var entityManager=mock(EntityManager.class);
  var mapper=new SalesTargetPersistenceMapper();var adapter=new SalesTargetRepositoryAdapter(repository,mapper,entityManager);
  var target=new SalesTarget(new SalesTargetIdentity(SalesTargetPeriod.monthly(2026,8),SalesTargetCategory.FUEL_AGGREGATE),BigDecimal.TEN,SalesTargetUnit.GALLONS);
  var entity=mapper.toEntity(target);entity.setId(1L);entity.setRevision(2);entity.setCreatedAt(Instant.EPOCH);
  when(repository.findLockedById(1L)).thenReturn(Optional.of(entity));
  var changed=new SalesTarget(target.identity(),new BigDecimal("11"),target.unit());
  assertThatThrownBy(()->adapter.update(1L,1,changed,"admin","TEST ONLY")).isInstanceOf(SalesTargetRevisionConflictException.class);
  verifyNoInteractions(entityManager);
  var query=mock(Query.class,RETURNS_SELF);when(entityManager.createNativeQuery(anyString())).thenReturn(query);
  when(repository.saveAndFlush(entity)).thenAnswer(call->{entity.setRevision(3);return entity;});
  var result=adapter.update(1L,2,changed,"admin","TEST ONLY");
  assertThat(result.revision()).isEqualTo(3);assertThat(result.target().value()).isEqualByComparingTo("11");
  verify(query).setParameter(3,BigDecimal.TEN);verify(query).setParameter(4,new BigDecimal("11"));verify(query).executeUpdate();
 }
}
