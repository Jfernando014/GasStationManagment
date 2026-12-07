package com.edu.unicauca.gasstation.backend.statistics.infrastructure.listeners;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.edu.unicauca.gasstation.backend.sales.SalesTargetDistributionTestData;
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
    private final ObjectMapper json = new ObjectMapper().enable(com.fasterxml.jackson.databind.DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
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
            assertAugustReporting();
            configureWorkbookTargets();
            var product = request("POST", "/api/v1/inventory/products", Map.of("code", "SCRUM107-ADDITIVE", "name", "Test additive",
                    "category", "ADITIVO", "price", 12.5, "active", true), 201);
            request("POST", "/api/v1/incentives/rules", Map.of("productId", product.path("id").asLong(), "valuePerUnit", 1000,
                    "validFrom", DATE, "reason", "Isolated close fixture"), 201);
            assertThat(request("GET", "/api/v1/journals/history?yearMonth=2026-08", null, 200).path("days").size())
                    .isEqualTo(31);
            assertThat(request("GET", "/api/v1/journals/history/2026-08-10", null, 200).path("vendorSales").size())
                    .isPositive();

            // New operational day outside the seed's 28 immutable closed days; real confirmation and Sales APIs.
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
            for (int step : List.of(2, 3)) {
                assertThat(request("POST", "/api/v1/journals/" + journalId + "/steps/" + step + "/complete", null, 200)
                        .path("status").asText()).isEqualTo("COMPLETED");
            }
            var cash = request("GET", "/api/v1/sales/cash-balance/" + DATE, null, 200);
            var planilla = cash.findValue("planillaCashBalance");
            assertThat(planilla != null && planilla.isNumber()).isTrue();
            request("PUT", "/api/v1/sales/cash-balance/" + DATE + "/dominus",
                    Map.of("accumulatedBalance", planilla.decimalValue().setScale(2, java.math.RoundingMode.HALF_EVEN)), 200);
            for (int step : List.of(4, 5)) {
                assertThat(request("POST", "/api/v1/journals/" + journalId + "/steps/" + step + "/complete", null, 200)
                        .path("status").asText()).isEqualTo("COMPLETED");
            }
            var closed = request("POST", "/api/v1/journals/" + journalId + "/close", null, 200);
            assertThat(closed.path("status").asText()).isEqualTo("CLOSED");
            assertThat(closed.path("steps").findValuesAsText("status")).containsOnly("COMPLETED").hasSize(6);
            assertThat(jdbc.queryForObject("SELECT status FROM statistics_journal_sales WHERE journal_date = ?::date",
                    String.class, DATE)).isEqualTo("PROCESSED");
            assertThat(jdbc.queryForObject("SELECT count(*) FROM statistics_shift_sale WHERE journal_date = ?::date",
                    Integer.class, DATE)).isEqualTo(assigned.size());
            var daily = request("GET", "/api/v1/sales/targets/compliance?category=FUEL_AGGREGATE&from=" + DATE + "&to=" + DATE, null, 200);
            assertThat(daily.path("workers").findValuesAsText("source")).anyMatch(source -> source.contains("REPARTO OFICIAL"));
            assertThat(daily.path("workers").findValues("percent").stream().filter(node -> !node.isNull())).hasSize(assigned.size());
            assertThat(daily.path("global").path("sales").decimalValue()).isEqualByComparingTo(new BigDecimal("12.345").multiply(BigDecimal.valueOf(assigned.size())));
            var completeBasket = request("GET", "/api/v1/sales/statistics/basket?from=" + DATE + "&to=" + DATE, null, 200);
            assertThat(completeBasket.path("confirmedAmounts").path("amount").decimalValue()).isEqualByComparingTo(BigDecimal.valueOf(25L * assigned.size()));
            assertThat(completeBasket.path("charts").path("availability").asText()).isEqualTo("AVAILABLE");
            assertThat(completeBasket.path("summary").path("quantity").decimalValue()).isEqualByComparingTo(BigDecimal.valueOf(2L * assigned.size()));
            var incentives = request("GET", "/api/v1/statistics/seller-performance/incentives?month=2026-08&date=" + DATE
                    + "&vendorDocument=" + workerId, null, 200);
            assertThat(incentives.path("daily").path("total").decimalValue()).isEqualByComparingTo("2000");
            assertThat(incentives.path("state").asText()).isEqualTo("PARTIAL");
            assertThat(incentives.path("monthTotal").decimalValue()).isEqualByComparingTo("2000");
            var performance = request("GET", "/api/v1/statistics/seller-performance?from=" + DATE + "&to=" + DATE
                    + "&measure=FUEL_GALLONS&historicalReference=true", null, 200);
            assertThat(performance.path("comparison").path("baselineDefinition").asText()).isEqualTo("PRIOR_CONFIRMED_EQUIVALENT_SELLER_SHIFTS");
            assertThat(performance.path("comparison").path("sellers").size()).isEqualTo(assigned.size());
            for (var scenario : performance.path("comparison").path("sellers")) {
                boolean night = scenario.path("scenario").path("period").asText().equals("NIGHT");
                var average = jdbc.queryForObject("SELECT round(avg(motor_gallons+diesel_gallons+extra_gallons+maxpro_gallons),2) "
                        + "FROM statistics_shift_sale WHERE journal_date < ?::date AND extract(isodow FROM journal_date)=6 "
                        + "AND effective_role=? AND (worked_code='NOCHE')=?", BigDecimal.class, DATE,
                        scenario.path("scenario").path("effectiveRole").asText(), night);
                assertThat(scenario.path("stationAverage").decimalValue()).isEqualByComparingTo(average);
            }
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

    private void assertAugustReporting() throws Exception {
        assertThat(jdbc.queryForObject("SHOW server_version_num", Integer.class)).isBetween(160000, 169999);
        assertThat(jdbc.queryForObject("SELECT max(version::int) FROM flyway_schema_history", Integer.class)).isEqualTo(53);
        var subtotal = jdbc.queryForObject("SELECT sum(basket_dominus_amount_cop) FROM statistics_shift_sale", BigDecimal.class);
        assertThat(subtotal).isEqualByComparingTo("7180900");
        var basket = request("GET", "/api/v1/sales/statistics/basket?from=2026-08-01&to=2026-08-28", null, 200);
        assertThat(basket.path("confirmedAmounts").path("amount").decimalValue()).isEqualByComparingTo(subtotal);
        assertThat(basket.path("confirmedAmounts").path("sellers").size()).isEqualTo(4);
        assertThat(basket.path("charts").path("reason").asText()).isEqualTo("BASKET_DETAIL_INCOMPLETE");
        var partial = request("GET", "/api/v1/sales/statistics/basket?from=2026-08-01&to=2026-08-31", null, 200);
        assertThat(partial.path("confirmedAmounts").path("availability").asText()).isEqualTo("PARTIAL");
        assertThat(partial.path("confirmedAmounts").path("sellerAvailability").asText()).isEqualTo("PARTIAL");
        assertThat(partial.path("confirmedAmounts").path("amount").decimalValue()).isEqualByComparingTo(subtotal);
        var absent = request("GET", "/api/v1/sales/statistics/basket?from=2026-07-01&to=2026-07-02", null, 200);
        assertThat(absent.path("confirmedAmounts").path("amount").isNull()).isTrue();
        var range = "?from=2026-08-01&to=2026-08-28&category=FUEL_AGGREGATE";
        var averages = request("GET", "/api/v1/sales/averages" + range, null, 200);
        assertThat(averages.path("sellers").size()).isEqualTo(78);
        assertThat(averages.path("observations").size()).isEqualTo(56);
        var carlos = jdbc.queryForObject("SELECT id::text FROM worker WHERE document='SIN-ASIGNAR-CARLOS'", String.class);
        var monica = jdbc.queryForObject("SELECT id::text FROM worker WHERE document='52875796'", String.class);
        assertThat(workerPerformance(carlos).path("closedShifts").path("total").asInt()).isEqualTo(18);
        assertThat(workerPerformance(monica).path("closedShifts").path("total").asInt()).isEqualTo(22);
        var performance = request("GET", "/api/v1/statistics/seller-performance?from=2026-08-01&to=2026-08-28&measure=FUEL_GALLONS", null, 200);
        var partialPerformance = request("GET", "/api/v1/statistics/seller-performance?from=2026-08-01&to=2026-08-31&measure=FUEL_GALLONS", null, 200);
        assertThat(partialPerformance.path("normalization").path("availability").asText()).isEqualTo("PARTIAL");
        assertThat(partialPerformance.path("normalization").path("sellers").findValuesAsText("multiplierSource")).isNotEmpty()
                .allMatch(source -> source.contains("PARTIAL_HISTORY"));
        for (var row : performance.path("normalization").path("sellers")) {
            boolean night = row.path("scenario").path("period").asText().equals("NIGHT");
            var factor = jdbc.queryForObject("WITH sales AS (SELECT worked_code, motor_gallons+diesel_gallons+extra_gallons+maxpro_gallons AS gallons "
                    + "FROM statistics_shift_sale) SELECT round(avg(gallons)/(avg(gallons) FILTER (WHERE (worked_code='NOCHE')=?)),12) FROM sales",
                    BigDecimal.class, night);
            assertThat(row.path("multiplier").decimalValue()).isEqualByComparingTo(factor);
        }
        assertThat(averages.path("analysis").path("series").findValues("average").stream().map(JsonNode::decimalValue))
                .containsExactly(new BigDecimal("564.99"), new BigDecimal("324.51"));
        var comparison = request("POST", "/api/v1/sales/scenarios/compare", Map.of("from", "2026-08-01", "to", "2026-08-28",
                "category", "FUEL_AGGREGATE", "outputScale", 2, "first", Map.of("dayOfWeek", "MONDAY", "journey", "DAY"),
                "second", Map.of("dayOfWeek", "MONDAY", "journey", "NIGHT")), 200);
        assertThat(comparison.path("analysis").path("series").findValues("average").stream().map(JsonNode::decimalValue))
                .containsExactly(new BigDecimal("573.74"), new BigDecimal("305.74"));
        var trend = request("GET", "/api/v1/sales/statistics/trends" + range + "&period=DAY", null, 200);
        var station = java.util.stream.StreamSupport.stream(trend.path("series").spliterator(), false)
                .filter(row -> row.path("id").asText().equals("station/total")).findFirst().orElseThrow();
        var gallons = jdbc.queryForObject("SELECT sum(motor_gallons+diesel_gallons+extra_gallons+maxpro_gallons) FROM statistics_shift_sale", BigDecimal.class);
        assertThat(gallons).isEqualByComparingTo("24905.884");
        assertThat(station.path("points").findValues("value").stream().map(JsonNode::decimalValue).reduce(BigDecimal.ZERO, BigDecimal::add)).isEqualByComparingTo(gallons);
        var balance = request("GET", "/api/v1/reports/balance/data?from=2026-08-01&to=2026-08-31", null, 200);
        assertThat(balance.path("totalBasket").decimalValue()).isEqualByComparingTo(subtotal);
        assertThat(balance.path("missingDates").size()).isEqualTo(3);
        var pptx = http.send(HttpRequest.newBuilder(URI.create(origin + "/api/v1/reports/balance?from=2026-08-01&to=2026-08-28"))
                .header("Authorization", "Bearer " + token).GET().build(), HttpResponse.BodyHandlers.ofByteArray());
        assertThat(pptx.statusCode()).isEqualTo(200);
        try (var deck = new org.apache.poi.xslf.usermodel.XMLSlideShow(new java.io.ByteArrayInputStream(pptx.body()))) {
            assertThat(deck.getSlides()).isNotEmpty();
        }
    }

    private void configureWorkbookTargets() throws Exception {
        var workbookWorkers = List.of("SIN-ASIGNAR-ANA", "SIN-ASIGNAR-CARLOS", "SIN-ASIGNAR-WILTOM", "52875796");
        var roster = SalesTargetDistributionTestData.workbookSchedule().stream().map(row -> {
            var assignment = row.assignment();
            return new Object[]{assignment.date(), assignment.shiftCode(), workbookWorkers.get((int) assignment.workerId().getLeastSignificantBits() - 1)};
        }).toList();
        jdbc.batchUpdate("INSERT INTO shift_assignment(worker_id,work_date,shift_code_id,origin) "
                + "SELECT w.id, ?, s.id, 'MANUAL' FROM worker w CROSS JOIN shift_code s WHERE s.code=? AND w.document=? "
                + "ON CONFLICT(worker_id,work_date) DO UPDATE SET shift_code_id=excluded.shift_code_id", roster);
        var profile = request("POST", "/api/v1/sales/distribution-profiles", SalesTargetDistributionTestData.workbook(), 201);
        var target = request("POST", "/api/v1/sales/targets", Map.of("year", 2026, "month", 8,
                "category", "FUEL_AGGREGATE", "unit", "GALLONS", "value", 26920), 201);
        request("POST", "/api/v1/sales/targets", Map.of("year", 2026, "month", 8,
                "category", "BASKET", "unit", "COP", "value", 8400000), 201);
        for (var entry : Map.of("MOTOR", 24250, "DIESEL", 2000, "EXTRA", 450, "MAX_PRO", 220).entrySet()) {
            request("POST", "/api/v1/sales/fuel-targets/monthly/" + entry.getKey() + "?year=2026&month=8",
                    Map.of("amount", entry.getValue(), "source", "PRESUPUESTO 2026 L5:L8"), 201);
        }
        var budget = request("GET", "/api/v1/sales/fuel-targets/monthly/status?year=2026&month=8", null, 200);
        assertThat(budget.path("state").asText()).isEqualTo("CONSISTENT");
        var view = request("GET", "/api/v1/sales/targets/" + target.path("id").asText() + "/distribution/view?source=PLANNED&outputScale=6&profileId=" + profile.path("id").asText(), null, 200);
        assertThat(view.path("state").asText()).isEqualTo("PROJECTION");
        assertThat(view.path("uncoveredHours").size()).isEqualTo(3);
        assertThat(view.path("total").path("official").decimalValue()).isEqualByComparingTo("26920");
        var targets = List.of("7414.913969", "7249.958644", "7340.380066", "4914.747322");
        for (int index = 0; index < workbookWorkers.size(); index++) {
            var id = jdbc.queryForObject("SELECT id::text FROM worker WHERE document=?", String.class, workbookWorkers.get(index));
            assertThat(view.path("byWorker").path(id).path("official").decimalValue())
                    .isCloseTo(new BigDecimal(targets.get(index)), org.assertj.core.data.Offset.offset(new BigDecimal("0.0005")));
        }
        var week = request("GET", "/api/v1/sales/targets/compliance?category=FUEL_AGGREGATE&from=2026-08-03&to=2026-08-09", null, 200);
        assertThat(week.path("global").path("target").decimalValue()).isEqualByComparingTo("6730");
        assertThat(week.path("workers").findValues("percent").stream().filter(node -> !node.isNull())).isNotEmpty();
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
