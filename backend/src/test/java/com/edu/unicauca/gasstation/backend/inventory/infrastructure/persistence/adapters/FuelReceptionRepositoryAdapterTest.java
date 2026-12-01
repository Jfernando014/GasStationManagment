package com.edu.unicauca.gasstation.backend.inventory.infrastructure.persistence.adapters;

import com.edu.unicauca.gasstation.backend.inventory.TankTestData;
import com.edu.unicauca.gasstation.backend.inventory.domain.models.FuelReception;
import com.edu.unicauca.gasstation.backend.inventory.domain.models.Tank;
import com.edu.unicauca.gasstation.backend.testsupport.HibernateSchemaJpaTestBase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

import static com.edu.unicauca.gasstation.backend.inventory.MeasurementTestData.reception;
import static org.assertj.core.api.Assertions.assertThat;

class FuelReceptionRepositoryAdapterTest extends HibernateSchemaJpaTestBase {

    private static final LocalDate AUG_1 = LocalDate.of(2026, 8, 1);
    private static final LocalDate AUG_5 = LocalDate.of(2026, 8, 5);
    private static final LocalDate AUG_6 = LocalDate.of(2026, 8, 6);
    private static final LocalDate AUG_10 = LocalDate.of(2026, 8, 10);

    @Autowired
    private FuelReceptionRepositoryAdapter adapter;

    @Autowired
    private TankRepositoryAdapter tankRepository;

    @Autowired
    private TestEntityManager entityManager;

    private Long tank1Id;
    private Long tank2Id;
    private FuelReception aug10Tank1;

    @BeforeEach
    void setUp() {
        // fuel_reception.tank_id tiene FK contra tank(id): los tanques deben existir antes.
        tank1Id = tankRepository.save(TankTestData.tank(null, "T1C1", "Tanque 1")).getId();
        tank2Id = tankRepository.save(TankTestData.tank(null, "T2C1", "Tanque 2")).getId();
        entityManager.flush();

        adapter.save(reception(null, tank1Id, AUG_1, "100"));
        adapter.save(reception(null, tank1Id, AUG_5, "200"));
        aug10Tank1 = adapter.save(reception(null, tank1Id, AUG_10, "300"));
        adapter.save(reception(null, tank2Id, AUG_6, "50"));
        entityManager.flush();
        entityManager.clear();
    }

    // ---------- save / findById ----------

    @Test
    void savePersistsAllTheFields() {
        Tank tank = tankRepository.save(TankTestData.tank(null, "T3C1", "Tanque 3"));
        FuelReception saved = adapter.save(reception(null, tank.getId(), AUG_5, "3970.50"));
        entityManager.flush();
        entityManager.clear();

        FuelReception found = adapter.findById(saved.getId()).orElseThrow();

        assertThat(found.getTankId()).isEqualTo(tank.getId());
        assertThat(found.getReceptionDate()).isEqualTo(AUG_5);
        assertThat(found.getGallons()).isEqualByComparingTo("3970.50");
        assertThat(found.getSupplier()).isEqualTo("Terpel");
        assertThat(found.getCreatedAt()).isEqualTo(AUG_5.atTime(8, 0));
    }

    @Test
    void savingAnExistingReceptionUpdatesIt() {
        FuelReception found = adapter.findById(aug10Tank1.getId()).orElseThrow();
        found.setGallons(new java.math.BigDecimal("999"));

        adapter.save(found);
        entityManager.flush();
        entityManager.clear();

        assertThat(adapter.findById(aug10Tank1.getId()).get().getGallons()).isEqualByComparingTo("999");
    }

    @Test
    void findByIdReturnsEmptyWhenTheReceptionDoesNotExist() {
        assertThat(adapter.findById(9999L)).isEmpty();
    }

    // ---------- search ----------

    /** The expected receptions are given by their day of August, in the order the search returns them. */
    @ParameterizedTest(name = "tanque {0}, desde {1}, hasta {2}: {3}")
    @CsvSource({
            "ANY,     ,           ,           10 6 5 1",
            "FIRST,   ,           ,           10 5 1",
            "ANY,     2026-08-05, 2026-08-06, 6 5",
            "ANY,     2026-08-06, ,           10 6",
            "ANY,     ,           2026-08-05, 5 1",
            "FIRST,   2026-08-05, ,           10 5",
            "UNKNOWN, ,           ,"})
    void searchFiltersByTankAndDatesWithTheMostRecentFirst(TankFilter tank, LocalDate from, LocalDate to,
                                                           String days) {
        List<LocalDate> expected = days == null ? List.of() : Arrays.stream(days.split(" "))
                .map(day -> LocalDate.of(2026, 8, Integer.parseInt(day)))
                .toList();

        assertThat(adapter.search(idOf(tank), from, to)).extracting(FuelReception::getReceptionDate)
                .containsExactlyElementsOf(expected);
    }

