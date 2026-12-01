package com.edu.unicauca.gasstation.backend.inventory.infrastructure.persistence.adapters;

import com.edu.unicauca.gasstation.backend.inventory.InspectionCategory;
import com.edu.unicauca.gasstation.backend.inventory.domain.models.Inspection;
import com.edu.unicauca.gasstation.backend.testsupport.HibernateSchemaJpaTestBase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.LocalDate;
import java.util.List;

import static com.edu.unicauca.gasstation.backend.inventory.InspectionTestData.inspection;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class InspectionRepositoryAdapterTest extends HibernateSchemaJpaTestBase {

    private static final LocalDate FEB_18 = LocalDate.of(2026, 2, 18);
    private static final LocalDate MAR_15 = LocalDate.of(2026, 3, 15);
    private static final LocalDate APR_10 = LocalDate.of(2026, 4, 10);
    private static final LocalDate MAY_12 = LocalDate.of(2026, 5, 12);
    private static final LocalDate SEP_15 = LocalDate.of(2026, 9, 15);
    private static final LocalDate OCT_10 = LocalDate.of(2026, 10, 10);
    private static final LocalDate FEB_18_2027 = LocalDate.of(2027, 2, 18);
    private static final LocalDate MAY_12_2027 = LocalDate.of(2027, 5, 12);

    @Autowired
    private InspectionRepositoryAdapter adapter;

    @Autowired
    private TestEntityManager entityManager;

    private Inspection onacMarch;

    @BeforeEach
    void setUp() {
        onacMarch = adapter.save(inspection(null, "CAL-ONAC-2026-08", InspectionCategory.ONAC,
                MAR_15, SEP_15));
        adapter.save(inspection(null, "CAL-ONAC-2026-09", InspectionCategory.ONAC, APR_10, OCT_10));
        adapter.save(inspection(null, "HERM-TK-2026-01", InspectionCategory.HERMETICIDAD,
                FEB_18, FEB_18_2027));
        adapter.save(inspection(null, "AMB-CRC-2026-01", InspectionCategory.AMBIENTAL,
                MAY_12, MAY_12_2027));
        entityManager.flush();
        entityManager.clear();
    }

    // ---------- save / findById ----------

    @Test
    void savePersistsAllTheFields() {
        Inspection saved = adapter.save(inspection(null, "BOMB-RED-2026-02", InspectionCategory.BOMBAS,
                MAR_15, SEP_15));
        entityManager.flush();
        entityManager.clear();

        Inspection found = adapter.findById(saved.getId()).orElseThrow();

        assertThat(found.getCode()).isEqualTo("BOMB-RED-2026-02");
        assertThat(found.getCategory()).isEqualTo(InspectionCategory.BOMBAS);
        assertThat(found.getTarget()).isEqualTo("Dispensador 1 y 2 (Mangueras 1 a 6)");
        assertThat(found.getDateExecuted()).isEqualTo(MAR_15);
        assertThat(found.getDateDue()).isEqualTo(SEP_15);
        assertThat(found.getCertifier()).isEqualTo("Metrología del Cauca SAS (ONAC 19-LAB-042)");
        assertThat(found.getToleranceMeasured()).isEqualTo("+3,8 mL (Límite ±15 mL)");
        assertThat(found.getCertDoc()).isEqualTo("CERT-ONAC-0812.pdf");
        assertThat(found.getCreatedAt()).isEqualTo(MAR_15.atTime(8, 0));
    }

    @Test
    void savingAnExistingInspectionUpdatesIt() {
        Inspection found = adapter.findById(onacMarch.getId()).orElseThrow();
        found.setToleranceMeasured("+4,2 mL (Límite ±15 mL)");

        adapter.save(found);
        entityManager.flush();
        entityManager.clear();

        assertThat(adapter.findById(onacMarch.getId()).get().getToleranceMeasured())
                .isEqualTo("+4,2 mL (Límite ±15 mL)");
    }

    @Test
    void findByIdReturnsEmptyWhenTheInspectionDoesNotExist() {
        assertThat(adapter.findById(9999L)).isEmpty();
    }

    // ---------- code ----------

    @Test
    void findByCodeReturnsTheInspection() {
        assertThat(adapter.findByCode("CAL-ONAC-2026-08")).get()
                .extracting(Inspection::getId).isEqualTo(onacMarch.getId());
        assertThat(adapter.findByCode("00000")).isEmpty();
    }

    @Test
    void existsByCodeChecksTheWholeLog() {
        assertThat(adapter.existsByCode("CAL-ONAC-2026-08")).isTrue();
        assertThat(adapter.existsByCode("00000")).isFalse();
    }

    @Test
    void existsByCodeAndIdNotIgnoresTheInspectionItself() {
        assertThat(adapter.existsByCodeAndIdNot("CAL-ONAC-2026-08", onacMarch.getId())).isFalse();
        assertThat(adapter.existsByCodeAndIdNot("CAL-ONAC-2026-08", 9999L)).isTrue();
    }

    @Test
    void theCodeIsUnique() {
        Inspection duplicate = inspection(null, "CAL-ONAC-2026-08", InspectionCategory.ONAC,
                MAR_15, SEP_15);

        assertThatThrownBy(() -> {
            adapter.save(duplicate);
            entityManager.flush();
        }).isInstanceOf(DataIntegrityViolationException.class);
    }

    // ---------- search ----------

    /** Filters by category and execution date, both limits included, with the nearest due date first. */
    @ParameterizedTest(name = "{0}, ejecutadas desde {1} hasta {2}: {3}")
    @CsvSource({
            ",       ,           ,           CAL-ONAC-2026-08 CAL-ONAC-2026-09 HERM-TK-2026-01 AMB-CRC-2026-01",
            "ONAC,   ,           ,           CAL-ONAC-2026-08 CAL-ONAC-2026-09",
            ",       2026-03-15, 2026-04-10, CAL-ONAC-2026-08 CAL-ONAC-2026-09",
            ",       2026-04-10, ,           CAL-ONAC-2026-09 AMB-CRC-2026-01",
            ",       ,           2026-04-10, CAL-ONAC-2026-08 CAL-ONAC-2026-09 HERM-TK-2026-01",
            "ONAC,   2026-04-10, ,           CAL-ONAC-2026-09",
            "BOMBAS, ,           ,",
            ",       2030-01-01, ,"})
    void searchFiltersByCategoryAndExecutionDate(InspectionCategory category, LocalDate from, LocalDate to,
                                                 String codes) {
        List<String> expected = codes == null ? List.of() : List.of(codes.split(" "));

        assertThat(adapter.search(category, from, to)).extracting(Inspection::getCode)
                .containsExactlyElementsOf(expected);
    }

    @Test
    void inspectionsOfTheSameDueDateComeNewestFirst() {
        Inspection first = adapter.save(inspection(null, "CAL-ONAC-2026-10", InspectionCategory.ONAC,
                MAY_12, SEP_15));
        Inspection second = adapter.save(inspection(null, "CAL-ONAC-2026-11", InspectionCategory.ONAC,
                MAY_12, SEP_15));
        entityManager.flush();
        entityManager.clear();

        assertThat(adapter.search(InspectionCategory.ONAC, MAY_12, MAY_12))
                .extracting(Inspection::getId)
                .containsExactly(second.getId(), first.getId());
    }
}
