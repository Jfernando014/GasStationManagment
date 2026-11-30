package com.edu.unicauca.gasstation.backend.inventory.api;

import com.edu.unicauca.gasstation.backend.inventory.ProductCategory;
import com.edu.unicauca.gasstation.backend.inventory.api.dto.InitialStockRequest;
import com.edu.unicauca.gasstation.backend.inventory.api.dto.StockAdjustmentRequest;
import com.edu.unicauca.gasstation.backend.inventory.api.dto.StockEntryRequest;
import com.edu.unicauca.gasstation.backend.inventory.api.dto.StockTransferRequest;
import com.edu.unicauca.gasstation.backend.inventory.domain.models.LocationStock;
import com.edu.unicauca.gasstation.backend.inventory.domain.models.ProductStock;
import com.edu.unicauca.gasstation.backend.inventory.domain.models.SalesSyncResult;
import com.edu.unicauca.gasstation.backend.inventory.domain.models.StockLocation;
import com.edu.unicauca.gasstation.backend.inventory.domain.models.StockMovement;
import com.edu.unicauca.gasstation.backend.inventory.domain.models.StockStatus;
import com.edu.unicauca.gasstation.backend.inventory.domain.services.ProductStockService;
import com.edu.unicauca.gasstation.backend.inventory.exception.InvalidStockMovementException;
import com.edu.unicauca.gasstation.backend.inventory.exception.NoSalesDataException;
import com.edu.unicauca.gasstation.backend.inventory.exception.ProductNotFoundException;
import com.edu.unicauca.gasstation.backend.inventory.exception.StockConflictException;
import com.edu.unicauca.gasstation.backend.inventory.infrastructure.mappers.ProductStockMapperImpl;
import com.edu.unicauca.gasstation.backend.security.infrastructure.jwt.JwtAuthenticationFilter;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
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

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(
        controllers = ProductStockController.class,
        excludeFilters = @ComponentScan.Filter(
                type = FilterType.ASSIGNABLE_TYPE,
                classes = JwtAuthenticationFilter.class))
@AutoConfigureMockMvc(addFilters = false)
@TestPropertySource(properties = "server.port=0")
@Import(ProductStockMapperImpl.class)
class ProductStockControllerTest {

    private static final String URL = "/api/v1/inventory/product-stock";
    private static final LocalDate DATE = LocalDate.of(2026, 8, 5);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private ProductStockService stockService;

    // ---------- initial stock ----------

