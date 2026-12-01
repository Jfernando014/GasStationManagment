package com.edu.unicauca.gasstation.backend.reports.application;

import static com.edu.unicauca.gasstation.backend.reports.ReportTestData.DATE;
import static com.edu.unicauca.gasstation.backend.reports.ReportTestData.liveDay;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.edu.unicauca.gasstation.backend.reports.domain.models.ReportDay;
import com.edu.unicauca.gasstation.backend.reports.domain.models.VariationReport;
import com.edu.unicauca.gasstation.backend.reports.exception.ReportNoDataException;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Tests the VARIACIÓN report construction and its no-data rule.
 *
 * @author javiersolanop777
 */
class VariationReportServiceTest {

    @Test
    void buildsTheVariationReportFromTheNormalizedDay() {
        ReportDataService data = new ReportDataService(null, null, null, null) {
            @Override
            public Optional<ReportDay> findDay(java.time.LocalDate date) {
                return Optional.of(liveDay());
            }
        };

        VariationReport report = new VariationReportService(data).build(DATE);

        assertEquals(DATE, report.date());
        assertEquals(ReportDay.Source.LIVE, report.source());
        assertEquals(1, report.variations().size());
        assertEquals(2, report.alertCount());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("daysWithoutData")
    void failsWithTheExactNoDataMessage(String situation, Optional<ReportDay> found) {
        ReportDataService data = new ReportDataService(null, null, null, null) {
            @Override
            public Optional<ReportDay> findDay(java.time.LocalDate date) {
                return found;
            }
        };

        ReportNoDataException exception = assertThrows(ReportNoDataException.class,
                () -> new VariationReportService(data).build(DATE));

        assertEquals("No hay información suficiente para generar el reporte de esta fecha", exception.getMessage());
    }

    static Stream<Arguments> daysWithoutData() {
        ReportDay day = liveDay();
        ReportDay withoutVariations = new ReportDay(day.date(), day.source(), day.totalGallons(),
                day.totalDelivered(), day.totalCash(), day.totalBasket(), day.totalDiscrepancy(),
                day.fuelSales(), day.vendors(), java.util.List.of(), day.cash(), day.alertCount());
        return Stream.of(
                Arguments.of("the day does not exist", Optional.empty()),
                Arguments.of("the day has no variations", Optional.of(withoutVariations)));
    }
}
