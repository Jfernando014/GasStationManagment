package com.edu.unicauca.gasstation.backend.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.edu.unicauca.gasstation.backend.testsupport.FullBackendIntegrationTestBase;
import com.fasterxml.jackson.databind.JsonNode;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/**
 * End-to-end backend integration test of the daily operational journal lifecycle (Steps 1 through 6) over real
 * authenticated REST endpoints, real PostgreSQL + Flyway migrations, all five Spring Modulith {@code JournalClosedEvent}
 * listeners, read-only closing locks, and post-close Excel report exports.
 */
class JournalLifecycleIntegrationTest extends FullBackendIntegrationTestBase {

    private static final String WORKER_DOCUMENT = "9001001001";
    private static final String WORKER_NAME = "Carlos Perez";
    private static final String SHIFT_CODE = "DIA";
    private static final String ADDITIVE_SKU = "AD-INT-01";

    @Test
    void executesFullSixStepLifecycleClosesReadOnlyPropagatesAllListenersAndExportsReports() throws Exception {
        String token = loginAsAdmin();
        LocalDate journalDate = LocalDate.now(java.time.ZoneId.of("America/Bogota"));
        LocalDate previousDay = journalDate.minusDays(1);
        LocalDate previousWeekSameDay = journalDate.minusWeeks(1);
        LocalDate emptyReportDate = journalDate.plusDays(15);

        // --- Operational master setup via authenticated REST endpoints ---
        UUID titularRoleId = findTitularRoleId(token);
        UUID workerId = createWorker(token, WORKER_NAME, WORKER_DOCUMENT, titularRoleId);
        registerFuelPrice(token, "MOTOR", new BigDecimal("16330"), previousWeekSameDay);
        long gaugeTableId = createGaugeTable(token);
        long motorTankId = createMotorTank(token, gaugeTableId);
        long thresholdId = createAutonomyThreshold(token, previousWeekSameDay,
                new BigDecimal("5.0"), new BigDecimal("2.0"));

        // Historical same-weekday sale (100 gal MOTOR) for real autonomy calculation (400 / 100 = 4.00 days)
        registerVendorClose(token, previousWeekSameDay, WORKER_DOCUMENT, WORKER_NAME, SHIFT_CODE,
                new BigDecimal("100000"), BigDecimal.ZERO, new BigDecimal("100"),
                BigDecimal.ZERO, new BigDecimal("100000"), List.of());

        // Previous day tank reading (80 cm -> 620 - 20 dead volume = 600 gal) for real variation calculation
        saveTankMeasurement(token, previousDay, motorTankId, new BigDecimal("80.0"));

        // Opening cash balance for Step 4 cash balance reconciliation
        registerInitialCashBalance(token, journalDate, new BigDecimal("500000"));

        // --- Open journal ---
        ResponseEntity<JsonNode> opened = postJson("/api/v1/journals/open?date=" + journalDate, null, token);
        assertThat(opened.getStatusCode()).isEqualTo(HttpStatus.OK);
        long journalId = opened.getBody().path("id").asLong();
        assertThat(opened.getBody().path("status").asText()).isEqualTo("OPEN");
        assertThat(opened.getBody().path("consecutive").asLong()).isEqualTo(1L);
        assertThat(opened.getBody().path("steps")).hasSize(6);

        // Precondition check: Step 3 and Step 5 cannot complete before Step 2
        assertThat(postJson("/api/v1/journals/" + journalId + "/steps/3/complete", null, token).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);
        assertThat(postJson("/api/v1/journals/" + journalId + "/steps/5/complete", null, token).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);

        // --- Step 1: Schedule shift and confirm effective day staff ---
        ResponseEntity<JsonNode> assigned = putJson("/api/shifts/schedule/assignments", Map.of(
                "workerId", workerId.toString(),
                "date", journalDate.toString(),
                "shiftCode", SHIFT_CODE
        ), token);
        assertThat(assigned.getStatusCode()).isEqualTo(HttpStatus.OK);

        ResponseEntity<JsonNode> confirmedStaff = postJson(
                "/api/shifts/day-staff/" + journalDate + "/confirmation",
                Map.of("novelties", List.of()),
                token);
        assertThat(confirmedStaff.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(confirmedStaff.getBody().path("step1Status").asText()).isEqualTo("CONFIRMED");

        // --- Step 2: Register vendor shift close (200 gal MOTOR + Credibanco + 3 additive units) ---
        List<Map<String, Object>> products = List.of(Map.of(
                "sku", ADDITIVE_SKU,
                "productName", "Aditivo Integracion",
                "category", "ADITIVO",
                "unitsSold", 3,
                "unitPrice", new BigDecimal("15000"),
                "totalAmount", new BigDecimal("45000")
        ));
        registerVendorClose(token, journalDate, WORKER_DOCUMENT, WORKER_NAME, SHIFT_CODE,
                new BigDecimal("250000"), new BigDecimal("200000"), new BigDecimal("200"),
                new BigDecimal("45000"), new BigDecimal("450000"), products);

        ResponseEntity<JsonNode> step2 = postJson(
                "/api/v1/journals/" + journalId + "/steps/2/complete", null, token);
        assertThat(step2.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(step2.getBody().path("status").asText()).isEqualTo("COMPLETED");

        // --- Step 3: Preview Credibanco commission reconciliation and complete ---
        ResponseEntity<JsonNode> step3Preview = getJson(
                "/api/v1/journals/" + journalId + "/steps/3/reconciliation", token);
        assertThat(step3Preview.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(step3Preview.getBody().path("totalCredibanco").decimalValue())
                .isEqualByComparingTo("200000");
        assertThat(step3Preview.getBody().path("commissionRate").decimalValue())
                .isEqualByComparingTo("0.0265");
        assertThat(step3Preview.getBody().path("expectedCommission").decimalValue())
                .isEqualByComparingTo("5300.00");
        assertThat(step3Preview.getBody().path("reconciles").asBoolean()).isTrue();

        ResponseEntity<JsonNode> step3 = postJson(
                "/api/v1/journals/" + journalId + "/steps/3/complete", null, token);
        assertThat(step3.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(step3.getBody().path("status").asText()).isEqualTo("COMPLETED");

        // --- Step 4: Verify Dominus requirement, save Dominus balance (500k + 250k = 750k), and complete ---
        assertThat(postJson("/api/v1/journals/" + journalId + "/steps/4/complete", null, token).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);

        ResponseEntity<JsonNode> dominus = putJson(
                "/api/v1/sales/cash-balance/" + journalDate + "/dominus",
                Map.of("accumulatedBalance", new BigDecimal("750000")),
                token);
        assertThat(dominus.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(dominus.getBody().path("canComplete").asBoolean()).isTrue();
        assertThat(dominus.getBody().path("differenceStatus").asText()).isEqualTo("CUADRA");

        ResponseEntity<JsonNode> step4 = postJson(
                "/api/v1/journals/" + journalId + "/steps/4/complete", null, token);
        assertThat(step4.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(step4.getBody().path("status").asText()).isEqualTo("COMPLETED");

        // --- Step 5: Save tank measurement (50 cm -> 400 gal; variation = 0; autonomy = 4.00 days -> WARNING) ---
        saveTankMeasurement(token, journalDate, motorTankId, new BigDecimal("50.0"));

        ResponseEntity<JsonNode> initialAlerts = getJson("/api/v1/inventory/alerts", token);
        assertThat(initialAlerts.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(initialAlerts.getBody()).hasSize(1);
        long alertId = initialAlerts.getBody().get(0).path("id").asLong();
        assertThat(initialAlerts.getBody().get(0).path("level").asText()).isEqualTo("WARNING");
        assertThat(initialAlerts.getBody().get(0).path("status").asText()).isEqualTo("ACTIVE");

        // Mark alert READ and tighten threshold to criticalDays = 4.5 so Step 6's JournalClosingInventoryListener
        // unmistakably proves it reconciled on JournalClosedEvent by escalating the alert back to CRITICAL / ACTIVE.
        assertThat(putJson("/api/v1/inventory/alerts/" + alertId + "/read", null, token).getStatusCode())
                .isEqualTo(HttpStatus.OK);
        assertThat(putJson("/api/v1/inventory/autonomy-thresholds/" + thresholdId, Map.of(
                "validFrom", previousWeekSameDay.toString(),
                "warningDays", new BigDecimal("6.0"),
                "criticalDays", new BigDecimal("4.5")
        ), token).getStatusCode()).isEqualTo(HttpStatus.OK);

        ResponseEntity<JsonNode> step5 = postJson(
                "/api/v1/journals/" + journalId + "/steps/5/complete", null, token);
        assertThat(step5.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(step5.getBody().path("status").asText()).isEqualTo("COMPLETED");

        // --- Step 6: Observations, cell note, closing summary, and journal close ---
        assertThat(putJson("/api/v1/journals/" + journalId + "/observations",
                Map.of("observations", "Cierre sin novedades en pista"), token).getStatusCode())
                .isEqualTo(HttpStatus.OK);
        assertThat(putJson("/api/v1/journals/" + journalId + "/steps/2/observations",
                Map.of("observations", "Turno diurno cuadrado"), token).getStatusCode())
                .isEqualTo(HttpStatus.OK);
        assertThat(putJson("/api/v1/journals/" + journalId + "/notes", Map.of(
                "stepNumber", 2,
                "columnKey", "vendor_" + WORKER_DOCUMENT,
                "fieldKey", "cash",
                "note", "Efectivo verificado en oficina"
        ), token).getStatusCode()).isEqualTo(HttpStatus.OK);

        ResponseEntity<JsonNode> summary = getJson(
                "/api/v1/journals/" + journalId + "/closing-summary", token);
        assertThat(summary.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(summary.getBody().path("completedStepsCount").asInt()).isEqualTo(5);
        assertThat(summary.getBody().path("vendorsWithShortageCount").asInt()).isZero();
        assertThat(summary.getBody().path("vendorsWithSurplusCount").asInt()).isZero();
        assertThat(summary.getBody().path("fuelVariations")).hasSize(1);
        assertThat(summary.getBody().path("fuelVariations").get(0).path("fuelName").asText()).isEqualTo("Motor");
        assertThat(summary.getBody().path("fuelVariations").get(0).path("status").asText()).isEqualTo("NORMAL");
        assertThat(summary.getBody().path("fuelVariations").get(0).path("variationGallons").decimalValue())
                .isEqualByComparingTo("0");
        assertThat(summary.getBody().path("newAutonomyAlerts")).hasSize(1);

        ResponseEntity<JsonNode> closed = postJson("/api/v1/journals/" + journalId + "/close", null, token);
        assertThat(closed.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(closed.getBody().path("status").asText()).isEqualTo("CLOSED");
        assertThat(closed.getBody().path("closedAt").isNull()).isFalse();

        // --- Read-only lock verification after Step 6 close ---
        assertThat(postJson("/api/v1/journals/" + journalId + "/close", null, token).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);
        assertThat(putJson("/api/v1/journals/" + journalId + "/observations",
                Map.of("observations", "Intento post cierre"), token).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);
        assertThat(putJson("/api/v1/journals/" + journalId + "/notes", Map.of(
                "stepNumber", 2,
                "columnKey", "vendor_" + WORKER_DOCUMENT,
                "fieldKey", "cash",
                "note", "Intento post cierre"
        ), token).getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(postJson("/api/v1/journals/" + journalId + "/steps/2/complete", null, token).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);
        assertThat(delete("/api/v1/sales/vendor-closes?date=" + journalDate, token).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);
        assertThat(delete("/api/v1/sales/cash-balance/" + journalDate + "/dominus", token).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);

        // --- Listener 1 (sales / @ApplicationModuleListener async): Savings fund daily contribution ---
        await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> {
            Integer totalPubs = jdbc.queryForObject("SELECT COUNT(*) FROM event_publication", Integer.class);
            Integer incompletePubs = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM event_publication WHERE completion_date IS NULL", Integer.class);
            assertThat(totalPubs).isGreaterThanOrEqualTo(1);
            assertThat(incompletePubs).isZero();
        });

        ResponseEntity<JsonNode> savingsBalance = getJson(
                "/api/v1/sales/savings-fund/balance?date=" + journalDate, token);
        assertThat(savingsBalance.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(savingsBalance.getBody().path("balance").decimalValue()).isEqualByComparingTo("250000");

        // --- Listener 2 (workers): Worked hours persisted from confirmed day staff ---
        ResponseEntity<JsonNode> workerHours = getJson("/api/v1/workers/hours/" + journalDate, token);
        assertThat(workerHours.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(workerHours.getBody().path("sync").path("status").asText()).isEqualTo("PROCESSED");
        assertThat(workerHours.getBody().path("sync").path("noveltiesApplied").asBoolean()).isTrue();
        assertThat(workerHours.getBody().path("workers")).hasSize(1);
        assertThat(workerHours.getBody().path("workers").get(0).path("workedCode").asText()).isEqualTo(SHIFT_CODE);
        assertThat(workerHours.getBody().path("workers").get(0).path("totalHours").asInt()).isEqualTo(12);

        // --- Listener 3 (incentives): Additive sales units persisted ---
        ResponseEntity<JsonNode> additiveSales = getJson(
                "/api/v1/incentives/additive-sales/" + journalDate, token);
        assertThat(additiveSales.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(additiveSales.getBody().path("sync").path("status").asText()).isEqualTo("PROCESSED");
        assertThat(additiveSales.getBody().path("sales")).hasSize(1);
        assertThat(additiveSales.getBody().path("sales").get(0).path("vendorDocument").asText())
                .isEqualTo(WORKER_DOCUMENT);
        assertThat(additiveSales.getBody().path("sales").get(0).path("sku").asText()).isEqualTo(ADDITIVE_SKU);
        assertThat(additiveSales.getBody().path("sales").get(0).path("units").asInt()).isEqualTo(3);

        // --- Listener 4 (inventory): Autonomy alert reconciled & escalated on close ---
        ResponseEntity<JsonNode> reconciledAlerts = getJson("/api/v1/inventory/alerts", token);
        assertThat(reconciledAlerts.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(reconciledAlerts.getBody()).hasSize(1);
        assertThat(reconciledAlerts.getBody().get(0).path("fuelType").asText()).isEqualTo("MOTOR");
        assertThat(reconciledAlerts.getBody().get(0).path("level").asText()).isEqualTo("CRITICAL");
        assertThat(reconciledAlerts.getBody().get(0).path("status").asText()).isEqualTo("ACTIVE");

        // --- Listener 5 (statistics): Shift sales history snapshot & seller performance endpoint ---
        Map<String, Object> processingRow = jdbc.queryForMap(
                "SELECT status, sale_count, journal_id FROM statistics_journal_sales WHERE journal_date = ?",
                journalDate);
        assertThat(processingRow.get("status")).isEqualTo("PROCESSED");
        assertThat(((Number) processingRow.get("sale_count")).intValue()).isEqualTo(1);
        assertThat(((Number) processingRow.get("journal_id")).longValue()).isEqualTo(journalId);

        Map<String, Object> saleRow = jdbc.queryForMap(
                "SELECT vendor_document, worked_code, effective_role, motor_gallons, total_delivered_cop "
                        + "FROM statistics_shift_sale WHERE journal_date = ?",
                journalDate);
        assertThat(saleRow.get("vendor_document")).isEqualTo(WORKER_DOCUMENT);
        assertThat(saleRow.get("worked_code")).isEqualTo(SHIFT_CODE);
        assertThat(saleRow.get("effective_role")).isEqualTo("TITULAR");
        assertThat((BigDecimal) saleRow.get("motor_gallons")).isEqualByComparingTo("200");
        assertThat((BigDecimal) saleRow.get("total_delivered_cop")).isEqualByComparingTo("450000");

        ResponseEntity<JsonNode> sellerPerformance = getJson(
                "/api/v1/statistics/seller-performance?from=" + journalDate + "&to=" + journalDate
                        + "&measure=FUEL_GALLONS",
                token);
        assertThat(sellerPerformance.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(sellerPerformance.getBody().path("compliance").path("sellers")).hasSize(1);
        assertThat(sellerPerformance.getBody().path("compliance").path("sellers").get(0).path("sales").decimalValue())
                .isEqualByComparingTo("200");

        // --- Post-close Excel reports & regression guard for empty dates ---
        assertValidXlsx(getBytes("/api/v1/sales/downloads/" + journalDate + "/sales-sheet", token));
        assertValidXlsx(getBytes("/api/v1/sales/downloads/" + journalDate + "/lubricants-and-misc", token));
        assertValidXlsx(getBytes("/api/v1/reports/variation/" + journalDate, token));
        assertValidXlsx(getBytes("/api/v1/reports/dominus-complement/" + journalDate, token));

        ResponseEntity<byte[]> emptyVariation = getBytes("/api/v1/reports/variation/" + emptyReportDate, token);
        assertThat(emptyVariation.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    private UUID findTitularRoleId(String token) {
        ResponseEntity<JsonNode> catalog = getJson("/api/shifts/catalog/" + SHIFT_CODE, token);
        assertThat(catalog.getStatusCode()).isEqualTo(HttpStatus.OK);
        return UUID.fromString(catalog.getBody().path("role").path("id").asText());
    }

    private UUID createWorker(String token, String fullName, String document, UUID roleId) {
        ResponseEntity<JsonNode> created = postJson("/api/workers", Map.of(
                "fullName", fullName,
                "document", document,
                "roleId", roleId.toString()
        ), token);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return UUID.fromString(created.getBody().path("id").asText());
    }

    private void registerFuelPrice(String token, String fuelType, BigDecimal price, LocalDate validFrom) {
        ResponseEntity<JsonNode> created = postJson("/api/v1/inventory/fuel-prices", Map.of(
                "fuelType", fuelType,
                "pricePerGallon", price,
                "validFrom", validFrom.toString()
        ), token);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    }

    private long createGaugeTable(String token) {
        ResponseEntity<JsonNode> created = postJson("/api/v1/inventory/gauge-tables", Map.of(
                "name", "Tabla Integracion Motor",
                "points", List.of(
                        Map.of("heightCm", new BigDecimal("0.0"), "volumeGallons", new BigDecimal("20")),
                        Map.of("heightCm", new BigDecimal("50.0"), "volumeGallons", new BigDecimal("420")),
                        Map.of("heightCm", new BigDecimal("80.0"), "volumeGallons", new BigDecimal("620")),
                        Map.of("heightCm", new BigDecimal("100.0"), "volumeGallons", new BigDecimal("820"))
                )
        ), token);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return created.getBody().path("id").asLong();
    }

    private long createMotorTank(String token, long gaugeTableId) {
        ResponseEntity<JsonNode> created = postJson("/api/v1/inventory/tanks", Map.of(
                "code", "T1-INT",
                "name", "Tanque Motor Integracion",
                "fuelType", "MOTOR",
                "maxCapacityGallons", new BigDecimal("3000"),
                "maxHeightCm", new BigDecimal("100"),
                "toleranceCm", new BigDecimal("1"),
                "gaugeTableId", gaugeTableId
        ), token);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return created.getBody().path("id").asLong();
    }

    private long createAutonomyThreshold(String token, LocalDate validFrom,
                                         BigDecimal warningDays, BigDecimal criticalDays) {
        ResponseEntity<JsonNode> created = postJson("/api/v1/inventory/autonomy-thresholds", Map.of(
                "validFrom", validFrom.toString(),
                "warningDays", warningDays,
                "criticalDays", criticalDays
        ), token);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return created.getBody().path("id").asLong();
    }

    private void saveTankMeasurement(String token, LocalDate date, long tankId, BigDecimal heightCm) {
        ResponseEntity<JsonNode> saved = putJson("/api/v1/inventory/measurements/" + date, Map.of(
                "readings", List.of(Map.of(
                        "tankId", tankId,
                        "heightCm", heightCm
                ))
        ), token);
        assertThat(saved.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    private void registerInitialCashBalance(String token, LocalDate date, BigDecimal amount) {
        ResponseEntity<JsonNode> created = postJson("/api/v1/sales/cash/movements", Map.of(
                "type", "INITIAL_BALANCE",
                "date", date.toString(),
                "amount", amount,
                "description", "Saldo inicial integracion"
        ), token);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    }

    private void registerVendorClose(
            String token, LocalDate date, String document, String name, String shiftName,
            BigDecimal cash, BigDecimal credibanco, BigDecimal gallonsMotor,
            BigDecimal basketAmount, BigDecimal totalDelivered, List<Map<String, Object>> products) {
        ResponseEntity<JsonNode> response = postJson("/api/v1/sales/vendor-closes?date=" + date, Map.of(
                "journalDate", date.toString(),
                "closes", List.of(Map.ofEntries(
                        Map.entry("vendorDocument", document),
                        Map.entry("vendorName", name),
                        Map.entry("shiftName", shiftName),
                        Map.entry("pumpNumber", 1),
                        Map.entry("cash", cash),
                        Map.entry("ga", BigDecimal.ZERO),
                        Map.entry("credibanco", credibanco),
                        Map.entry("qr", BigDecimal.ZERO),
                        Map.entry("redemptions", BigDecimal.ZERO),
                        Map.entry("totalDelivered", totalDelivered),
                        Map.entry("gallonsMotor", gallonsMotor),
                        Map.entry("gallonsDiesel", BigDecimal.ZERO),
                        Map.entry("gallonsExtra", BigDecimal.ZERO),
                        Map.entry("gallonsMaxpro", BigDecimal.ZERO),
                        Map.entry("basketDominusAmount", basketAmount),
                        Map.entry("dominusTirilla", totalDelivered),
                        Map.entry("products", products)
                ))
        ), token);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    private static void assertValidXlsx(ResponseEntity<byte[]> response) throws Exception {
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isNotNull().hasSizeGreaterThan(100);
        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(response.getBody()))) {
            assertThat(workbook.getNumberOfSheets()).isGreaterThanOrEqualTo(1);
        }
    }
}
