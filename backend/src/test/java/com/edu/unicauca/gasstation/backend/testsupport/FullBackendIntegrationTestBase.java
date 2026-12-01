package com.edu.unicauca.gasstation.backend.testsupport;

import static org.assertj.core.api.Assertions.assertThat;

import com.edu.unicauca.gasstation.backend.GasStationApplication;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Shared full-application integration test base backed by the real PostgreSQL Testcontainer ({@link SharedPostgres})
 * and real Flyway migrations ({@code V1}..{@code V48}) without dev seed data.
 *
 * <p>Subclasses declare no extra Spring context annotations or mocks so Spring caches and reuses a single
 * {@link GasStationApplication} context across the entire integration test suite.
 */
@SpringBootTest(
        classes = GasStationApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "server.port=0",
                "spring.jpa.hibernate.ddl-auto=validate",
                "spring.jpa.show-sql=false",
                "spring.flyway.locations=classpath:db/migration",
                "springdoc.swagger-ui.path=/swagger-ui.html",
                "springdoc.api-docs.path=/v3/api-docs"
        })
public abstract class FullBackendIntegrationTestBase {

    private static final String ADMIN_USERNAME = "admin";
    private static final String ADMIN_PASSWORD = "admin123";

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        SharedPostgres.useDatabase(registry, "full_backend_integration");
    }

    @LocalServerPort
    protected int port;

    protected TestRestTemplate rest;

    @Autowired
    protected JdbcTemplate jdbc;

    @Autowired
    protected ObjectMapper objectMapper;

    @BeforeEach
    void resetOperationalTables() {
        if (rest == null) {
            rest = new TestRestTemplate(new RestTemplateBuilder()
                    .rootUri("http://localhost:" + port)
                    .requestFactory(JdkClientHttpRequestFactory.class));
        }
        jdbc.execute("""
                TRUNCATE TABLE
                    event_publication,
                    journal_cell_notes,
                    journal_files,
                    journal_steps,
                    journals,
                    vendor_close_products,
                    vendor_shift_closes,
                    dominus_cash_balance,
                    cash_movement,
                    savings_fund_movement,
                    shift_novelty,
                    shift_assignment,
                    worker,
                    worker_day_hours_segment,
                    worker_day_hours,
                    worker_hours_sync,
                    incentive_additive_sale,
                    incentive_journal_sync,
                    statistics_shift_sale,
                    statistics_journal_sales,
                    inventory_alert,
                    tank_reading,
                    tank_measurement,
                    fuel_reception,
                    autonomy_threshold,
                    tank,
                    gauge_point,
                    gauge_table,
                    fuel_price,
                    ui_color_setting
                RESTART IDENTITY CASCADE
                """);
    }

    protected String loginAsAdmin() {
        ResponseEntity<JsonNode> response = rest.postForEntity(
                "/api/v1/auth/login",
                Map.of("username", ADMIN_USERNAME, "password", ADMIN_PASSWORD),
                JsonNode.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isNotNull();
        String token = response.getBody().path("token").asText();
        assertThat(token).isNotBlank();
        return token;
    }

    protected HttpHeaders bearerHeaders(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        headers.setContentType(MediaType.APPLICATION_JSON);
        return headers;
    }

    protected ResponseEntity<JsonNode> getJson(String url, String token) {
        HttpHeaders headers = new HttpHeaders();
        if (token != null) {
            headers.setBearerAuth(token);
        }
        return rest.exchange(url, HttpMethod.GET, new HttpEntity<>(headers), JsonNode.class);
    }

    protected ResponseEntity<JsonNode> postJson(String url, Object body, String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        if (body != null) {
            headers.setContentType(MediaType.APPLICATION_JSON);
        }
        return rest.exchange(url, HttpMethod.POST, new HttpEntity<>(body, headers), JsonNode.class);
    }

    protected ResponseEntity<JsonNode> putJson(String url, Object body, String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        if (body != null) {
            headers.setContentType(MediaType.APPLICATION_JSON);
        }
        return rest.exchange(url, HttpMethod.PUT, new HttpEntity<>(body, headers), JsonNode.class);
    }

    protected ResponseEntity<String> delete(String url, String token) {
        HttpHeaders headers = new HttpHeaders();
        if (token != null) {
            headers.setBearerAuth(token);
        }
        return rest.exchange(url, HttpMethod.DELETE, new HttpEntity<>(headers), String.class);
    }

    protected ResponseEntity<byte[]> getBytes(String url, String token) {
        HttpHeaders headers = new HttpHeaders();
        if (token != null) {
            headers.setBearerAuth(token);
        }
        return rest.exchange(url, HttpMethod.GET, new HttpEntity<>(headers), byte[].class);
    }
}
