package com.edu.unicauca.gasstation.backend.inventory.infrastructure.persistence.adapters;

import com.edu.unicauca.gasstation.backend.inventory.domain.models.AutonomyThreshold;
import com.edu.unicauca.gasstation.backend.testsupport.MigratedSchemaJpaTestBase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.dao.DataIntegrityViolationException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AutonomyThresholdRepositoryAdapterTest extends MigratedSchemaJpaTestBase {

    private static final LocalDate AUG_1 = LocalDate.of(2026, 8, 1);
    private static final LocalDate SEP_1 = LocalDate.of(2026, 9, 1);

    @Autowired
    private AutonomyThresholdRepositoryAdapter adapter;

    @Autowired
    private TestEntityManager entityManager;

    @BeforeEach
    void setUp() {
        adapter.save(threshold(AUG_1, "5.0", "2.0"));
        adapter.save(threshold(SEP_1, "7.0", "3.0"));
        entityManager.flush();
        entityManager.clear();
    }

    @Test
    void savePersistsAllTheFields() {
        AutonomyThreshold saved = adapter.save(threshold(LocalDate.of(2026, 10, 1), "6.5", "2.5"));
        entityManager.flush();
        entityManager.clear();

        AutonomyThreshold found = adapter.findEffectiveOn(LocalDate.of(2026, 10, 1)).orElseThrow();

        assertThat(saved.getId()).isNotNull();
        assertThat(found.getId()).isEqualTo(saved.getId());
        assertThat(found.getValidFrom()).isEqualTo(LocalDate.of(2026, 10, 1));
        assertThat(found.getWarningDays()).isEqualByComparingTo("6.5");
        assertThat(found.getCriticalDays()).isEqualByComparingTo("2.5");
        assertThat(found.getCreatedAt()).isEqualTo(LocalDateTime.of(2026, 8, 5, 10, 0));
    }

    /** The latest threshold that is not after the date, which includes the validity date itself. */
    @ParameterizedTest(name = "el {0} rige el umbral del {1}")
    @CsvSource({
            "2026-08-31, 2026-08-01, 5.0",
            "2026-09-01, 2026-09-01, 7.0",
            // before the first validity there is none
            "2026-07-31,           ,    "})
    void findEffectiveOnReturnsTheThresholdInForceOnTheDate(LocalDate date, LocalDate validFrom, BigDecimal warning) {
        Optional<AutonomyThreshold> found = adapter.findEffectiveOn(date);

        assertThat(found.map(AutonomyThreshold::getValidFrom)).isEqualTo(Optional.ofNullable(validFrom));
        found.ifPresent(threshold -> assertThat(threshold.getWarningDays()).isEqualByComparingTo(warning));
    }

    @Test
    void existsByValidFromTellsIfTheDateIsTaken() {
        assertThat(adapter.existsByValidFrom(AUG_1)).isTrue();
        assertThat(adapter.existsByValidFrom(LocalDate.of(2026, 8, 2))).isFalse();
    }

    @Test
    void findAllReturnsTheMostRecentValidityFirst() {
        assertThat(adapter.findAll()).extracting(AutonomyThreshold::getValidFrom).containsExactly(SEP_1, AUG_1);
    }

    @ParameterizedTest(name = "desde {0}, aviso {1}, crítico {2}")
    @CsvSource({
            // another threshold with the same validity date
            "2026-08-01, 9.0, 4.0",
            // a critical threshold that is not lower than the warning
            "2026-11-01, 2.0, 5.0"})
    void theDatabaseRejectsAThresholdThatBreaksItsRules(LocalDate validFrom, String warning, String critical) {
        assertThatThrownBy(() -> adapter.save(threshold(validFrom, warning, critical)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private AutonomyThreshold threshold(LocalDate validFrom, String warning, String critical) {
        AutonomyThreshold threshold = new AutonomyThreshold();
        threshold.setValidFrom(validFrom);
        threshold.setWarningDays(new BigDecimal(warning));
        threshold.setCriticalDays(new BigDecimal(critical));
        threshold.setCreatedAt(LocalDateTime.of(2026, 8, 5, 10, 0));
        return threshold;
    }
}
