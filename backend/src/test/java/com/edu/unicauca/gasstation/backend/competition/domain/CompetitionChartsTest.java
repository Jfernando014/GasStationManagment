package com.edu.unicauca.gasstation.backend.competition.domain;

import com.edu.unicauca.gasstation.backend.competition.domain.models.PriceObservation;
import com.edu.unicauca.gasstation.backend.competition.domain.repositories.ObservationRepository;
import com.edu.unicauca.gasstation.backend.competition.domain.services.MarketPriceService;
import com.edu.unicauca.gasstation.backend.inventory.FuelPriceQuery;
import com.edu.unicauca.gasstation.backend.inventory.FuelType;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class CompetitionChartsTest {
    private final ObservationRepository observations=mock(ObservationRepository.class);
    private final FuelPriceQuery own=mock(FuelPriceQuery.class);
    private final MarketPriceService service=new MarketPriceService(observations,own);
    private final Instant from=Instant.parse("2020-01-01T00:00:00Z"),to=from.plusSeconds(86400);

    @Test void missingPricesStayNullAndEmptyHistoryIsNotZero() {
        when(observations.findHistory(null,FuelType.MOTOR,from,to,0,200)).thenReturn(new ObservationRepository.History(List.of(),0,200,0));
        when(observations.findLatest(null,FuelType.MOTOR,to,false)).thenReturn(List.of());
        when(own.findEffectivePrice(any(),any())).thenReturn(Optional.empty());
        var result=service.charts(from,to,FuelType.MOTOR);
        assertThat(result.availability()).isEqualTo("NO_DATA");
        assertThat(result.series().getFirst().points()).allSatisfy(point->assertThat(point.value()).isNull());
    }

    @Test void equalTimestampUsesTheGreatestIdWithoutAveragingDuplicateObservations() {
        var first=new PriceObservation(1L,1L,FuelType.MOTOR,new BigDecimal("100"),from,from);
        var latest=new PriceObservation(2L,1L,FuelType.MOTOR,new BigDecimal("110"),from,from);
        when(observations.findHistory(null,FuelType.MOTOR,from,to,0,200)).thenReturn(new ObservationRepository.History(List.of(latest,first),0,200,2));
        when(observations.findLatest(null,FuelType.MOTOR,to,false)).thenReturn(List.of(latest));
        when(own.findEffectivePrice(any(),any())).thenReturn(Optional.empty());
        var result=service.charts(from,to,FuelType.MOTOR);
        assertThat(result.series()).filteredOn(row->row.chartType().equals("LINE")).singleElement().satisfies(row->{
            assertThat(row.points()).hasSize(1);
            assertThat(row.points().getFirst().value()).isEqualByComparingTo("110");
            assertThat(row.points().getFirst().observationId()).isEqualTo(2L);
        });
        assertThat(result.historyIncludesInactive()).isTrue();
    }
}