    @Test
    void receptionsOfTheSameDateComeNewestFirst() {
        Tank tank = tankRepository.save(TankTestData.tank(null, "T4C1", "Tanque 4"));
        FuelReception first = adapter.save(reception(null, tank.getId(), AUG_5, "10"));
        FuelReception second = adapter.save(reception(null, tank.getId(), AUG_5, "20"));
        entityManager.flush();
        entityManager.clear();

        assertThat(adapter.search(tank.getId(), null, null)).extracting(FuelReception::getId)
                .containsExactly(second.getId(), first.getId());
    }

    // ---------- sumGallonsAfter ----------

    @ParameterizedTest(name = "tanque {0}, después de {1}, sin la del día 10: {2} -> {3}")
    @CsvSource({
            "FIRST,   2026-08-01, false, 500",
            // strictly after the date
            "FIRST,   2026-08-05, false, 300",
            // the excluded reception is not added
            "FIRST,   2026-08-01, true,  200",
            // zero, not null, when there are no later receptions
            "FIRST,   2026-08-10, false, 0",
            "UNKNOWN, 2026-08-01, false, 0"})
    void sumGallonsAfterAddsTheReceptionsOfLaterDatesOfTheTank(TankFilter tank, LocalDate date,
                                                               boolean excludeTheLast, String expected) {
        Long excluded = excludeTheLast ? aug10Tank1.getId() : null;

        assertThat(adapter.sumGallonsAfter(idOf(tank), date, excluded)).isEqualByComparingTo(expected);
    }

    // ---------- sumGallonsAfterMeasurement ----------

    enum TankFilter { ANY, FIRST, SECOND, UNKNOWN }

    private Long idOf(TankFilter tank) {
        return switch (tank) {
            case ANY -> null;
            case FIRST -> tank1Id;
            case SECOND -> tank2Id;
            case UNKNOWN -> 9999L;
        };
    }

    private void saveReceptionCreatedAt(Long tankId, LocalDate date, String gallons, LocalDateTime createdAt) {
        FuelReception reception = reception(null, tankId, date, gallons);
        reception.setCreatedAt(createdAt);
        adapter.save(reception);
        entityManager.flush();
        entityManager.clear();
    }

    /** Receptions of tank 1 are registered at 08:00 of their date: Aug 1 (100), Aug 5 (200), Aug 10 (300). */
    @ParameterizedTest(name = "tanque {0}, medido el {1} a las {2}: {3}")
    @CsvSource({
            "FIRST,   2026-08-01, 2026-08-01T07:00,    600",
            // a reception of the same day registered before the measurement is already in it
            "FIRST,   2026-08-01, 2026-08-01T09:00,    500",
            // registered at the exact moment of the measurement: not counted; one second after it: counted
            "FIRST,   2026-08-01, 2026-08-01T08:00,    500",
            "FIRST,   2026-08-01, 2026-08-01T07:59:59, 600",
            // later dates count whatever the hour: the Aug 5 reception is in it, the Aug 10 one is not
            "FIRST,   2026-08-05, 2026-08-05T23:00,    300",
            // the receptions of other tanks are not added
            "SECOND,  2026-08-05, 2026-08-05T07:00,    50",
            "FIRST,   2026-08-06, 2026-08-06T07:00,    300",
            // zero, not null, when there is nothing after the measurement
            "FIRST,   2026-08-10, 2026-08-10T09:00,    0",
            "UNKNOWN, 2026-08-01, 2026-08-01T07:00,    0"})
    void sumAfterMeasurementAddsTheReceptionsThatItDoesNotShow(TankFilter tank, LocalDate date,
                                                               LocalDateTime measuredAt, String expected) {
        assertThat(adapter.sumGallonsAfterMeasurement(idOf(tank), date, measuredAt)).isEqualByComparingTo(expected);
    }

    @ParameterizedTest(name = "recepción del {0} registrada el {2}: {4}")
    @CsvSource({
            // the fuel arrived before the measurement of Aug 5, so the measurement already shows it
            "2026-08-04, 70, 2026-08-05T12:00, 2026-08-05T07:00, 500",
            // same date, registered later in the day: it counts
            "2026-08-05, 60, 2026-08-05T18:00, 2026-08-05T09:30, 360"})
    void sumAfterMeasurementLooksAtTheDateBeforeTheMomentOfRegistration(
            LocalDate date, String gallons, LocalDateTime createdAt, LocalDateTime measuredAt, String expected) {
        saveReceptionCreatedAt(tank1Id, date, gallons, createdAt);

        assertThat(adapter.sumGallonsAfterMeasurement(tank1Id, AUG_5, measuredAt)).isEqualByComparingTo(expected);
    }

    @Test
    void theDecimalsOfTheGallonsAreKept() {
        saveReceptionCreatedAt(tank1Id, LocalDate.of(2026, 8, 11), "12.34", LocalDate.of(2026, 8, 11).atTime(8, 0));
        saveReceptionCreatedAt(tank1Id, LocalDate.of(2026, 8, 12), "0.66", LocalDate.of(2026, 8, 12).atTime(8, 0));

        assertThat(adapter.sumGallonsAfterMeasurement(tank1Id, AUG_10, AUG_10.atTime(9, 0))).isEqualByComparingTo("13.00");
    }
}