    @Test
    void initialStockReturnsCreatedWithOneMovementPerLocation() throws Exception {
        when(stockService.registerInitial(1L, 12, 5, DATE)).thenReturn(List.of(
                movement(1L, StockLocation.OFFICE, "INITIAL", 12), movement(2L, StockLocation.COUNTER, "INITIAL", 5)));

        postJson("/initial", initialRequest("12", "5"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].location").value("OFFICE"))
                .andExpect(jsonPath("$[0].movementType").value("INITIAL"))
                .andExpect(jsonPath("$[0].quantity").value(12))
                .andExpect(jsonPath("$[1].location").value("COUNTER"))
                .andExpect(jsonPath("$[1].quantity").value(5));
        verify(stockService).registerInitial(eq(1L), eq(12), eq(5), eq(DATE));
    }

    @Test
    void initialStockAcceptsZero() throws Exception {
        when(stockService.registerInitial(1L, 0, 0, DATE)).thenReturn(List.of());

        postJson("/initial", initialRequest("0", "0")).andExpect(status().isCreated());
    }

    // ---------- requests rejected by the DTO ----------

    @ParameterizedTest(name = "{0}: {2}")
    @MethodSource("requestsRejectedByTheDto")
    void rejectsAnInvalidRequestBeforeReachingTheService(String path, Object request, String field, String message)
            throws Exception {
        postJson(path, request)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields[0].field").value(field))
                .andExpect(jsonPath("$.fields[0].message").value(message));
        verifyNoInteractions(stockService);
    }

    static Stream<Arguments> requestsRejectedByTheDto() {
        String initial = InitialStockRequest.INITIAL_INVALID;
        return Stream.of(
                Arguments.of("/initial", initialRequest("-1", "5"), "officeQuantity", initial),
                Arguments.of("/initial", initialRequest("2.5", "5"), "officeQuantity", initial),
                Arguments.of("/initial", initialRequest("5", "-1"), "counterQuantity", initial),
                Arguments.of("/initial", initialRequest("5", "2.5"), "counterQuantity", initial),
                Arguments.of("/initial", with(initialRequest("5", "5"), r -> r.setCounterQuantity(null)),
                        "counterQuantity", initial),
                Arguments.of("/initial", with(initialRequest("5", "5"), r -> r.setProductId(null)),
                        "productId", InitialStockRequest.PRODUCT_REQUIRED),
                Arguments.of("/initial", with(initialRequest("5", "5"), r -> r.setJournalDate(null)),
                        "journalDate", InitialStockRequest.DATE_REQUIRED),
                Arguments.of("/entries", entryRequest("0"), "quantity", StockEntryRequest.QUANTITY_POSITIVE),
                Arguments.of("/entries", entryRequest("-3"), "quantity", StockEntryRequest.QUANTITY_POSITIVE),
                Arguments.of("/entries", entryRequest("2.5"), "quantity", StockEntryRequest.QUANTITY_DIGITS),
                Arguments.of("/entries", entryRequest("1234567"), "quantity", StockEntryRequest.QUANTITY_DIGITS),
                Arguments.of("/entries", with(entryRequest("30"), r -> r.setNote("x".repeat(201))),
                        "note", StockEntryRequest.NOTE_SIZE),
                Arguments.of("/transfers", transferRequest("0"), "quantity", StockTransferRequest.QUANTITY_POSITIVE),
                Arguments.of("/adjustments", adjustmentRequest("-2", "   "),
                        "reason", StockAdjustmentRequest.REASON_REQUIRED),
                Arguments.of("/adjustments", adjustmentRequest("1.5", "Reason"),
                        "quantity", StockAdjustmentRequest.QUANTITY_DIGITS),
                Arguments.of("/adjustments", with(adjustmentRequest("2", "Reason"), r -> r.setLocation(null)),
                        "location", StockAdjustmentRequest.LOCATION_REQUIRED));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "/initial     | {'productId':1,'officeQuantity':'abc','counterQuantity':5,'journalDate':'2026-08-05'}",
            "/adjustments | {'productId':1,'location':'BASEMENT','quantity':2,'journalDate':'2026-08-05','reason':'R'}"},
            quoteCharacter = '"')
    void rejectsABodyThatCannotBeRead(String path, String json) throws Exception {
        postRaw(path, json.replace('\'', '"'))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Invalid data"));
        verifyNoInteractions(stockService);
    }

