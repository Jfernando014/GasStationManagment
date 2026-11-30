package com.edu.unicauca.gasstation.backend.sales.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.edu.unicauca.gasstation.backend.sales.domain.services.CashService;
import com.edu.unicauca.gasstation.backend.sales.domain.services.SavingsFundService;
import com.edu.unicauca.gasstation.backend.sales.exception.DuplicateContributionException;
import com.edu.unicauca.gasstation.backend.sales.exception.InsufficientFundException;
import com.edu.unicauca.gasstation.backend.sales.exception.InvalidCashMovementException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultMatcher;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class FundAndCashExceptionHandlerTest {

    private FundAndCashExceptionHandler handler;
    private SavingsFundService savingsFundService;
    private CashService cashService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        handler = new FundAndCashExceptionHandler();
        savingsFundService = mock(SavingsFundService.class);
        cashService = mock(CashService.class);

        SavingsFundController savingsController = new SavingsFundController(savingsFundService);
        CashController cashController = new CashController(cashService);

        mockMvc = MockMvcBuilders.standaloneSetup(savingsController, cashController)
                .setControllerAdvice(handler)
                .build();
    }

    @ParameterizedTest(name = "{3}")
    @MethodSource("handledExceptions")
    void answersEachDomainExceptionWithItsStandardCodeAndTitle(
            Function<FundAndCashExceptionHandler, ProblemDetail> handle, HttpStatus status, String title, String code,
            String detail) {
        ProblemDetail problem = handle.apply(handler);

        assertEquals(status.value(), problem.getStatus());
        assertEquals(title, problem.getTitle());
        assertEquals(code, problem.getProperties().get("code"));
        assertNotNull(problem.getDetail());
        if (detail != null) {
            assertEquals(detail, problem.getDetail());
        }
    }

    static Stream<Arguments> handledExceptions() {
        String zero = "El valor del movimiento no puede ser cero";
        return Stream.of(
                handled(h -> h.handleDuplicateContribution(new DuplicateContributionException(
                                LocalDate.of(2026, 8, 1))),
                        HttpStatus.CONFLICT, "Conflict", "DUPLICATE_CONTRIBUTION",
                        "Ya existe un aporte registrado para la fecha 2026-08-01"),
                handled(h -> h.handleInsufficientFund(new InsufficientFundException(BigDecimal.valueOf(100),
                                BigDecimal.valueOf(500), LocalDate.of(2026, 8, 1))),
                        HttpStatus.CONFLICT, "Conflict", "INSUFFICIENT_FUNDS", null),
                handled(h -> h.handleInvalidCashMovement(new InvalidCashMovementException(zero)),
                        HttpStatus.BAD_REQUEST, "Bad Request", "INVALID_CASH_MOVEMENT", zero));
    }

    private static Arguments handled(Function<FundAndCashExceptionHandler, ProblemDetail> handle, HttpStatus status,
                                     String title, String code, String detail) {
        return Arguments.of(handle, status, title, code, detail);
    }

    @ParameterizedTest(name = "{1}")
    @MethodSource("badRequests")
    void aBadRequestGets400WithItsCode(MockHttpServletRequestBuilder request, String code, ResultMatcher detail,
                                       ResultMatcher errors) throws Exception {
        mockMvc.perform(request)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(code))
                .andExpect(jsonPath("$.title").value("Bad Request"))
                .andExpect(detail)
                .andExpect(errors);
    }

    static Stream<Arguments> badRequests() {
        String contributions = "/api/v1/sales/savings-fund/contributions";
        ResultMatcher notChecked = result -> { };
        return Stream.of(
                Arguments.of(post(contributions).contentType(MediaType.APPLICATION_JSON)
                                .content("{\"date\":null,\"amount\":-100}"),
                        "VALIDATION_ERROR",
                        jsonPath("$.detail").value("La solicitud contiene datos no válidos"),
                        jsonPath("$.errors").isArray()),
                Arguments.of(post(contributions).contentType(MediaType.APPLICATION_JSON).content("{invalid-json"),
                        "MALFORMED_REQUEST", jsonPath("$.detail").value("El cuerpo de la solicitud no es válido"),
                        notChecked),
                Arguments.of(get("/api/v1/sales/savings-fund/balance").param("date", "not-a-date"),
                        "INVALID_PARAMETER", notChecked, notChecked));
    }

    @Test
    void duplicateContributionViaEndpointReturns409() throws Exception {
        when(savingsFundService.registerContribution(any(), any(), any()))
                .thenThrow(new DuplicateContributionException(LocalDate.of(2026, 8, 1)));

        mockMvc.perform(post("/api/v1/sales/savings-fund/contributions")
                        .principal(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"2026-08-01\",\"amount\":250000}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_CONTRIBUTION"))
                .andExpect(jsonPath("$.title").value("Conflict"))
                .andExpect(jsonPath("$.detail").value("Ya existe un aporte registrado para la fecha 2026-08-01"));
    }

    private UsernamePasswordAuthenticationToken admin() {
        return new UsernamePasswordAuthenticationToken(
                "admin", "unused", List.of(new SimpleGrantedAuthority("ADMIN")));
    }
}
