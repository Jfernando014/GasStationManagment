package com.edu.unicauca.gasstation.backend.statistics.infrastructure.listeners;

import com.edu.unicauca.gasstation.backend.sales.SalesTargetDistributionTestData;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.EncodedResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.*;
import static org.assertj.core.api.Assertions.*;

/** All production sources, authenticated HTTP, isolated PG16, August seed ONCE, V48 -> V49/V50 and restart. */
@Testcontainers
class SalesRealSourcesHttpIntegrationTest {
    private static final String DATABASE = "scrum_priority2_http";
    private static final String DATE = "2026-08-29";
    @Container static final PostgreSQLContainer<?> POSTGRES = new com.edu.unicauca.gasstation.backend.statistics.IsolatedPostgresContainer("postgres:16-alpine")
            .withDatabaseName(DATABASE).withReuse(false);
    private final ObjectMapper json = new ObjectMapper().enable(com.fasterxml.jackson.databind.DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
    private final HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build();
    private JdbcTemplate jdbc;
    private ServletWebServerApplicationContext app;
    private String origin, token;
    private final int fixtureYear = java.time.LocalDate.now(java.time.ZoneId.of("America/Bogota")).getYear() + 1;
    private final List<Map<String, Object>> responses = new ArrayList<>();

    @Test void realHistoricalSourcesDistributionAndDetailedBasketSurviveApplicationRestart() throws Exception {
        var datasource = new DriverManagerDataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        jdbc = new JdbcTemplate(datasource);
        assertThat(jdbc.queryForObject("SELECT current_database()", String.class)).isEqualTo(DATABASE);
        Flyway.configure().dataSource(datasource).target("48").load().migrate();
        try (var connection = datasource.getConnection()) {
            ScriptUtils.executeSqlScript(connection, new EncodedResource(new ClassPathResource(
                    "db/seed/R__seed_august_2026_operational_data.sql"), StandardCharsets.UTF_8));
        }
        assertThat(count("journals")).isEqualTo(28);
        assertThat(count("statistics_shift_sale")).isEqualTo(78);
        String snapshots = fingerprint();
        var checksums = jdbc.queryForList("SELECT version, checksum FROM flyway_schema_history ORDER BY installed_rank");
        try {
            start(); login();
            assertThat(jdbc.queryForList("SELECT version, checksum FROM flyway_schema_history WHERE version::int <= 48 ORDER BY installed_rank")).isEqualTo(checksums);
            verifyAugustQueries();
            assertThat(request("GET", "/api/v1/sales/distribution-profiles", null, 200).isEmpty()).isTrue();
            assertThat(request("GET", "/api/v1/sales/targets?year=2026", null, 200).isEmpty()).isTrue();
            // Explicit TEST configuration from the already approved workbook regression fixture, never production defaults.
            var profile = request("POST", "/api/v1/sales/distribution-profiles", SalesTargetDistributionTestData.workbook(), 201);
            // The August seed assigns Mónica (APOYO) to titular codes on some dates. Preserve that data and validation.
            // A separate, explicitly configured future test month proves the supported production path without repairing history.
            var directory = request("GET", "/api/workers", null, 200);
            int titular = 0;
            for (var worker : directory) {
                String code = worker.path("roleName").asText().equals("APOYO") ? "6-9am" : titular++ == 0 ? "DIA" : "NOCHE";
                request("PUT", "/api/shifts/schedule/assignments/range", Map.of("workerId", worker.path("id").asText(),
                        "from", fixtureYear + "-08-01", "to", fixtureYear + "-08-31", "shiftCode", code, "leaveSundaysAsRest", false), 200);
            }
            for (String category : List.of("FUEL_AGGREGATE", "BASKET")) {
                var value = category.equals("BASKET") ? new BigDecimal("8400000") : new BigDecimal("26920");
                var target = request("POST", "/api/v1/sales/targets", Map.of("year", 2026, "month", 8,
                        "category", category, "unit", category.equals("BASKET") ? "COP" : "GALLONS", "value", value), 201);
                assertThat(request("GET", "/api/v1/sales/targets/" + target.path("id").asText()
                        + "/distribution/scheduled?profileId=" + profile.path("id").asText(), null, 400).path("detail").asText()).contains("role");
                var configured = request("POST", "/api/v1/sales/targets", Map.of("year", fixtureYear, "month", 8,
                        "category", category, "unit", category.equals("BASKET") ? "COP" : "GALLONS", "value", value), 201);
                var result = request("GET", "/api/v1/sales/targets/" + configured.path("id").asText()
                        + "/distribution/scheduled?profileId=" + profile.path("id").asText(), null, 200);
                assertThat(result.path("assignmentSource").asText()).isEqualTo("PERSISTED_SCHEDULE_WORKSHEET_DATES");
                assertThat(result.path("byWorker").size()).isPositive();
                assertThat(result.path("uncoveredHours").size()).isZero();
                BigDecimal sum = BigDecimal.ZERO;
                for (var total : result.path("byWorker")) sum = sum.add(total.path("official").decimalValue());
                assertThat(sum).isEqualByComparingTo(value);
            }
            var product = request("POST", "/api/v1/inventory/products", Map.of("code", "P2-ADDITIVE", "name", "P2 recorded additive",
                    "category", "ADITIVO", "price", new BigDecimal("12.50"), "active", true), 201);
            long productId = product.path("id").asLong();
            jdbc.update("INSERT INTO shift_assignment (worker_id, work_date, shift_code_id, origin) SELECT worker_id, DATE '2026-08-29', shift_code_id, origin FROM shift_assignment WHERE work_date = DATE '2026-08-28'");
            long journal = request("POST", "/api/v1/journals/open?date=" + DATE, null, 200).path("id").asLong();
            request("POST", "/api/shifts/day-staff/" + DATE + "/confirmation", Map.of("novelties", List.of()), 200);
            var staff = request("GET", "/api/v1/sales/vendor-closes/assigned-staff?date=" + DATE, null, 200);
            var items = json.createArrayNode();
            int index = 0;
            for (var seller : staff) {
                var item = items.addObject();
                item.put("vendorDocument", seller.path("document").asText());
                item.put("vendorName", seller.path("name").asText());
                item.put("shiftName", seller.path("shiftName").asText()); item.set("pumpNumber", seller.path("pumpNumber"));
                for (String key : List.of("cash", "ga", "credibanco", "qr", "redemptions", "dominusTirilla", "gallonsDiesel", "gallonsExtra", "gallonsMaxpro")) item.put(key, 0);
                item.put("gallonsMotor", new BigDecimal("12.345"));
                item.put("basketDominusAmount", index == 0 ? new BigDecimal("25.00") : BigDecimal.ZERO);
                var lines = item.putArray("products");
                if (index++ == 0) lines.addObject().put("sku", "P2-ADDITIVE").put("productName", "P2 recorded additive")
                        .put("category", "ADITIVO").put("unitsSold", 2).put("unitPrice", new BigDecimal("12.50")).put("totalAmount", 25);
            }
            assertThat(staff.size()).isGreaterThan(1); // Prove zero-basket workers are included in attendance denominator.
            request("POST", "/api/v1/sales/vendor-closes?date=" + DATE, Map.of("journalDate", DATE, "closes", items), 200);
            request("POST", "/api/v1/journals/" + journal + "/close", null, 200);
            assertThat(jdbc.queryForObject("SELECT product_id FROM vendor_close_products WHERE sku = 'P2-ADDITIVE'", Long.class)).isEqualTo(productId);
            // A later catalog price/category/SKU edit must never rewrite the recorded sale or its identity.
            request("PUT", "/api/v1/inventory/products/" + productId, Map.of("code", "P2-RENAMED", "name", "Renamed",
                    "category", "LUBRICANTE", "price", new BigDecimal("999.99"), "active", false), 200);
            org.awaitility.Awaitility.await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> {
                var basket = basket(DATE, DATE);
                assertThat(basket.path("charts").path("availability").asText()).isEqualTo("AVAILABLE");
                assertThat(basket.path("workedShiftsAvailability").asText()).isEqualTo("AVAILABLE");
                assertThat(basket.path("summary").path("amount").decimalValue()).isEqualByComparingTo("25");
                assertThat(basket.path("summary").path("quantity").decimalValue()).isEqualByComparingTo("2");
                assertThat(basket.path("summary").path("workedShifts").asInt()).isEqualTo(staff.size());
                assertThat(basket.path("groups").get(0).path("category").asText()).isEqualTo("ADITIVO");
            });
            assertThat(fingerprint()).isEqualTo(snapshots);
            if (Boolean.getBoolean("priority2.browser")) runFrontend();
            app.close(); start(); login();
            assertThat(app.getBean(Flyway.class).migrate().migrationsExecuted).isZero();
            app.getBean(Flyway.class).validate();
            verifyAugustQueries();
            assertThat(basket(DATE, DATE).path("summary").path("amount").decimalValue()).isEqualByComparingTo("25");
            assertThat(fingerprint()).isEqualTo(snapshots);
            assertThat(count("journals")).isEqualTo(28); assertThat(count("statistics_shift_sale")).isEqualTo(78);
            Files.writeString(Path.of("target/priority2-http-results.json"), json.writerWithDefaultPrettyPrinter().writeValueAsString(responses));
        } finally { if (app != null) app.close(); }
    }
    private void verifyAugustQueries() throws Exception {
        for (String category : List.of("FUEL_AGGREGATE", "BASKET")) {
            var result = request("GET", "/api/v1/sales/averages?from=2026-08-01&to=2026-08-28&category=" + category, null, 200);
            assertThat(result.path("availability").asText()).isEqualTo("AVAILABLE");
            assertThat(result.path("analysis").path("source").asText()).isEqualTo("REAL_HISTORICAL_SALES");
            assertThat(result.path("coverage").size()).isEqualTo(28);
            assertThat(result.path("observations").size()).isPositive();
            // Compare the public daily source with its canonical immutable rows; no duplicated per-seller averages.
            var daily = app.getBean(com.edu.unicauca.gasstation.backend.sales.domain.repositories.SalesHistoryReadPort.class)
                    .findDailySales(java.time.LocalDate.parse("2026-08-01"), java.time.LocalDate.parse("2026-08-28"),
                            com.edu.unicauca.gasstation.backend.sales.domain.models.SalesTargetCategory.valueOf(category));
            BigDecimal expected = daily.stream().map(row -> row.value()).reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal actual = BigDecimal.ZERO;
            for (var row : result.path("observations")) actual = actual.add(row.path("value").decimalValue());
            assertThat(actual).isEqualByComparingTo(expected);
            var baseline = request("GET", "/api/v1/sales/historical-day-averages?from=2026-08-01&to=2026-08-28&category=" + category, null, 200);
            assertThat(baseline.path("availability").asText()).isEqualTo("AVAILABLE");
            assertThat(baseline.path("weekdays").size()).isEqualTo(7);
        }
        var compare = request("POST", "/api/v1/sales/scenarios/compare", Map.of("from", "2026-08-01", "to", "2026-08-28",
                "category", "FUEL_AGGREGATE", "outputScale", 2, "first", Map.of("dayOfWeek", "MONDAY", "journey", "DAY"),
                "second", Map.of("dayOfWeek", "MONDAY", "journey", "NIGHT")), 200);
        assertThat(compare.path("analysis").path("series").size()).isEqualTo(2);
        var incomplete = request("GET", "/api/v1/sales/averages?from=2026-08-01&to=2026-08-31&category=BASKET", null, 200);
        assertThat(incomplete.path("reason").asText()).isEqualTo("INCOMPLETE_HISTORY");
        assertThat(incomplete.path("availability").asText()).isEqualTo("PARTIAL");
        assertThat(incomplete.path("analysis").path("source").asText()).isEqualTo("REAL_HISTORICAL_SALES");
        assertThat(incomplete.path("coverage").size()).isEqualTo(31);
        assertThat(incomplete.path("coverage").get(30).path("status").asText()).isEqualTo("ABSENT");
        assertThat(basket("2026-08-01", "2026-08-28").path("charts").path("reason").asText()).isEqualTo("BASKET_DETAIL_INCOMPLETE");
        assertThat(basket("2026-10-01", "2026-10-02").path("charts").path("reason").asText()).isEqualTo("NO_CONFIRMED_HISTORY");
    }
    private JsonNode basket(String from, String to) throws Exception { return request("GET", "/api/v1/sales/statistics/basket?from=" + from + "&to=" + to + "&period=DAY&outputScale=2", null, 200); }
    private void start() {
        assertThat(jdbc.queryForObject("SELECT current_database()", String.class)).isEqualTo(DATABASE);
        app = (ServletWebServerApplicationContext) new SpringApplicationBuilder(ShiftSaleHistoryHttpIntegrationTest.ProductionApplication.class).run(
                "--server.address=127.0.0.1", "--server.port=0", "--spring.datasource.url=" + POSTGRES.getJdbcUrl(),
                "--spring.datasource.username=" + POSTGRES.getUsername(), "--spring.datasource.password=" + POSTGRES.getPassword(),
                "--spring.jpa.hibernate.ddl-auto=validate", "--spring.jpa.show-sql=false", "--spring.flyway.locations=classpath:db/migration",
                "--springdoc.swagger-ui.path=/swagger-ui.html", "--springdoc.api-docs.path=/v3/api-docs",
                "--app.admin.username=priority2_admin", "--app.admin.password=Disposable-only-P2!", "--backup.restore-enabled=false",
                "--statistics.shift-sales.recovery.enabled=false", "--spring.modulith.events.republish-outstanding-events-on-restart=false");
        origin = "http://127.0.0.1:" + app.getWebServer().getPort(); token = null;
    }
    private void login() throws Exception { token = request("POST", "/api/v1/auth/login", Map.of("username", "priority2_admin", "password", "Disposable-only-P2!"), 200).path("token").asText(); assertThat(token).isNotBlank(); }
    private JsonNode request(String method, String path, Object body, int expected) throws Exception {
        var builder = HttpRequest.newBuilder(URI.create(origin + path)).timeout(Duration.ofSeconds(30)).header("Content-Type", "application/json");
        if (token != null) builder.header("Authorization", "Bearer " + token);
        var response = http.send(builder.method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body))).build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as("%s %s: %s", method, path, response.body()).isEqualTo(expected);
        if (!path.contains("auth/login")) responses.add(Map.of("method", method, "path", path, "status", response.statusCode(), "response", json.readTree(response.body())));
        return json.readTree(response.body());
    }
    private int count(String table) { return jdbc.queryForObject("SELECT count(*) FROM " + table + " WHERE journal_date BETWEEN '2026-08-01' AND '2026-08-28'", Integer.class); }
    private String fingerprint() { return jdbc.queryForObject("SELECT md5(string_agg(row_to_json(t)::text, '' ORDER BY row_to_json(t)::text)) FROM (SELECT * FROM statistics_shift_sale WHERE journal_date BETWEEN '2026-08-01' AND '2026-08-28') t", String.class); }
    private void runFrontend() throws Exception {
        Path script = Path.of("../frontend/scripts/priority2-real.visual.mjs").toAbsolutePath().normalize();
        Path log = Path.of("target/priority2-real-browser/process.log"); Files.createDirectories(log.getParent());
        var process = new ProcessBuilder("node", script.toString(), origin).redirectErrorStream(true).redirectOutput(log.toFile());
        process.environment().put("PRIORITY2_DISPOSABLE_DATABASE", DATABASE); process.environment().put("PRIORITY2_TEST_TOKEN", token);
        process.environment().put("PRIORITY2_FIXTURE_YEAR", String.valueOf(fixtureYear));
        var browser = process.start(); boolean finished = browser.waitFor(150, java.util.concurrent.TimeUnit.SECONDS);
        if (!finished) { browser.descendants().forEach(ProcessHandle::destroyForcibly); browser.destroyForcibly(); }
        assertThat(finished).as("frontend timeout").isTrue();
        assertThat(browser.exitValue()).as("frontend real backend: %s", Files.readString(log)).isZero();
    }
}
