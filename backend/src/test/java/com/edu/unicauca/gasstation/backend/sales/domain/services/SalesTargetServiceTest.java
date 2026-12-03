package com.edu.unicauca.gasstation.backend.sales.domain.services;

import com.edu.unicauca.gasstation.backend.sales.SalesTargetTestData;
import com.edu.unicauca.gasstation.backend.sales.domain.repositories.SalesTargetRepository;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SalesTargetServiceTest {
    @Mock SalesTargetRepository repository;
    @InjectMocks SalesTargetService service;

    @Test void annualTargetIsLockedEvenWithAnExplicitReviewReason() {
        when(repository.findById(1L)).thenReturn(Optional.of(SalesTargetTestData.stored(SalesTargetTestData.fuel(null,"100"))));
        assertThatThrownBy(() -> service.update(1L,0,new java.math.BigDecimal("120"),new java.math.BigDecimal("150"),"admin","Revision solicitada"))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("HU-14");
        verify(repository,never()).update(any(),anyLong(),any(),anyString(),anyString());
    }

    @Test
    void registersExactValueWithoutNormalizingIt() {
        var target = SalesTargetTestData.fuel(8, "1.2300000000000");
        var stored = SalesTargetTestData.stored(target);
        when(repository.register(target)).thenReturn(stored);
        assertThat(service.register(target)).isSameAs(stored);
        verify(repository).register(target);
        assertThat(target.value().scale()).isEqualTo(13);
    }

    @ParameterizedTest
    @ValueSource(strings = {"1E18", "1E-13"})
    void rejectsUnrepresentableValuesBeforeAnyRepositoryCall(String value) {
        assertThatThrownBy(() -> service.register(SalesTargetTestData.fuel(null, value)))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(repository);
    }

    @Test
    void rejectsNullBeforeAnyRepositoryCall() {
        assertThatThrownBy(() -> service.register(null)).isInstanceOf(NullPointerException.class);
        verifyNoInteractions(repository);
    }
}
