package com.edu.unicauca.gasstation.backend.sales.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.edu.unicauca.gasstation.backend.sales.domain.models.HistoricalMigrationReport;
import com.edu.unicauca.gasstation.backend.sales.domain.models.HistoricalMigrationRow;
import com.edu.unicauca.gasstation.backend.sales.domain.models.HistoricalMigrationWorker;
import com.edu.unicauca.gasstation.backend.sales.domain.repositories.HistoricalMigrationPort;
import com.edu.unicauca.gasstation.backend.sales.infrastructure.migration.HistoricalMigrationParser;
import com.edu.unicauca.gasstation.backend.sales.infrastructure.migration.HistoricalMigrationTemplate;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class HistoricalMigrationServiceTest {

    private HistoricalMigrationPort port;
    private HistoricalMigrationService service;
    private UUID titularId;

    @BeforeEach
    void setUp() {
        port = mock(HistoricalMigrationPort.class);
        service = new HistoricalMigrationService(new HistoricalMigrationParser(), port);
        titularId = UUID.fromString("11111111-1111-1111-1111-111111111111");
    }

    @Test
    void importsEveryValidRowOfTheFile() {
        when(port.findWorkerByDocument("1234567890"))
                .thenReturn(Optional.of(new HistoricalMigrationWorker(titularId, "TITULAR")));
        when(port.findWorkerByDocument("0987654321"))
                .thenReturn(Optional.of(new HistoricalMigrationWorker(
                        UUID.fromString("22222222-2222-2222-2222-222222222222"), "APOYO")));
        when(port.findJournalConsecutive(LocalDate.of(2026, 9, 1))).thenReturn(Optional.empty());
        when(port.findJournalDateByConsecutive(317L)).thenReturn(Optional.empty());
        when(port.upsertJournal(any(), anyLong(), any())).thenReturn(42L);
        when(port.insertVendorClose(any())).thenReturn(true);

        HistoricalMigrationReport report = service.importFile("historico.csv", csv());

        assertThat(report.atrStatus()).isEqualTo(HistoricalMigrationReport.IMPORTED);
        assertThat(report.atrTotalRows()).isEqualTo(2);
        assertThat(report.atrImportedRows()).isEqualTo(2);
        assertThat(report.atrSkippedRows()).isZero();
        assertThat(report.atrErrors()).isEmpty();
        verify(port).upsertJournal(eq(LocalDate.of(2026, 9, 1)), eq(317L), any());
        verify(port).ensureJournalSteps(eq(42L), eq(LocalDate.of(2026, 9, 1)));
        verify(port).upsertStatisticsJournal(eq(LocalDate.of(2026, 9, 1)), eq(42L), eq(317L), eq(2));
        verify(port, org.mockito.Mockito.times(2)).insertVendorClose(any(HistoricalMigrationRow.class));
        verify(port, org.mockito.Mockito.times(2)).upsertCredibanco(any(), any());
        verify(port, org.mockito.Mockito.times(2)).upsertStatisticsShift(any(), any());
        verify(port).upsertPointsColombia(eq(LocalDate.of(2026, 9, 1)), any());
        verify(port).recordBatch(eq("historico.csv"), any(HistoricalMigrationReport.class));
    }

    @Test
    void rejectsTheWholeFileWhenAWorkerDoesNotExist() {
        when(port.findWorkerByDocument("1234567890"))
                .thenReturn(Optional.of(new HistoricalMigrationWorker(titularId, "TITULAR")));
        when(port.findWorkerByDocument("0987654321")).thenReturn(Optional.empty());

        HistoricalMigrationReport report = service.importFile("historico.csv", csv());

        assertThat(report.atrStatus()).isEqualTo(HistoricalMigrationReport.REJECTED);
        assertThat(report.atrTotalRows()).isEqualTo(2);
        assertThat(report.atrErrors()).singleElement()
                .satisfies(error -> {
                    assertThat(error.atrLineNumber()).isEqualTo(3);
                    assertThat(error.atrField()).isEqualTo("documento_vendedor");
                });
        verify(port, never()).upsertJournal(any(), anyLong(), any());
        verify(port, never()).insertVendorClose(any());
        verify(port, never()).upsertCredibanco(any(), any());
        verify(port).recordBatch(eq("historico.csv"), any(HistoricalMigrationReport.class));
    }

    @Test
    void rejectsTheFileWhenTheDateAlreadyHasAnotherConsecutive() {
        when(port.findWorkerByDocument(any())).thenReturn(Optional.of(
                new HistoricalMigrationWorker(titularId, "TITULAR")));
        when(port.findJournalConsecutive(LocalDate.of(2026, 9, 1))).thenReturn(Optional.of(900L));

        HistoricalMigrationReport report = service.importFile("historico.csv", csv());

        assertThat(report.atrStatus()).isEqualTo(HistoricalMigrationReport.REJECTED);
        assertThat(report.atrErrors()).anySatisfy(error -> {
            assertThat(error.atrField()).isEqualTo("consecutivo");
            assertThat(error.atrMessage()).contains("ya existe con el consecutivo 900");
        });
        verify(port, never()).insertVendorClose(any());
    }

    @Test
    void rejectsTwoConsecutivesInsideTheSameDateOfTheFile() {
        when(port.findWorkerByDocument(any())).thenReturn(Optional.of(
                new HistoricalMigrationWorker(titularId, "TITULAR")));
        String csv = HistoricalMigrationTemplate.HEADER + "\n"
                + row("2026-09-01", "317", "1234567890", "DIA") + "\n"
                + row("2026-09-01", "318", "0987654321", "NOCHE") + "\n";

        HistoricalMigrationReport report = service.importFile("historico.csv", bytes(csv));

        assertThat(report.atrStatus()).isEqualTo(HistoricalMigrationReport.REJECTED);
        assertThat(report.atrErrors()).anySatisfy(error -> {
            assertThat(error.atrLineNumber()).isEqualTo(3);
            assertThat(error.atrField()).isEqualTo("consecutivo");
        });
    }

    @Test
    void countsAlreadyStoredRowsAsSkippedWithoutUpdatingThem() {
        when(port.findWorkerByDocument(any())).thenReturn(Optional.of(
                new HistoricalMigrationWorker(titularId, "TITULAR")));
        when(port.upsertJournal(any(), anyLong(), any())).thenReturn(42L);
        when(port.insertVendorClose(any())).thenReturn(false);

        HistoricalMigrationReport report = service.importFile("historico.csv", csv());

        assertThat(report.atrStatus()).isEqualTo(HistoricalMigrationReport.IMPORTED);
        assertThat(report.atrImportedRows()).isZero();
        assertThat(report.atrSkippedRows()).isEqualTo(2);
    }

    @Test
    void rejectsAnEmptyFile() {
        HistoricalMigrationReport report = service.importFile("historico.csv",
                bytes(HistoricalMigrationTemplate.HEADER + "\n"));

        assertThat(report.atrStatus()).isEqualTo(HistoricalMigrationReport.REJECTED);
        assertThat(report.atrErrors()).singleElement()
                .satisfies(error -> assertThat(error.atrField()).isEqualTo("archivo"));
        verify(port, never()).upsertJournal(any(), anyLong(), any());
        verify(port, never()).insertVendorClose(any());
        verify(port).recordBatch(eq("historico.csv"), any(HistoricalMigrationReport.class));
    }

    private static byte[] csv() {
        String csv = HistoricalMigrationTemplate.HEADER + "\n"
                + row("2026-09-01", "317", "1234567890", "DIA") + "\n"
                + row("2026-09-01", "317", "0987654321", "NOCHE") + "\n";
        return bytes(csv);
    }

    private static byte[] bytes(String prmCsv) {
        return prmCsv.getBytes(StandardCharsets.UTF_8);
    }

    private static String row(String prmDate, String prmConsecutive, String prmDocument, String prmShift) {
        return String.join(",", prmDate, prmConsecutive, prmDocument, "Vendedor de Prueba", prmShift, "1",
                "1000.00", "0.00", "500.00", "100.00", "0.00", "100.000", "10.000", "5.000", "0.000",
                "50.00", "1550.00", "300000.00", "200000.00", "0.00", "15000.00");
    }
}