    @Test
    void initialStockReturnsConflictWhenItWasAlreadyRegistered() throws Exception {
        when(stockService.registerInitial(1L, 12, 5, DATE))
                .thenThrow(new StockConflictException("The initial stock of the product was already registered"));

        postJson("/initial", initialRequest("12", "5"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("Conflict"))
                .andExpect(jsonPath("$.message").value("The initial stock of the product was already registered"));
    }

    @Test
    void initialStockReturnsNotFoundForAnUnknownProduct() throws Exception {
        when(stockService.registerInitial(1L, 12, 5, DATE)).thenThrow(new ProductNotFoundException(1L));

        postJson("/initial", initialRequest("12", "5")).andExpect(status().isNotFound());
    }

    // ---------- entries ----------

    @Test
    void entryReturnsCreatedWithTheMovement() throws Exception {
        when(stockService.registerEntry(1L, 30, DATE, "Invoice 12"))
                .thenReturn(movement(7L, StockLocation.OFFICE, "ENTRY", 30));

        postJson("/entries", entryRequest("30"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(7))
                .andExpect(jsonPath("$.movementType").value("ENTRY"))
                .andExpect(jsonPath("$.quantity").value(30));
        verify(stockService).registerEntry(eq(1L), eq(30), eq(DATE), eq("Invoice 12"));
    }

    @Test
    void entryReturnsBadRequestWhenTheServiceRejectsIt() throws Exception {
        when(stockService.registerEntry(1L, 30, DATE, "Invoice 12"))
                .thenThrow(new InvalidStockMovementException("The product is inactive"));

        postJson("/entries", entryRequest("30"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Invalid data"))
                .andExpect(jsonPath("$.message").value("The product is inactive"));
    }

    // ---------- transfers ----------

    @Test
    void transferReturnsCreatedWithBothLines() throws Exception {
        when(stockService.registerTransfer(1L, 10, DATE, "Restock")).thenReturn(List.of(
                movement(8L, StockLocation.OFFICE, "TRANSFER", -10),
                movement(9L, StockLocation.COUNTER, "TRANSFER", 10)));

        postJson("/transfers", transferRequest("10"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$[0].location").value("OFFICE"))
                .andExpect(jsonPath("$[0].quantity").value(-10))
                .andExpect(jsonPath("$[1].location").value("COUNTER"))
                .andExpect(jsonPath("$[1].quantity").value(10));
    }

    @Test
    void transferReturnsConflictWhenTheOfficeDoesNotHaveEnoughUnits() throws Exception {
        when(stockService.registerTransfer(1L, 10, DATE, "Restock"))
                .thenThrow(new StockConflictException("The office does not have enough units for the transfer"));

        postJson("/transfers", transferRequest("10"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("Conflict"));
    }

    // ---------- adjustments ----------

    @Test
    void adjustmentReturnsCreatedAndAcceptsANegativeQuantity() throws Exception {
        when(stockService.registerAdjustment(1L, StockLocation.COUNTER, -2, DATE, "Damaged"))
                .thenReturn(movement(10L, StockLocation.COUNTER, "ADJUSTMENT", -2));

        postJson("/adjustments", adjustmentRequest("-2", "Damaged"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.movementType").value("ADJUSTMENT"))
                .andExpect(jsonPath("$.quantity").value(-2));
        verify(stockService).registerAdjustment(eq(1L), eq(StockLocation.COUNTER), eq(-2), eq(DATE), eq("Damaged"));
    }

    @Test
    void adjustmentReturnsConflictWhenItWouldLeaveTheStockBelowZero() throws Exception {
        when(stockService.registerAdjustment(1L, StockLocation.COUNTER, -2, DATE, "Damaged"))
                .thenThrow(new StockConflictException("The adjustment would leave the stock below zero"));

        postJson("/adjustments", adjustmentRequest("-2", "Damaged")).andExpect(status().isConflict());
    }

    // ---------- sales sync ----------

    @Test
    void syncReturnsTheResultWithTheUnmatchedCodes() throws Exception {
        when(stockService.syncSales(DATE)).thenReturn(new SalesSyncResult(DATE, 2, List.of("XYZ")));

        mockMvc.perform(MockMvcRequestBuilders.put(URL + "/sales/2026-08-05"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.journalDate").value("2026-08-05"))
                .andExpect(jsonPath("$.syncedProducts").value(2))
                .andExpect(jsonPath("$.unmatchedCodes.length()").value(1))
                .andExpect(jsonPath("$.unmatchedCodes[0]").value("XYZ"));
    }

    @Test
    void syncReturnsConflictWhenThereAreNoSales() throws Exception {
        when(stockService.syncSales(DATE)).thenThrow(new NoSalesDataException(DATE));

        mockMvc.perform(MockMvcRequestBuilders.put(URL + "/sales/2026-08-05"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("Conflict"))
                .andExpect(jsonPath("$.message").value(new NoSalesDataException(DATE).getMessage()));
    }

    @Test
    void syncRejectsAnInvalidDate() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.put(URL + "/sales/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("The value of parameter 'journalDate' is invalid"));
        verifyNoInteractions(stockService);
    }

    // ---------- day report ----------

    @Test
    void findReturnsTheStockPerProductAndLocation() throws Exception {
        when(stockService.findByJournalDate(DATE, null)).thenReturn(List.of(productStock()));

        mockMvc.perform(get(URL).param("journalDate", "2026-08-05"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].productCode").value("LUB-1"))
                .andExpect(jsonPath("$[0].category").value("LUBRICANTE"))
                .andExpect(jsonPath("$[0].status").value("OK"))
                .andExpect(jsonPath("$[0].office.opening").value(10))
                .andExpect(jsonPath("$[0].office.entries").value(20))
                .andExpect(jsonPath("$[0].office.transfers").value(-6))
                .andExpect(jsonPath("$[0].office.closing").value(24))
                .andExpect(jsonPath("$[0].counter.sold").value(3))
                .andExpect(jsonPath("$[0].counter.closing").value(6));
    }

    @Test
    void findPassesTheCategoryFilter() throws Exception {
        when(stockService.findByJournalDate(DATE, ProductCategory.ADITIVO)).thenReturn(List.of());

        mockMvc.perform(get(URL).param("journalDate", "2026-08-05").param("category", "ADITIVO"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
        verify(stockService).findByJournalDate(DATE, ProductCategory.ADITIVO);
    }

    @Test
    void findRequiresTheJournalDate() throws Exception {
        mockMvc.perform(get(URL))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("The required parameter is missing 'journalDate'"));
        verifyNoInteractions(stockService);
    }

    @Test
    void findRejectsAnUnknownCategory() throws Exception {
        mockMvc.perform(get(URL).param("journalDate", "2026-08-05").param("category", "XYZ"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("The value of parameter 'category' is invalid"));
        verifyNoInteractions(stockService);
    }

    // ---------- helpers ----------

    private static <T> T with(T request, Consumer<T> change) {
        change.accept(request);
        return request;
    }

    private static InitialStockRequest initialRequest(String office, String counter) {
        InitialStockRequest request = new InitialStockRequest();
        request.setProductId(1L);
        request.setOfficeQuantity(new BigDecimal(office));
        request.setCounterQuantity(new BigDecimal(counter));
        request.setJournalDate(DATE);
        return request;
    }

    private static StockEntryRequest entryRequest(String quantity) {
        StockEntryRequest request = new StockEntryRequest();
        request.setProductId(1L);
        request.setQuantity(new BigDecimal(quantity));
        request.setJournalDate(DATE);
        request.setNote("Invoice 12");
        return request;
    }

    private static StockTransferRequest transferRequest(String quantity) {
        StockTransferRequest request = new StockTransferRequest();
        request.setProductId(1L);
        request.setQuantity(new BigDecimal(quantity));
        request.setJournalDate(DATE);
        request.setNote("Restock");
        return request;
    }

    private static StockAdjustmentRequest adjustmentRequest(String quantity, String reason) {
        StockAdjustmentRequest request = new StockAdjustmentRequest();
        request.setProductId(1L);
        request.setLocation(StockLocation.COUNTER);
        request.setQuantity(new BigDecimal(quantity));
        request.setJournalDate(DATE);
        request.setReason(reason);
        return request;
    }

    private StockMovement movement(Long id, StockLocation location, String type, int quantity) {
        StockMovement movement = new StockMovement();
        movement.setId(id);
        movement.setProductId(1L);
        movement.setJournalDate(DATE);
        movement.setLocation(location);
        movement.setMovementType(com.edu.unicauca.gasstation.backend.inventory.domain.models.StockMovementType
                .valueOf(type));
        movement.setQuantity(quantity);
        movement.setCreatedAt(LocalDateTime.of(2026, 8, 5, 10, 0));
        return movement;
    }

    private ProductStock productStock() {
        return ProductStock.builder()
                .productId(1L)
                .productCode("LUB-1")
                .productName("Lubricant 1")
                .category(ProductCategory.LUBRICANTE)
                .active(true)
                .office(LocationStock.builder().opening(10).entries(20).transfers(-6).closing(24).build())
                .counter(LocationStock.builder().opening(4).transfers(6).adjustments(-1).sold(3).closing(6).build())
                .status(StockStatus.OK)
                .build();
    }

    private ResultActions postJson(String path, Object request) throws Exception {
        return postRaw(path, objectMapper.writeValueAsString(request));
    }

    private ResultActions postRaw(String path, String json) throws Exception {
        return mockMvc.perform(MockMvcRequestBuilders.post(URL + path)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }
}