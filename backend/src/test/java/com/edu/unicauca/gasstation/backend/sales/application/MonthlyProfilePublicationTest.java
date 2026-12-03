package com.edu.unicauca.gasstation.backend.sales.application;

import com.edu.unicauca.gasstation.backend.sales.SalesTargetDistributionTestData;
import com.edu.unicauca.gasstation.backend.sales.SalesTargetTestData;
import com.edu.unicauca.gasstation.backend.sales.domain.calculation.DistributionCalculation;
import com.edu.unicauca.gasstation.backend.sales.domain.calculation.SalesTargetDistributionEngine;
import com.edu.unicauca.gasstation.backend.sales.infrastructure.persistence.adapters.DistributionProfileRepositoryAdapter;
import com.edu.unicauca.gasstation.backend.testsupport.MigratedSchemaJpaTestBase;
import java.time.YearMonth;
import java.time.ZoneId;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import static org.assertj.core.api.Assertions.*;

@Import(DistributionProfileRepositoryAdapter.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class MonthlyProfilePublicationTest extends MigratedSchemaJpaTestBase {
    @Autowired DistributionProfileRepositoryAdapter profiles;
    @Autowired JdbcTemplate jdbc;
    private final YearMonth future = YearMonth.now(ZoneId.of("America/Bogota")).plusMonths(2);

    @BeforeEach @AfterEach
    void emptyProfiles() {
        jdbc.execute("TRUNCATE TABLE sales_distribution_profiles, sales_distribution_hour_weights, sales_distribution_day_baselines, sales_distribution_support_codes");
    }

    @Test void publicationPreservesLegacyParametersAndHistoricalResultsWithoutUsingCreationDate() {
        var legacy = profiles.register(SalesTargetDistributionTestData.workbook());
        var month = YearMonth.of(2026, 8);
        var engine = new SalesTargetDistributionEngine();
        var before = engine.calculate(new DistributionCalculation.Input(SalesTargetTestData.fuel(8, "26920"),
                profiles.findEffective(month).orElseThrow().profile(), SalesTargetDistributionTestData.fullMonth(), 12));
        var original = SalesTargetDistributionTestData.workbook();
        var revised = new com.edu.unicauca.gasstation.backend.sales.domain.calculation.DistributionProfile(
                "Future revision", "Controlled validity test", original.hourlyWeights(), original.historicalDailyGallons(),
                original.supportShiftCodes(), original.referenceTitularShare(), original.referenceSupportShare(),
                original.referenceTitularShare(), original.referenceSupportShare());
        var next = profiles.register(revised, future);
        assertThat(next.effectiveFromMonth()).isEqualTo(future.atDay(1));
        assertThat(profiles.findEffective(month).orElseThrow()).isEqualTo(legacy);
        assertThat(profiles.findEffective(future.minusMonths(1)).orElseThrow().id()).isEqualTo(legacy.id());
        assertThat(profiles.findEffective(future).orElseThrow().id()).isEqualTo(next.id());
        assertThat(profiles.findEffective(future).orElseThrow().profile().titularShare()).isEqualByComparingTo("0.5");
        assertThat(profiles.findEffective(future.plusMonths(10)).orElseThrow().id()).isEqualTo(next.id());
        var after = engine.calculate(new DistributionCalculation.Input(SalesTargetTestData.fuel(8, "26920"),
                profiles.findEffective(month).orElseThrow().profile(), SalesTargetDistributionTestData.fullMonth(), 12));
        assertThat(after).isEqualTo(before);
        assertThat(profiles.findById(legacy.id()).orElseThrow()).isEqualTo(legacy);
    }

    @Test void publishedMonthsCannotBeReplacedOrInsertedBeforeTheLastPublication() {
        profiles.register(SalesTargetDistributionTestData.workbook(), future);
        assertThatThrownBy(() -> profiles.register(SalesTargetDistributionTestData.workbook(), future))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("última publicación");
        assertThatThrownBy(() -> profiles.register(SalesTargetDistributionTestData.workbook(), future.minusMonths(1)))
                .isInstanceOf(IllegalArgumentException.class);
        var later = profiles.register(SalesTargetDistributionTestData.workbook(), future.plusMonths(1));
        assertThat(profiles.findEffective(future.plusMonths(1)).orElseThrow().id()).isEqualTo(later.id());
        assertThat(profiles.findEffective(future.minusMonths(1))).isEmpty();
    }

    @Test void currentAndPastMonthsAndUndatedRevisionsAreRejected() {
        var current = YearMonth.now(ZoneId.of("America/Bogota"));
        for (var month : new YearMonth[]{current, current.minusMonths(1)})
            assertThatThrownBy(() -> profiles.register(SalesTargetDistributionTestData.workbook(), month))
                    .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("mes futuro");
        profiles.register(SalesTargetDistributionTestData.workbook());
        assertThatThrownBy(() -> profiles.register(SalesTargetDistributionTestData.workbook()))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("vigencia");
    }
}
