package com.edu.unicauca.gasstation.backend.inventory.api;

import com.edu.unicauca.gasstation.backend.inventory.api.dto.AutonomyThresholdRequest;
import com.edu.unicauca.gasstation.backend.inventory.domain.models.AutonomyThreshold;
import com.edu.unicauca.gasstation.backend.inventory.domain.services.AutonomyThresholdService;
import com.edu.unicauca.gasstation.backend.inventory.exception.AutonomyThresholdAlreadyExistsException;
import com.edu.unicauca.gasstation.backend.inventory.exception.AutonomyThresholdNotFoundException;
import com.edu.unicauca.gasstation.backend.inventory.exception.InvalidAutonomyThresholdException;
import com.edu.unicauca.gasstation.backend.inventory.infrastructure.mappers.AutonomyThresholdMapperImpl;
import com.edu.unicauca.gasstation.backend.security.infrastructure.jwt.JwtAuthenticationFilter;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Stream;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(
        controllers = AutonomyThresholdController.class,
        excludeFilters = @ComponentScan.Filter(
                type = FilterType.ASSIGNABLE_TYPE,
                classes = JwtAuthenticationFilter.class))
@AutoConfigureMockMvc(addFilters = false)
@TestPropertySource(properties = "server.port=0")
@Import(AutonomyThresholdMapperImpl.class)
class AutonomyThresholdControllerTest {

    private static final String URL = "/api/v1/inventory/autonomy-thresholds";
    private static final LocalDate FROM = LocalDate.of(2026, 8, 1);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private AutonomyThresholdService thresholdService;

    // ---------- POST ----------

