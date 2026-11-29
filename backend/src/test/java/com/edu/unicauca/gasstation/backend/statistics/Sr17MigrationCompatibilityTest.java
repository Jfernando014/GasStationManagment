package com.edu.unicauca.gasstation.backend.statistics;

import java.sql.DriverManager;
import java.util.Arrays;
import java.util.LinkedHashMap;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import static org.assertj.core.api.Assertions.*;

/** Only newly owned PostgreSQL instances; verifies main V1–V48 and the SR-17 upgrade without seed. */
@Testcontainers
class Sr17MigrationCompatibilityTest {
    @Container static final IsolatedPostgresContainer POSTGRES = new IsolatedPostgresContainer("postgres:16-alpine").withDatabaseName("sr17_migrations");
    private Flyway flyway(String schema, String target) {
        var config = Flyway.configure().dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()).schemas(schema).defaultSchema(schema).locations("classpath:db/migration");
        if (target != null) config.target(target);
        return config.load();
    }
    @Test void freshInstallationMigratesThrough51AndDoesNotSeedBudgetsOrApprovals() throws Exception {
        var migration = flyway("sr17_fresh", null); int pending = migration.info().pending().length;
        assertThat(migration.migrate().migrationsExecuted).isEqualTo(pending);
        assertThat(migration.info().current().getVersion().getVersion()).isEqualTo("51");
        migration.validate(); assertThat(migration.migrate().migrationsExecuted).isZero();
        try (var db = DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()); var sql = db.createStatement()) {
            for (String table : new String[]{"statistics_individual_target", "statistics_shift_multiplier", "statistics_shift_classification", "sales_target_revision", "sales_monthly_fuel_target"}) {
                try (var row = sql.executeQuery("SELECT count(*) FROM sr17_fresh." + table)) { row.next(); assertThat(row.getLong(1)).as(table).isZero(); }
            }
        }
    }
    @Test void upgradesMain48Through49And50To51PreservingHistoricalSnapshotsAndChecksums() throws Exception {
        var baseline = flyway("sr17_upgrade", "48"); baseline.migrate();
        var checksums = new LinkedHashMap<String, Integer>();
        Arrays.stream(baseline.info().applied()).filter(row -> row.getVersion() != null).forEach(row -> checksums.put(row.getVersion().getVersion(), row.getChecksum()));
        try (var db = DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()); var sql = db.createStatement()) {
            sql.execute("SET search_path TO sr17_upgrade,public");
            sql.execute("INSERT INTO sales_targets(target_year,target_month,category,target_value,unit,maximum_sale) VALUES(2026,8,'FUEL_AGGREGATE',100.123456789012,'GALLONS',200)");
            sql.execute("INSERT INTO vendor_shift_closes(journal_date,vendor_document,vendor_name,shift_name,result_status) VALUES('2026-08-01','00123','Migration fixture','CUSTOM','CUADRA')");
            sql.execute("INSERT INTO vendor_close_products(vendor_shift_close_id,sku,product_name,category,units_sold,unit_price,total_amount) SELECT id,'OLD-SKU','Historical product','OTRO',2,25,50 FROM vendor_shift_closes");
            assertThat(flyway("sr17_upgrade", "49").migrate().migrationsExecuted).isEqualTo(1);
            try (var row = sql.executeQuery("SELECT product_id,sku,total_amount FROM vendor_close_products")) { row.next(); assertThat(row.getObject(1)).isNull(); assertThat(row.getString(2)).isEqualTo("OLD-SKU"); assertThat(row.getBigDecimal(3)).isEqualByComparingTo("50"); }
            assertThat(flyway("sr17_upgrade", "50").migrate().migrationsExecuted).isEqualTo(1);
            sql.execute("INSERT INTO statistics_individual_target(worker_id,date_from,date_to,measure,unit,amount,source,created_by) VALUES('10000000-0000-0000-0000-000000000001','2026-08-01','2026-08-31','FUEL_GALLONS','GALLONS',12.123456789012,'TEST approved before V51','test')");
            var upgrade = flyway("sr17_upgrade", null); assertThat(upgrade.migrate().migrationsExecuted).isEqualTo(1); upgrade.validate();
            Arrays.stream(upgrade.info().applied()).filter(row -> row.getVersion() != null && checksums.containsKey(row.getVersion().getVersion())).forEach(row -> assertThat(row.getChecksum()).isEqualTo(checksums.get(row.getVersion().getVersion())));
            try (var row = sql.executeQuery("SELECT revision,target_value FROM sales_targets")) { row.next(); assertThat(row.getLong(1)).isZero(); assertThat(row.getBigDecimal(2)).isEqualByComparingTo("100.123456789012"); }
            try (var row = sql.executeQuery("SELECT amount,worked_code FROM statistics_individual_target")) { row.next(); assertThat(row.getBigDecimal(1)).isEqualByComparingTo("12.123456789012"); assertThat(row.getString(2)).isNull(); }
            sql.execute("INSERT INTO sales_monthly_fuel_target(target_year,target_month,fuel_type,amount,source,revision,actor) VALUES(2026,8,'MOTOR',0,'TEST zero',0,'test')");
            assertThatThrownBy(() -> sql.execute("INSERT INTO sales_monthly_fuel_target(target_year,target_month,fuel_type,amount,source,revision,actor) VALUES(2026,8,'MOTOR',-1,'TEST negative',1,'test')")).isInstanceOf(java.sql.SQLException.class);
            assertThat(upgrade.migrate().migrationsExecuted).isZero();
        }
    }
}
