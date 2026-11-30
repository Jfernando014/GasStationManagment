package com.edu.unicauca.gasstation.backend.inventory.domain.models;

import com.edu.unicauca.gasstation.backend.inventory.InspectionCategory;
import com.edu.unicauca.gasstation.backend.inventory.InspectionStatus;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.time.LocalDate;
import java.util.stream.Stream;

import static com.edu.unicauca.gasstation.backend.inventory.InspectionTestData.inspection;
import static org.assertj.core.api.Assertions.assertThat;

class InspectionTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 8, 5);
    private static final LocalDate EXECUTED = LocalDate.of(2026, 2, 5);

    @ParameterizedTest(name = "vence en {0} días: {1}")
    @MethodSource("statusByDueDate")
    void computesTheStatusFromTheDaysLeftUntilTheDueDate(Integer daysLeft, InspectionStatus expected) {
        LocalDate dueDate = daysLeft == null ? null : TODAY.plusDays(daysLeft);
        Inspection inspection = inspection(1L, "CAL-ONAC-2026-08", InspectionCategory.ONAC, EXECUTED, dueDate);

        assertThat(inspection.statusOn(TODAY)).isEqualTo(expected);
    }

    static Stream<Arguments> statusByDueDate() {
        return Stream.of(
                Arguments.of(-1, InspectionStatus.VENCIDO),
                // about to expire on the due date and up to the last day of the warning window
                Arguments.of(0, InspectionStatus.PROXIMO),
                Arguments.of(Inspection.EXPIRING_SOON_DAYS, InspectionStatus.PROXIMO),
                Arguments.of(Inspection.EXPIRING_SOON_DAYS + 1, InspectionStatus.VIGENTE),
                // without a due date there is no status
                Arguments.of(null, null));
    }
}
