package com.edu.unicauca.gasstation.backend.statistics.infrastructure.listeners;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.nio.file.Files;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.FilterType;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.EncodedResource;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Real authenticated HTTP, all production components, V48 -> V49/V50, one August seed and an application restart.
 * Only this non-reusable container is reachable through the explicitly supplied datasource command arguments.
 * The destructive operational seed is executed ONCE here, before upgrade, never on restart or in production.
 * Optional -Dscrum107.browser=true also runs the actual built frontend against this random-port backend.
 */
@Testcontainers
class ShiftSaleHistoryHttpIntegrationTest {
    private static final String ROOT = "com.edu.unicauca.gasstation.backend";
    private static final String DATABASE = "scrum107_priority1_http";
    private static final String DATE = "2026-08-29";
    private static final String ADMIN = "scrum107_test_admin";
    private static final String PASSWORD = "Disposable-only-107!";
    @Container
    static final PostgreSQLContainer<?> POSTGRES = new com.edu.unicauca.gasstation.backend.statistics.IsolatedPostgresContainer("postgres:16-alpine")
            .withDatabaseName(DATABASE).withReuse(false);
    private final ObjectMapper json = new ObjectMapper();
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NEVER).build();
    private ServletWebServerApplicationContext app;
    private JdbcTemplate jdbc;
    private String origin;
    private String token;
    private String jdbcUrl;

    // Scan every production component, excluding only test configurations and the main duplicate scan.
    @TestConfiguration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @ComponentScan(basePackages = ROOT, excludeFilters = @ComponentScan.Filter(type = FilterType.REGEX,
            pattern = ".*(Test|GasStationApplication).*"))
    @EntityScan({ROOT, "org.springframework.modulith.events.jpa"})
    @EnableJpaRepositories(ROOT)
    static class ProductionApplication { }

    @Test
    void uuidClosuresReachHistoryIncentivesAndStatisticsWithoutChangingAugustSnapshotsAndSurviveRestart() throws Exception {
        jdbcUrl = POSTGRES.getJdbcUrl();
        var datasource = new DriverManagerDataSource(jdbcUrl, POSTGRES.getUsername(), POSTGRES.getPassword());
        jdbc = new JdbcTemplate(datasource);
        assertDisposableDatabase();
        // Prove the additive upgrade on the previous schema with existing confirmed history.
        Flyway.configure().dataSource(datasource).target("48").load().migrate();
        try (var connection = datasource.getConnection()) {
            ScriptUtils.executeSqlScript(connection, new EncodedResource(new ClassPathResource(
                    "db/seed/R__seed_august_2026_operational_data.sql"), StandardCharsets.UTF_8));
        }
        assertAugustCounts();
        String snapshots = fingerprint("statistics_shift_sale");
        String processing = fingerprint("statistics_journal_sales");
        String legacyCloses = fingerprint("vendor_shift_closes");
        var oldChecksums = jdbc.queryForList("SELECT version, checksum FROM flyway_schema_history ORDER BY installed_rank");
        // A legacy document with leading zeros must remain unchanged in both source tables too.
        jdbc.update("INSERT INTO vendor_shift_closes (journal_date, vendor_document, vendor_name, shift_name, result_status) "
                + "VALUES ('2026-09-01', '001001', 'Legacy', 'DIA', 'CUADRA')");
        jdbc.update("INSERT INTO incentive_additive_sale (journal_date, vendor_document, vendor_name, sku, product_name, units) "
                + "VALUES ('2026-09-01', '001001', 'Legacy', 'OLD', 'Legacy additive', 1)");
        try {
            startApplication();
            assertThat(jdbc.queryForList("SELECT character_maximum_length FROM information_schema.columns "
                    + "WHERE table_schema = 'public' AND column_name = 'vendor_document' "
                    + "AND table_name IN ('vendor_shift_closes', 'incentive_additive_sale')", Integer.class))
                    .containsExactlyInAnyOrder(64, 64);
            assertThat(jdbc.queryForList("SELECT version, checksum FROM flyway_schema_history "
                    + "WHERE version::integer <= 48 ORDER BY installed_rank")).isEqualTo(oldChecksums);
            for (String table : List.of("vendor_shift_closes", "incentive_additive_sale")) {
                assertThat(jdbc.queryForObject("SELECT vendor_document FROM " + table
                        + " WHERE journal_date = '2026-09-01'", String.class)).isEqualTo("001001");
            }
            assertThat(fingerprint("statistics_shift_sale")).isEqualTo(snapshots);
            assertThat(fingerprint("statistics_journal_sales")).isEqualTo(processing);
            assertThat(fingerprint("vendor_shift_closes")).isEqualTo(legacyCloses);
            assertAugustCounts();
            login();
            assertThat(request("GET", "/api/v1/journals/history?yearMonth=2026-08", null, 200).path("days").size())
                    .isEqualTo(31);
            assertThat(request("GET", "/api/v1/journals/history/2026-08-10", null, 200).path("vendorSales").size())
                    .isPositive();

            // New operational day outside the seed's 28 immutable closed days; real confirmation and Sales APIs.
            jdbc.update("INSERT INTO shift_assignment (worker_id, work_date, shift_code_id, origin) "
                    + "SELECT worker_id, DATE '2026-08-29', shift_code_id, origin FROM shift_assignment "
                    + "WHERE work_date = DATE '2026-08-28'");
            long journalId = request("POST", "/api/v1/journals/open?date=" + DATE, null, 200).path("id").asLong();
            request("POST", "/api/shifts/day-staff/" + DATE + "/confirmation", Map.of("novelties", List.of()), 200);
            JsonNode assigned = request("GET", "/api/v1/sales/vendor-closes/assigned-staff?date=" + DATE, null, 200);
            assertThat(assigned.size()).isPositive();
            // Rejected/unsubmitted closes must not lock the journal or freeze an empty history.
            assertThat(request("POST", "/api/v1/journals/" + journalId + "/close", null, 409)
                    .path("detail").asText()).contains("sin cierres guardados");
            assertThat(jdbc.queryForObject("SELECT status FROM journals WHERE id = ?", String.class, journalId))
                    .isEqualTo("OPEN");
            assertThat(jdbc.queryForObject("SELECT count(*) FROM statistics_journal_sales WHERE journal_date = ?::date",
                    Integer.class, DATE)).isZero();
            String workerId = assigned.get(0).path("document").asText();
            assertThat(workerId).hasSize(36);
            int previousShifts = workerPerformance(workerId).path("closedShifts").path("total").asInt();
            var items = json.createArrayNode();
            for (JsonNode seller : assigned) {
                var item = items.addObject();
                item.put("vendorDocument", seller.path("document").asText());
                item.put("vendorName", seller.path("name").asText());
                item.put("shiftName", seller.path("shiftName").asText());
                item.set("pumpNumber", seller.path("pumpNumber"));
                for (String key : List.of("ga", "credibanco", "qr", "redemptions", "gallonsDiesel", "gallonsExtra", "gallonsMaxpro")) {
                    item.put(key, BigDecimal.ZERO);
                }
                item.put("cash", new BigDecimal("100.00"));
                item.put("dominusTirilla", new BigDecimal("100.00"));
                item.put("gallonsMotor", new BigDecimal("12.345"));
                item.put("basketDominusAmount", new BigDecimal("25.00"));
                item.putArray("products").addObject().put("sku", "SCRUM107-ADDITIVE").put("productName", "Test additive")
                        .put("category", "ADITIVO").put("unitsSold", 2).put("unitPrice", 12.5).put("totalAmount", 25);
            }
            assertThat(request("POST", "/api/v1/sales/vendor-closes?date=" + DATE,
                    Map.of("journalDate", DATE, "closes", items), 200).size()).isEqualTo(assigned.size());
            request("POST", "/api/v1/journals/" + journalId + "/close", null, 200);
            assertThat(jdbc.queryForObject("SELECT status FROM statistics_journal_sales WHERE journal_date = ?::date",
                    String.class, DATE)).isEqualTo("PROCESSED");
            assertThat(jdbc.queryForObject("SELECT count(*) FROM statistics_shift_sale WHERE journal_date = ?::date",
                    Integer.class, DATE)).isEqualTo(assigned.size());
            assertThat(jdbc.queryForObject("SELECT count(*) FROM incentive_additive_sale WHERE journal_date = ?::date "
                    + "AND length(vendor_document) = 36 AND units = 2", Integer.class, DATE)).isEqualTo(assigned.size());
            assertThat(jdbc.queryForObject("SELECT count(*) FROM event_publication WHERE listener_id = ? "
                    + "AND completion_date IS NULL", Integer.class, JournalClosedShiftSalesListener.LISTENER_ID)).isZero();
            assertThat(workerPerformance(workerId).path("closedShifts").path("total").asInt()).isEqualTo(previousShifts + 1);
            assertThat(request("GET", "/api/v1/journals/history/" + DATE, null, 200).path("vendorSales").size())
                    .isEqualTo(assigned.size());
            if (Boolean.getBoolean("scrum107.browser")) runFrontend();

            app.close();
            // Restart this exact disposable PostgreSQL container too, preserving its data.
            assertDisposableDatabase();
            if (System.getProperty("priority3.postgres.bin") != null) {
                POSTGRES.stop(); POSTGRES.start(); jdbcUrl = POSTGRES.getJdbcUrl();
            } else {
            var docker = org.testcontainers.DockerClientFactory.instance().client();
            docker.restartContainerCmd(POSTGRES.getContainerId()).exec();
            // Docker Desktop may assign a different ephemeral host port on restart. Inspect only our container;
            // GenericContainer's original cached inspection must not direct a reconnect to the obsolete port.
            var restarted = docker.inspectContainerCmd(POSTGRES.getContainerId()).exec();
            var bindings = restarted.getNetworkSettings().getPorts().getBindings()
                    .get(com.github.dockerjava.api.model.ExposedPort.tcp(5432));
            assertThat(bindings).isNotEmpty();
            jdbcUrl = "jdbc:postgresql://" + POSTGRES.getHost() + ":" + bindings[0].getHostPortSpec() + "/" + DATABASE;
            }
            datasource.setUrl(jdbcUrl);
            org.awaitility.Awaitility.await().atMost(Duration.ofSeconds(30)).ignoreExceptions()
                    .until(() -> jdbc.queryForObject("SELECT 1", Integer.class) == 1);
            assertDisposableDatabase();
            startApplication();
            login();
            assertThat(app.getBean(Flyway.class).migrate().migrationsExecuted).isZero();
            app.getBean(Flyway.class).validate();
            assertAugustCounts();
            assertThat(fingerprint("statistics_shift_sale")).isEqualTo(snapshots);
            assertThat(fingerprint("statistics_journal_sales")).isEqualTo(processing);
            assertThat(workerPerformance(workerId).path("closedShifts").path("total").asInt()).isEqualTo(previousShifts + 1);
            assertThat(request("GET", "/api/v1/journals/history/" + DATE, null, 200).path("vendorSales").size())
                    .isEqualTo(assigned.size());
        } finally {
            if (app != null) app.close();
        }
    }

    private void startApplication() {
        app = (ServletWebServerApplicationContext) new SpringApplicationBuilder(ProductionApplication.class).run(
                "--server.address=127.0.0.1", "--server.port=0",
                "--spring.datasource.url=" + jdbcUrl,
                "--spring.datasource.username=" + POSTGRES.getUsername(),
                "--spring.datasource.password=" + POSTGRES.getPassword(),
                "--spring.jpa.hibernate.ddl-auto=validate", "--spring.jpa.show-sql=false",
                "--spring.flyway.locations=classpath:db/migration",
                "--springdoc.swagger-ui.path=/swagger-ui.html", "--springdoc.api-docs.path=/v3/api-docs",
                "--app.admin.username=" + ADMIN, "--app.admin.password=" + PASSWORD,
                "--backup.restore-enabled=false", "--statistics.shift-sales.recovery.enabled=false",
                "--spring.modulith.events.republish-outstanding-events-on-restart=false");
        origin = "http://127.0.0.1:" + app.getWebServer().getPort();
        assertDisposableDatabase();
    }

    private void login() throws Exception {
        token = null;
        token = request("POST", "/api/v1/auth/login", Map.of("username", ADMIN, "password", PASSWORD), 200)
                .path("token").asText();
        assertThat(token).isNotBlank();
    }

    private JsonNode workerPerformance(String workerId) throws Exception {
        return request("GET", "/api/v1/statistics/workers/" + workerId + "/performance", null, 200);
    }

    private JsonNode request(String method, String path, Object body, int expected) throws Exception {
        assertThat(path).startsWith("/api/");
        var builder = HttpRequest.newBuilder(URI.create(origin + path)).timeout(Duration.ofSeconds(30))
                .header("Content-Type", "application/json");
        if (token != null) builder.header("Authorization", "Bearer " + token);
        var response = http.send(builder.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body))).build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as("%s %s: %s", method, path, response.body()).isEqualTo(expected);
        return json.readTree(response.body());
    }

    private void assertDisposableDatabase() {
        assertThat(POSTGRES.isRunning()).isTrue();
        assertThat(jdbc.queryForObject("SELECT current_database()", String.class)).isEqualTo(DATABASE);
    }

    private void assertAugustCounts() {
        for (String table : List.of("journals", "statistics_journal_sales", "statistics_shift_sale")) {
            assertThat(jdbc.queryForObject("SELECT count(*) FROM " + table
                    + " WHERE journal_date BETWEEN '2026-08-01' AND '2026-08-28'", Integer.class))
                    .as(table).isEqualTo(table.equals("statistics_shift_sale") ? 78 : 28);
        }
    }

    private String fingerprint(String table) {
        return jdbc.queryForObject("SELECT md5(string_agg(row_to_json(t)::text, '' ORDER BY row_to_json(t)::text)) "
                + "FROM (SELECT * FROM " + table + " WHERE journal_date BETWEEN '2026-08-01' AND '2026-08-28') t", String.class);
    }

    private void runFrontend() throws Exception {
        Path script = Path.of("../frontend/scripts/scrum107-real.visual.mjs").toAbsolutePath().normalize();
        Path log = Path.of("target/scrum107-real-browser/process.log");
        Files.createDirectories(log.getParent());
        var process = new ProcessBuilder("node", script.toString(), origin).redirectErrorStream(true)
                .redirectOutput(log.toFile());
        process.environment().put("SCRUM107_DISPOSABLE_DATABASE", DATABASE);
        process.environment().put("SCRUM107_TEST_TOKEN", token);
        var browser = process.start();
        boolean finished = browser.waitFor(120, java.util.concurrent.TimeUnit.SECONDS);
        if (!finished) {
            browser.descendants().forEach(ProcessHandle::destroyForcibly);
            browser.destroyForcibly();
        }
        assertThat(finished).as("frontend verification timeout").isTrue();
        assertThat(browser.exitValue()).as("frontend real-backend verification: %s", Files.readString(log)).isZero();
    }
}
