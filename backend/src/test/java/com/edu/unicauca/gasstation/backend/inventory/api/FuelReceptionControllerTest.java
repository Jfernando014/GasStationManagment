package com.edu.unicauca.gasstation.backend.inventory.api;

import com.edu.unicauca.gasstation.backend.inventory.api.dto.FuelReceptionRequest;
import com.edu.unicauca.gasstation.backend.inventory.domain.models.FuelReception;
import com.edu.unicauca.gasstation.backend.inventory.domain.services.FuelReceptionService;
import com.edu.unicauca.gasstation.backend.inventory.exception.FuelReceptionNotFoundException;
import com.edu.unicauca.gasstation.backend.inventory.exception.InvalidFuelReceptionException;
import com.edu.unicauca.gasstation.backend.inventory.exception.ReceptionExceedsCapacityException;
import com.edu.unicauca.gasstation.backend.inventory.exception.TankNotFoundException;
import com.edu.unicauca.gasstation.backend.inventory.infrastructure.mappers.FuelReceptionMapperImpl;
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

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Stream;

import static com.edu.unicauca.gasstation.backend.inventory.MeasurementTestData.reception;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.edu.unicauca.gasstation.backend.security.infrastructure.jwt.JwtService;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(
        controllers = FuelReceptionController.class,
        excludeFilters = @ComponentScan.Filter(
                type = FilterType.ASSIGNABLE_TYPE,
                classes = JwtAuthenticationFilter.class))
@AutoConfigureMockMvc(addFilters = false)
@TestPropertySource(properties = "server.port=0")
@Import(FuelReceptionMapperImpl.class)
class FuelReceptionControllerTest {

    private static final String URL = "/api/v1/inventory/receptions";
    private static final LocalDate DATE = LocalDate.of(2026, 8, 5);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private FuelReceptionService receptionService;

    // ---------- POST ----------

    @Test
    void createReturnsCreatedWithTheReception() throws Exception {
        when(receptionService.create(any(FuelReception.class))).thenReturn(reception(1L, 1L, DATE, "3970"));

        post(validRequest())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.tankId").value(1))
                .andExpect(jsonPath("$.receptionDate").value("2026-08-05"))
                .andExpect(jsonPath("$.gallons").value(3970))
                .andExpect(jsonPath("$.supplier").value("Terpel"));
    }

    @Test
    void createSendsTheRequestDataToTheService() throws Exception {
        when(receptionService.create(any(FuelReception.class))).thenReturn(reception(1L, 1L, DATE, "3970"));

        post(validRequest()).andExpect(status().isCreated());

        verify(receptionService).create(argThat(r -> r.getId() == null
                && r.getTankId().equals(1L)
                && r.getReceptionDate().equals(DATE)
                && r.getGallons().compareTo(new BigDecimal("3970")) == 0
                && r.getSupplier().equals("Terpel")));
    }

    @ParameterizedTest(name = "{1}: {2}")
    @MethodSource("requestsRejectedByTheDto")
    void createRejectsAnInvalidRequest(Consumer<FuelReceptionRequest> change, String field, String message)
            throws Exception {
        FuelReceptionRequest request = validRequest();
        change.accept(request);

        post(request)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields[0].field").value(field))
                .andExpect(jsonPath("$.fields[0].message").value(message));
        verifyNoInteractions(receptionService);
    }

    static Stream<Arguments> requestsRejectedByTheDto() {
        return Stream.of(
                invalid(r -> r.setGallons(new BigDecimal("0")), "gallons", FuelReceptionRequest.GALLONS_POSITIVE),
                invalid(r -> r.setGallons(new BigDecimal("-5")), "gallons", FuelReceptionRequest.GALLONS_POSITIVE),
                invalid(r -> r.setGallons(null), "gallons", FuelReceptionRequest.GALLONS_REQUIRED),
                invalid(r -> r.setGallons(new BigDecimal("1234567")), "gallons", FuelReceptionRequest.GALLONS_DIGITS),
                invalid(r -> r.setGallons(new BigDecimal("10.123")), "gallons", FuelReceptionRequest.GALLONS_DIGITS),
                invalid(r -> r.setReceptionDate(null), "receptionDate", FuelReceptionRequest.DATE_INVALID),
                invalid(r -> r.setTankId(null), "tankId", FuelReceptionRequest.TANK_REQUIRED),
                invalid(r -> r.setSupplier("   "), "supplier", FuelReceptionRequest.SUPPLIER_REQUIRED),
                invalid(r -> r.setSupplier("x".repeat(101)), "supplier", FuelReceptionRequest.SUPPLIER_SIZE));
    }

    private static Arguments invalid(Consumer<FuelReceptionRequest> change, String field, String message) {
        return Arguments.of(change, field, message);
    }