    @Test
    void createReturnsCreatedWithTheThreshold() throws Exception {
        when(thresholdService.create(any(AutonomyThreshold.class))).thenReturn(threshold(7L, "5.0", "2.0"));

        postThreshold(validRequest())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(7))
                .andExpect(jsonPath("$.validFrom").value("2026-08-01"))
                .andExpect(jsonPath("$.warningDays").value(5.0))
                .andExpect(jsonPath("$.criticalDays").value(2.0))
                .andExpect(jsonPath("$.createdAt").value("2026-08-05T10:00:00"));
    }

    @Test
    void createSendsTheRequestDataToTheService() throws Exception {
        when(thresholdService.create(any(AutonomyThreshold.class))).thenReturn(threshold(7L, "5.0", "2.0"));

        postThreshold(validRequest()).andExpect(status().isCreated());

        verify(thresholdService).create(argThat(t -> t.getId() == null
                && t.getValidFrom().equals(FROM)
                && t.getWarningDays().compareTo(new BigDecimal("5")) == 0
                && t.getCriticalDays().compareTo(new BigDecimal("2")) == 0));
    }

    @ParameterizedTest(name = "{1}: {2}")
    @MethodSource("requestsRejectedByTheDto")
    void createRejectsAnInvalidRequest(Consumer<AutonomyThresholdRequest> change, String field, String message)
            throws Exception {
        AutonomyThresholdRequest request = validRequest();
        change.accept(request);

        postThreshold(request)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields[0].field").value(field))
                .andExpect(jsonPath("$.fields[0].message").value(message));
        verifyNoInteractions(thresholdService);
    }

    static Stream<Arguments> requestsRejectedByTheDto() {
        String positive = AutonomyThresholdRequest.DAYS_POSITIVE;
        String digits = AutonomyThresholdRequest.DAYS_DIGITS;
        return Stream.of(
                invalid(r -> r.setValidFrom(null), "validFrom", AutonomyThresholdRequest.VALID_FROM_REQUIRED),
                invalid(r -> r.setWarningDays(null), "warningDays", AutonomyThresholdRequest.WARNING_REQUIRED),
                invalid(r -> r.setCriticalDays(null), "criticalDays", AutonomyThresholdRequest.CRITICAL_REQUIRED),
                invalid(r -> r.setCriticalDays(new BigDecimal("0")), "criticalDays", positive),
                invalid(r -> r.setCriticalDays(new BigDecimal("-1")), "criticalDays", positive),
                invalid(r -> r.setWarningDays(new BigDecimal("2.55")), "warningDays", digits),
                invalid(r -> r.setWarningDays(new BigDecimal("1234")), "warningDays", digits));
    }

    private static Arguments invalid(Consumer<AutonomyThresholdRequest> change, String field, String message) {
        return Arguments.of(change, field, message);
    }

    @ParameterizedTest
    @MethodSource("createFailures")
    void createReturnsTheStatusAndMessageOfTheServiceError(RuntimeException failure, HttpStatus expected,
                                                           String error) throws Exception {
        when(thresholdService.create(any(AutonomyThreshold.class))).thenThrow(failure);

        postThreshold(validRequest())
                .andExpect(status().is(expected.value()))
                .andExpect(jsonPath("$.error").value(error))
                .andExpect(jsonPath("$.message").value(failure.getMessage()));
    }

    static Stream<Arguments> createFailures() {
        return Stream.of(
                Arguments.of(new InvalidAutonomyThresholdException(
                        "The critical threshold must be lower than the warning threshold"), HttpStatus.BAD_REQUEST,
                        "Invalid data"),
                Arguments.of(new AutonomyThresholdAlreadyExistsException(FROM), HttpStatus.CONFLICT, "Conflict"));
    }

    // ---------- GET ----------

    @Test
    void findAllReturnsTheThresholds() throws Exception {
        AutonomyThreshold september = threshold(2L, "7.0", "3.0");
        september.setValidFrom(LocalDate.of(2026, 9, 1));
        when(thresholdService.findAll()).thenReturn(List.of(september, threshold(1L, "5.0", "2.0")));

        mockMvc.perform(get(URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].validFrom").value("2026-09-01"))
                .andExpect(jsonPath("$[1].validFrom").value("2026-08-01"));
    }

    // ---------- PUT & DELETE ----------

    @Test
    void updateReturnsUpdatedThresholds() throws Exception {
        AutonomyThreshold updated = threshold(3L, "7.0", "3.0");
        updated.setValidFrom(LocalDate.of(2026, 9, 1));
        when(thresholdService.update(eq(3L), any(AutonomyThreshold.class))).thenReturn(updated);

        AutonomyThresholdRequest request = validRequest();
        request.setValidFrom(LocalDate.of(2026, 9, 1));
        request.setWarningDays(new BigDecimal("7.0"));
        request.setCriticalDays(new BigDecimal("3.0"));

        mockMvc.perform(put(URL + "/3")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(3))
                .andExpect(jsonPath("$.warningDays").value(7.0));
    }

    @ParameterizedTest
    @MethodSource("updateFailures")
    void updateReturnsTheStatusOfTheServiceError(RuntimeException failure, HttpStatus expected, String error)
            throws Exception {
        when(thresholdService.update(eq(3L), any(AutonomyThreshold.class))).thenThrow(failure);

        mockMvc.perform(put(URL + "/3")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validRequest())))
                .andExpect(status().is(expected.value()))
                .andExpect(jsonPath("$.error").value(error));
    }

    static Stream<Arguments> updateFailures() {
        return Stream.of(
                Arguments.of(new AutonomyThresholdNotFoundException(3L), HttpStatus.NOT_FOUND, "Not found"),
                Arguments.of(new AutonomyThresholdAlreadyExistsException(FROM), HttpStatus.CONFLICT, "Conflict"));
    }

    @Test
    void deleteReturnsNoContentWhenDeleted() throws Exception {
        mockMvc.perform(delete(URL + "/3"))
                .andExpect(status().isNoContent());

        verify(thresholdService).delete(3L);
    }

    @Test
    void deleteReturnsNotFoundWhenThresholdDoesNotExist() throws Exception {
        doThrow(new AutonomyThresholdNotFoundException(99L)).when(thresholdService).delete(99L);

        mockMvc.perform(delete(URL + "/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("Not found"));
    }

    // ---------- helpers ----------

    private AutonomyThresholdRequest validRequest() {
        AutonomyThresholdRequest request = new AutonomyThresholdRequest();
        request.setValidFrom(FROM);
        request.setWarningDays(new BigDecimal("5"));
        request.setCriticalDays(new BigDecimal("2"));
        return request;
    }

    private AutonomyThreshold threshold(Long id, String warning, String critical) {
        AutonomyThreshold threshold = new AutonomyThreshold();
        threshold.setId(id);
        threshold.setValidFrom(FROM);
        threshold.setWarningDays(new BigDecimal(warning));
        threshold.setCriticalDays(new BigDecimal(critical));
        threshold.setCreatedAt(LocalDateTime.of(2026, 8, 5, 10, 0));
        return threshold;
    }

    private ResultActions postThreshold(AutonomyThresholdRequest request) throws Exception {
        return mockMvc.perform(MockMvcRequestBuilders.post(URL)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)));
    }
}