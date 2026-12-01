package com.edu.unicauca.gasstation.backend.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.edu.unicauca.gasstation.backend.testsupport.FullBackendIntegrationTestBase;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/**
 * Full-stack integration tests covering JWT authentication boundaries, Flyway {@code V48} persistent UI color settings,
 * and open-journal step reset endpoints against real PostgreSQL.
 */
class SecurityAndAppearanceIntegrationTest extends FullBackendIntegrationTestBase {

    @Test
    void enforcesJwtSecurityBoundariesAndAuthenticatesSeededAdmin() {
        ResponseEntity<String> ping = rest.getForEntity("/test/ping", String.class);
        assertThat(ping.getStatusCode()).isEqualTo(HttpStatus.OK);

        ResponseEntity<String> unauthenticated = rest.getForEntity("/api/v1/color-settings", String.class);
        assertThat(unauthenticated.getStatusCode().value()).isIn(401, 403);

        HttpHeaders tamperedHeaders = new HttpHeaders();
        tamperedHeaders.setBearerAuth("eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiJhZG1pbiJ9.invalid-signature");
        ResponseEntity<String> tampered = rest.exchange(
                "/api/v1/color-settings", HttpMethod.GET, new HttpEntity<>(tamperedHeaders), String.class);
        assertThat(tampered.getStatusCode().value()).isIn(401, 403);

        ResponseEntity<JsonNode> badCredentials = rest.postForEntity(
                "/api/v1/auth/login",
                Map.of("username", "admin", "password", "wrong-password"),
                JsonNode.class);
        assertThat(badCredentials.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);

        String token = loginAsAdmin();
        ResponseEntity<JsonNode> authenticated = getJson("/api/v1/color-settings", token);
        assertThat(authenticated.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(authenticated.getBody()).isNotNull();
        assertThat(authenticated.getBody().path("fuels")).isNotEmpty();
        assertThat(authenticated.getBody().path("shifts")).isNotEmpty();
    }

    @Test
    void persistsValidatesAndResetsColorSettingsInFlywayV48Schema() {
        String token = loginAsAdmin();

        ResponseEntity<JsonNode> updated = putJson(
                "/api/v1/color-settings/FUEL/MOTOR",
                Map.of("colorHex", "#0F766E"),
                token);
        assertThat(updated.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(findColor(updated.getBody().path("fuels"), "MOTOR").path("colorHex").asText())
                .isEqualTo("#0F766E");
        assertThat(findColor(updated.getBody().path("fuels"), "MOTOR").path("customized").asBoolean())
                .isTrue();

        ResponseEntity<JsonNode> reloaded = getJson("/api/v1/color-settings", token);
        assertThat(reloaded.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(findColor(reloaded.getBody().path("fuels"), "MOTOR").path("colorHex").asText())
                .isEqualTo("#0F766E");

        ResponseEntity<JsonNode> lowContrast = putJson(
                "/api/v1/color-settings/FUEL/MOTOR",
                Map.of("colorHex", "#FFFFFF"),
                token);
        assertThat(lowContrast.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);

        ResponseEntity<String> reset = delete("/api/v1/color-settings/FUEL/MOTOR", token);
        assertThat(reset.getStatusCode()).isEqualTo(HttpStatus.OK);

        ResponseEntity<JsonNode> afterReset = getJson("/api/v1/color-settings", token);
        assertThat(afterReset.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(findColor(afterReset.getBody().path("fuels"), "MOTOR").path("customized").asBoolean())
                .isFalse();
    }

    @Test
    void resetsOpenJournalStep2AndStep4BackToPending() {
        String token = loginAsAdmin();
        LocalDate date = LocalDate.now();

        ResponseEntity<JsonNode> opened = postJson("/api/v1/journals/open?date=" + date, null, token);
        assertThat(opened.getStatusCode()).isEqualTo(HttpStatus.OK);
        long journalId = opened.getBody().path("id").asLong();

        ResponseEntity<JsonNode> cashInit = postJson("/api/v1/sales/cash/movements", Map.of(
                "type", "INITIAL_BALANCE",
                "date", date.toString(),
                "amount", new BigDecimal("500000"),
                "description", "Saldo inicial integracion"
        ), token);
        assertThat(cashInit.getStatusCode()).isEqualTo(HttpStatus.CREATED);

        ResponseEntity<JsonNode> closes = postJson("/api/v1/sales/vendor-closes?date=" + date, Map.of(
                "journalDate", date.toString(),
                "closes", List.of(Map.ofEntries(
                        Map.entry("vendorDocument", "9002002002"),
                        Map.entry("vendorName", "Monica Diaz"),
                        Map.entry("shiftName", "DIA"),
                        Map.entry("pumpNumber", 1),
                        Map.entry("cash", new BigDecimal("100000")),
                        Map.entry("ga", BigDecimal.ZERO),
                        Map.entry("credibanco", new BigDecimal("50000")),
                        Map.entry("qr", BigDecimal.ZERO),
                        Map.entry("redemptions", BigDecimal.ZERO),
                        Map.entry("totalDelivered", new BigDecimal("150000")),
                        Map.entry("gallonsMotor", new BigDecimal("50")),
                        Map.entry("gallonsDiesel", BigDecimal.ZERO),
                        Map.entry("gallonsExtra", BigDecimal.ZERO),
                        Map.entry("gallonsMaxpro", BigDecimal.ZERO),
                        Map.entry("basketDominusAmount", BigDecimal.ZERO),
                        Map.entry("dominusTirilla", new BigDecimal("150000")),
                        Map.entry("products", List.of())
                ))
        ), token);
        assertThat(closes.getStatusCode()).isEqualTo(HttpStatus.OK);

        assertThat(postJson("/api/v1/journals/" + journalId + "/steps/2/complete", null, token).getStatusCode())
                .isEqualTo(HttpStatus.OK);
        assertThat(postJson("/api/v1/journals/" + journalId + "/steps/3/complete", null, token).getStatusCode())
                .isEqualTo(HttpStatus.OK);

        ResponseEntity<JsonNode> dominus = putJson(
                "/api/v1/sales/cash-balance/" + date + "/dominus",
                Map.of("accumulatedBalance", new BigDecimal("600000")),
                token);
        assertThat(dominus.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(postJson("/api/v1/journals/" + journalId + "/steps/4/complete", null, token).getStatusCode())
                .isEqualTo(HttpStatus.OK);

        assertThat(delete("/api/v1/sales/cash-balance/" + date + "/dominus", token).getStatusCode())
                .isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(delete("/api/v1/sales/vendor-closes?date=" + date, token).getStatusCode())
                .isEqualTo(HttpStatus.NO_CONTENT);

        ResponseEntity<JsonNode> reloaded = postJson("/api/v1/journals/open?date=" + date, null, token);
        assertThat(reloaded.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(stepStatus(reloaded.getBody(), 2)).isEqualTo("PENDING");
        assertThat(stepStatus(reloaded.getBody(), 4)).isEqualTo("PENDING");

        ResponseEntity<JsonNode> remainingCloses = getJson("/api/v1/sales/vendor-closes?date=" + date, token);
        assertThat(remainingCloses.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(remainingCloses.getBody()).isEmpty();
    }

    private static JsonNode findColor(JsonNode list, String key) {
        for (JsonNode item : list) {
            if (key.equals(item.path("key").asText())) {
                return item;
            }
        }
        throw new AssertionError("Color entry not found for key " + key);
    }

    private static String stepStatus(JsonNode journal, int stepNumber) {
        for (JsonNode step : journal.path("steps")) {
            if (step.path("stepNumber").asInt() == stepNumber) {
                return step.path("status").asText();
            }
        }
        throw new AssertionError("Step " + stepNumber + " not found");
    }
}