    @Test
    void createRejectsAQuantityThatIsNotANumber() throws Exception {
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tankId\":1,\"receptionDate\":\"2026-08-05\",\"gallons\":\"abc\",\"supplier\":\"Terpel\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Invalid data"));
        verifyNoInteractions(receptionService);
    }

    @ParameterizedTest
    @MethodSource("createFailures")
    void createReturnsTheStatusAndMessageOfTheServiceError(RuntimeException failure, HttpStatus expected,
                                                           String error) throws Exception {
        when(receptionService.create(any(FuelReception.class))).thenThrow(failure);

        post(validRequest())
                .andExpect(status().is(expected.value()))
                .andExpect(jsonPath("$.error").value(error))
                .andExpect(jsonPath("$.message").value(failure.getMessage()));
    }

    static Stream<Arguments> createFailures() {
        return Stream.of(
                Arguments.of(new ReceptionExceedsCapacityException(), HttpStatus.CONFLICT, "Conflict"),
                Arguments.of(new InvalidFuelReceptionException(FuelReceptionRequest.DATE_INVALID),
                        HttpStatus.BAD_REQUEST, "Invalid data"),
                Arguments.of(new TankNotFoundException(99L), HttpStatus.NOT_FOUND, "Not found"));
    }

    // ---------- PUT ----------

    @Test
    void updateReturnsTheUpdatedReception() throws Exception {
        when(receptionService.update(eq(7L), any(FuelReception.class))).thenReturn(reception(7L, 1L, DATE, "3970"));

        putReception(7L, validRequest())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(7));
    }

    @ParameterizedTest
    @MethodSource("updateFailures")
    void updateReturnsTheStatusAndMessageOfTheServiceError(RuntimeException failure, HttpStatus expected,
                                                           String error) throws Exception {
        when(receptionService.update(eq(7L), any(FuelReception.class))).thenThrow(failure);

        putReception(7L, validRequest())
                .andExpect(status().is(expected.value()))
                .andExpect(jsonPath("$.error").value(error))
                .andExpect(jsonPath("$.message").value(failure.getMessage()));
    }

    static Stream<Arguments> updateFailures() {
        return Stream.of(
                Arguments.of(new FuelReceptionNotFoundException(7L), HttpStatus.NOT_FOUND, "Not found"),
                Arguments.of(new ReceptionExceedsCapacityException(), HttpStatus.CONFLICT, "Conflict"));
    }

    @Test
    void updateRejectsAnInvalidBody() throws Exception {
        FuelReceptionRequest request = validRequest();
        request.setGallons(BigDecimal.ZERO);

        putReception(7L, request).andExpect(status().isBadRequest());
        verifyNoInteractions(receptionService);
    }

    // ---------- GET ----------

    @Test
    void findByIdReturnsTheReception() throws Exception {
        when(receptionService.findById(7L)).thenReturn(reception(7L, 1L, DATE, "3970"));

        mockMvc.perform(get(URL + "/7"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(7))
                .andExpect(jsonPath("$.supplier").value("Terpel"));
    }

    @Test
    void findByIdReturnsNotFoundWhenTheReceptionDoesNotExist() throws Exception {
        when(receptionService.findById(99L)).thenThrow(new FuelReceptionNotFoundException(99L));

        mockMvc.perform(get(URL + "/99")).andExpect(status().isNotFound());
    }

    @Test
    void searchPassesTheFiltersToTheService() throws Exception {
        LocalDate from = LocalDate.of(2026, 8, 1);
        LocalDate to = LocalDate.of(2026, 8, 31);
        when(receptionService.search(1L, from, to)).thenReturn(List.of(
                reception(2L, 1L, DATE, "200"), reception(1L, 1L, from, "100")));

        mockMvc.perform(get(URL).param("tankId", "1").param("from", "2026-08-01").param("to", "2026-08-31"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(2))
                .andExpect(jsonPath("$[1].id").value(1));
    }

    @Test
    void searchWithoutFiltersReturnsAnEmptyListWhenThereAreNoReceptions() throws Exception {
        when(receptionService.search(null, null, null)).thenReturn(List.of());

        mockMvc.perform(get(URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void searchReturnsBadRequestWhenTheStartDateIsAfterTheEndDate() throws Exception {
        when(receptionService.search(null, LocalDate.of(2026, 9, 1), LocalDate.of(2026, 8, 1)))
                .thenThrow(new InvalidFuelReceptionException("The start date cannot be after the end date"));

        mockMvc.perform(get(URL).param("from", "2026-09-01").param("to", "2026-08-01"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Invalid data"))
                .andExpect(jsonPath("$.message").value("The start date cannot be after the end date"));
    }

    @Test
    void searchRejectsAnInvalidDate() throws Exception {
        mockMvc.perform(get(URL).param("from", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("The value of parameter 'from' is invalid"));
        verifyNoInteractions(receptionService);
    }

    // ---------- helpers ----------

    private FuelReceptionRequest validRequest() {
        FuelReceptionRequest request = new FuelReceptionRequest();
        request.setTankId(1L);
        request.setReceptionDate(DATE);
        request.setGallons(new BigDecimal("3970"));
        request.setSupplier("Terpel");
        return request;
    }

    private ResultActions post(FuelReceptionRequest request) throws Exception {
        return mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(URL)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)));
    }

    private ResultActions putReception(Long id, FuelReceptionRequest request) throws Exception {
        return mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(URL + "/" + id)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)));
    }
}