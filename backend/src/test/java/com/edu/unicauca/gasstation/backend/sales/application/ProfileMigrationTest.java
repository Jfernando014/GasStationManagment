package com.edu.unicauca.gasstation.backend.sales.application;

import com.edu.unicauca.gasstation.backend.testsupport.SharedPostgres;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import static org.assertj.core.api.Assertions.*;

class ProfileMigrationTest {
    @Test void emptyDatabaseMigratesAndValidatesAllVersions() {
        var jdbc = database("profile_migration_empty");
        var flyway = Flyway.configure().dataSource(jdbc.getDataSource()).locations("classpath:db/migration").load();
        flyway.migrate();
        flyway.validate();
        assertThat(flyway.info().current().getVersion().toString()).isEqualTo("52");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM sales_distribution_profiles", Integer.class)).isZero();
    }

    @Test void previousSchemaKeepsLegacyIdentityCreationDateAndParametersWithoutInventingValidity() {
        var jdbc = database("profile_migration_previous");
        Flyway.configure().dataSource(jdbc.getDataSource()).locations("classpath:db/migration").target("51").load().migrate();
        var id = jdbc.queryForObject("""
                INSERT INTO sales_distribution_profiles
                (name, source, titular_share, support_share, reference_titular_share, reference_support_share, created_at)
                VALUES ('Migration fixture', 'Explicit test fixture', 0.7, 0.3, 0.5, 0.5, '2026-12-01T00:00:00Z') RETURNING id
                """, Long.class);
        jdbc.update("INSERT INTO sales_distribution_hour_weights VALUES (?, 0, 1.123456789012)", id);
        var before = jdbc.queryForMap("SELECT * FROM sales_distribution_profiles WHERE id = ?", id);
        var flyway = Flyway.configure().dataSource(jdbc.getDataSource()).locations("classpath:db/migration").load();
        flyway.migrate();
        flyway.validate();
        var after = jdbc.queryForMap("SELECT * FROM sales_distribution_profiles WHERE id = ?", id);
        assertThat(after).containsAllEntriesOf(before).containsEntry("effective_from_month", null);
        assertThat(jdbc.queryForObject("SELECT weight FROM sales_distribution_hour_weights WHERE profile_id = ?", java.math.BigDecimal.class, id))
                .isEqualByComparingTo("1.123456789012");
        assertThatThrownBy(() -> jdbc.update("UPDATE sales_distribution_profiles SET effective_from_month = '2027-01-02' WHERE id = ?", id))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
    }

    private JdbcTemplate database(String name) {
        Map<String, Supplier<Object>> properties = new HashMap<>();
        SharedPostgres.useDatabase(properties::put, name);
        var source = new DriverManagerDataSource(properties.get("spring.datasource.url").get().toString(),
                properties.get("spring.datasource.username").get().toString(), properties.get("spring.datasource.password").get().toString());
        return new JdbcTemplate(source);
    }
}
