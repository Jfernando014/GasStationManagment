package com.edu.unicauca.gasstation.backend.sales.infrastructure.persistence.adapters;

import static org.assertj.core.api.Assertions.assertThat;

import com.edu.unicauca.gasstation.backend.sales.application.HistoricalMigrationService;
import com.edu.unicauca.gasstation.backend.sales.domain.models.HistoricalMigrationReport;
import com.edu.unicauca.gasstation.backend.sales.infrastructure.migration.HistoricalMigrationParser;
import com.edu.unicauca.gasstation.backend.sales.infrastructure.migration.HistoricalMigrationTemplate;
import com.edu.unicauca.gasstation.backend.statistics.IsolatedPostgresContainer;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Runs the migration against the real schema and proves that a second import never updates a stored row.
 *
 * @author javiersolanop777
 */
@Testcontainers
class HistoricalMigrationPersistenceIntegrationTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new IsolatedPostgresContainer("postgres:16-alpine");

    private static JdbcTemplate jdbc;
    private HistoricalMigrationService service;

    @BeforeAll
    static void migrate() {
        Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .locations("classpath:db/migration")
                .load()
                .migrate();
        jdbc = new JdbcTemplate(new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
    }

    @BeforeEach
    void resetSchema() {
        jdbc.execute("""
                TRUNCATE TABLE
                    historical_migration_error,
                    historical_migration_batch,
                    statistics_shift_sale,
                    statistics_journal_sales,
                    vendor_shift_closes,
                    credibanco_vendor_day,
                    points_colombia_day,
                    journal_steps,
                    journals,
                    worker,
                    role
                RESTART IDENTITY CASCADE
                """);
        jdbc.execute("INSERT INTO role (name, dispenser) VALUES ('TITULAR', 1), ('APOYO', 3)");
        jdbc.update("INSERT INTO worker (full_name, document, role_id) "
                + "SELECT 'Vendedor Uno', '1234567890', id FROM role WHERE name = 'TITULAR'");
        jdbc.update("INSERT INTO worker (full_name, document, role_id) "
                + "SELECT 'Vendedor Dos', '0987654321', id FROM role WHERE name = 'APOYO'");
        service = new HistoricalMigrationService(
                new HistoricalMigrationParser(), new HistoricalMigrationJdbcAdapter(jdbc));
    }

    @Test
    void importsTheFileAndASecondRunOnlySkipsTheExistingRows() {
        HistoricalMigrationReport first = service.importFile("historico.csv", csv());
        assertThat(first.atrStatus()).isEqualTo(HistoricalMigrationReport.IMPORTED);
        assertThat(first.atrImportedRows()).isEqualTo(2);
        assertThat(first.atrSkippedRows()).isZero();

        assertThat(count("journals")).isEqualTo(1);
        assertThat(count("journal_steps")).isEqualTo(6);
        assertThat(count("vendor_shift_closes")).isEqualTo(2);
        assertThat(count("statistics_journal_sales")).isEqualTo(1);
        assertThat(count("statistics_shift_sale")).isEqualTo(2);
        assertThat(count("credibanco_vendor_day")).isEqualTo(2);
        assertThat(count("points_colombia_day")).isEqualTo(1);
        assertThat(jdbc.queryForObject(
                "SELECT sale_count FROM statistics_journal_sales WHERE journal_date = DATE '2026-09-01'",
                Integer.class)).isEqualTo(2);

        HistoricalMigrationReport second = service.importFile("historico.csv", csv());
        assertThat(second.atrStatus()).isEqualTo(HistoricalMigrationReport.IMPORTED);
        assertThat(second.atrImportedRows()).isZero();
        assertThat(second.atrSkippedRows()).isEqualTo(2);

        assertThat(count("journals")).isEqualTo(1);
        assertThat(count("vendor_shift_closes")).isEqualTo(2);
        assertThat(count("credibanco_vendor_day")).isEqualTo(2);
        assertThat(count("points_colombia_day")).isEqualTo(1);
        assertThat(count("historical_migration_batch")).isEqualTo(2);
    }

    @Test
    void neverOverwritesAPreviouslyStoredRow() {
        jdbc.execute("INSERT INTO journals (journal_date, consecutive, status, created_at) "
                + "VALUES (DATE '2026-09-01', 317, 'CLOSED', TIMESTAMP '2026-09-01 06:00:00')");
        jdbc.execute("INSERT INTO journal_steps (journal_id, step_number, name, status, completed_at) "
                + "SELECT id, 1, 'Personal del día', 'COMPLETED', TIMESTAMP '2026-09-01 20:05:00' "
                + "FROM journals WHERE journal_date = DATE '2026-09-01'");
        jdbc.execute("INSERT INTO vendor_shift_closes (journal_date, vendor_document, vendor_name, shift_name, "
                + "cash, result_status) VALUES (DATE '2026-09-01', '1234567890', 'Nombre previo', 'DIA', "
                + "999.99, 'CUADRA')");

        HistoricalMigrationReport report = service.importFile("historico.csv", csv());

        assertThat(report.atrImportedRows()).isEqualTo(1);
        assertThat(report.atrSkippedRows()).isEqualTo(1);
        assertThat(count("vendor_shift_closes")).isEqualTo(2);
        assertThat(count("journal_steps")).isEqualTo(6);
        assertThat(jdbc.queryForObject("SELECT cash FROM vendor_shift_closes "
                + "WHERE journal_date = DATE '2026-09-01' AND vendor_document = '1234567890'",
                BigDecimal.class)).isEqualByComparingTo("999.99");
        assertThat(jdbc.queryForObject("SELECT vendor_name FROM vendor_shift_closes "
                + "WHERE journal_date = DATE '2026-09-01' AND vendor_document = '1234567890'",
                String.class)).isEqualTo("Nombre previo");
    }

    @Test
    void rejectsTheWholeFileWithoutWritingOperationalRows() {
        String csv = HistoricalMigrationTemplate.HEADER + "\n"
                + row("2026-09-01", "317", "1234567890", "DIA") + "\n"
                + row("2026-09-01", "317", "0000000000", "NOCHE") + "\n";

        HistoricalMigrationReport report = service.importFile("malo.csv", csv.getBytes(StandardCharsets.UTF_8));

        assertThat(report.atrStatus()).isEqualTo(HistoricalMigrationReport.REJECTED);
        assertThat(report.atrErrors()).singleElement()
                .satisfies(error -> {
                    assertThat(error.atrLineNumber()).isEqualTo(3);
                    assertThat(error.atrField()).isEqualTo("documento_vendedor");
                });
        assertThat(count("journals")).isZero();
        assertThat(count("vendor_shift_closes")).isZero();
        assertThat(count("statistics_journal_sales")).isZero();
        assertThat(count("historical_migration_batch")).isEqualTo(1);
        assertThat(jdbc.queryForObject(
                "SELECT status FROM historical_migration_batch", String.class)).isEqualTo("REJECTED");
        assertThat(count("historical_migration_error")).isEqualTo(1);
    }

    private static byte[] csv() {
        String csv = HistoricalMigrationTemplate.HEADER + "\n"
                + row("2026-09-01", "317", "1234567890", "DIA") + "\n"
                + row("2026-09-01", "317", "0987654321", "NOCHE") + "\n";
        return csv.getBytes(StandardCharsets.UTF_8);
    }

    private static String row(String prmDate, String prmConsecutive, String prmDocument, String prmShift) {
        return String.join(",", prmDate, prmConsecutive, prmDocument, "Vendedor de Prueba", prmShift, "1",
                "1000.00", "0.00", "500.00", "100.00", "0.00", "100.000", "10.000", "5.000", "0.000",
                "50.00", "1550.00", "300000.00", "200000.00", "0.00", "15000.00");
    }

    private static int count(String prmTable) {
        Integer objCount = jdbc.queryForObject("SELECT COUNT(*) FROM " + prmTable, Integer.class);
        return objCount == null ? 0 : objCount;
    }
}
