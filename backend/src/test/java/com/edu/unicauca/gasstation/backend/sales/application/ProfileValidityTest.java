package com.edu.unicauca.gasstation.backend.sales.application;

import com.edu.unicauca.gasstation.backend.sales.SalesTargetDistributionTestData;
import com.edu.unicauca.gasstation.backend.sales.domain.repositories.DistributionProfileRepository;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class ProfileValidityTest {
    @Test void aSecondProfileCannotSilentlyReplaceHistoricalParameters() {
        var repository = mock(DistributionProfileRepository.class);
        var profile = SalesTargetDistributionTestData.workbook();
        when(repository.findLatest()).thenReturn(Optional.of(new DistributionProfileRepository.StoredProfile(1,profile,Instant.EPOCH)));
        var service = new SalesDistributionService(repository,null,null,null);
        assertThatThrownBy(() -> service.register(profile)).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("vigencia");
        verify(repository,never()).register(any());
    }
    @Test void firstProfileCanStillBeRegisteredExplicitly() {
        var repository = mock(DistributionProfileRepository.class);
        var profile = SalesTargetDistributionTestData.workbook();
        var stored = new DistributionProfileRepository.StoredProfile(1,profile,Instant.EPOCH);
        when(repository.findLatest()).thenReturn(Optional.empty());
        when(repository.register(profile)).thenReturn(stored);
        assertThat(new SalesDistributionService(repository,null,null,null).register(profile)).isEqualTo(stored);
    }
}
