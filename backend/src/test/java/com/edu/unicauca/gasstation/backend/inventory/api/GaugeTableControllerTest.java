package com.edu.unicauca.gasstation.backend.inventory.api;

import com.edu.unicauca.gasstation.backend.inventory.GaugeTestData;
import com.edu.unicauca.gasstation.backend.inventory.TankTestData;
import com.edu.unicauca.gasstation.backend.inventory.api.dto.GaugePointRequest;
import com.edu.unicauca.gasstation.backend.inventory.api.dto.GaugeTableRequest;
import com.edu.unicauca.gasstation.backend.inventory.domain.models.GaugeTable;
import com.edu.unicauca.gasstation.backend.inventory.domain.services.GaugeTableService;
import com.edu.unicauca.gasstation.backend.inventory.exception.DuplicateGaugeTableNameException;
import com.edu.unicauca.gasstation.backend.inventory.exception.GaugeTableNotFoundException;
import com.edu.unicauca.gasstation.backend.inventory.exception.HeightExceedsGaugeException;
import com.edu.unicauca.gasstation.backend.inventory.exception.InvalidGaugeTableException;
import com.edu.unicauca.gasstation.backend.inventory.exception.TankNotFoundException;
import com.edu.unicauca.gasstation.backend.inventory.exception.TankWithoutGaugeTableException;
import com.edu.unicauca.gasstation.backend.inventory.infrastructure.mappers.GaugeTableMapperImpl;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.ResultMatcher;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Stream;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import com.edu.unicauca.gasstation.backend.security.infrastructure.jwt.JwtAuthenticationFilter;

@WebMvcTest(
        controllers = GaugeTableController.class,
        excludeFilters = @ComponentScan.Filter(
                type = FilterType.ASSIGNABLE_TYPE,
                classes = JwtAuthenticationFilter.class))
@AutoConfigureMockMvc(addFilters = false)
@Import(GaugeTableMapperImpl.class)
@TestPropertySource(properties = "server.port=0")
class GaugeTableControllerTest {

    private static final String BASE_URL = "/api/v1/inventory";
    private static final String TABLES_URL = BASE_URL + "/gauge-tables";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private GaugeTableService gaugeTableService;

    // ---------- POST /gauge-tables ----------

    @Test
    void createReturnsCreatedWithTheTableAndItsLimits() throws Exception {
        when(gaugeTableService.create(any(GaugeTable.class))).thenReturn(GaugeTestData.curve(1L, "Tanques 1 y 2"));

        postTable(validRequest())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.name").value("Tanques 1 y 2"))
                .andExpect(jsonPath("$.points.length()").value(7))
                .andExpect(jsonPath("$.minHeightCm").value(1))
                .andExpect(jsonPath("$.maxHeightCm").value(238))
                .andExpect(jsonPath("$.maxVolumeGallons").value(3090))
                .andExpect(jsonPath("$.tanks.length()").value(0));
    }

    @Test
    void createListsTheTanksThatUseTheTable() throws Exception {
        when(gaugeTableService.create(any(GaugeTable.class))).thenReturn(GaugeTestData.curve(1L, "Tanques 1 y 2"));
        when(gaugeTableService.findTanksUsing(1L))
                .thenReturn(List.of(TankTestData.tank(10L, "T1C1", "Tanque 1 Comp. 1")));

        postTable(validRequest())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.tanks[0].id").value(10))
                .andExpect(jsonPath("$.tanks[0].code").value("T1C1"));
    }

    @ParameterizedTest
    @MethodSource("requestsRejectedByTheDto")
    void createRejectsAnInvalidRequest(Consumer<GaugeTableRequest> change, String field, String message)
            throws Exception {
        GaugeTableRequest request = validRequest();
        change.accept(request);

        postTable(request)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Invalid data"))
                .andExpect(jsonPath("$.fields[0].field").value(field))
                .andExpect(jsonPath("$.fields[0].message").value(message));
        verifyNoInteractions(gaugeTableService);
    }

    static Stream<Arguments> requestsRejectedByTheDto() {
        Consumer<GaugeTableRequest> blankName = request -> request.setName(" ");
        Consumer<GaugeTableRequest> noPoints = request -> request.setPoints(null);
        return Stream.of(
                Arguments.of(Named.of("nombre en blanco", blankName), "name", GaugeTableRequest.NAME_REQUIRED),
                Arguments.of(Named.of("sin puntos", noPoints), "points", GaugeTableRequest.POINTS_REQUIRED));
    }

    @Test
    void createRejectsAPointWithoutHeight() throws Exception {
        GaugeTableRequest request = validRequest();
        request.getPoints().get(0).setHeightCm(null);

        postTable(request)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields[0].field").value("points[0].heightCm"))
                .andExpect(jsonPath("$.fields[0].message").value(GaugePointRequest.HEIGHT_REQUIRED));
        verifyNoInteractions(gaugeTableService);
    }

    @Test
    void createReturnsBadRequestWithTheDetailOfTheInvalidPoint() throws Exception {
        when(gaugeTableService.create(any(GaugeTable.class)))
                .thenThrow(new InvalidGaugeTableException("points[1]", "detalle del punto"));

        postTable(validRequest())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Invalid data"))
                .andExpect(jsonPath("$.message").value("detalle del punto"))
                .andExpect(jsonPath("$.fields[0].field").value("points[1]"))
                .andExpect(jsonPath("$.fields[0].message").value("detalle del punto"));
    }

    @Test
    void createReturnsConflictWhenTheNameAlreadyExists() throws Exception {
        when(gaugeTableService.create(any(GaugeTable.class)))
                .thenThrow(new DuplicateGaugeTableNameException("Tanques 1 y 2"));

        postTable(validRequest())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("Conflict"))
                .andExpect(jsonPath("$.message").value(new DuplicateGaugeTableNameException("Tanques 1 y 2").getMessage()));
    }

    // ---------- POST /gauge-tables/import ----------

    @Test
    void createFromCsvReturnsCreated() throws Exception {
        when(gaugeTableService.createFromCsv(eq("Tanques 1 y 2"), any(String.class)))
                .thenReturn(GaugeTestData.curve(1L, "Tanques 1 y 2"));

        mockMvc.perform(multipart(TABLES_URL + "/import").file(csvFile("1,1\n2,4\n")).param("name", "Tanques 1 y 2"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1));
        verify(gaugeTableService).createFromCsv("Tanques 1 y 2", "1,1\n2,4\n");
    }

    @Test
    void createFromCsvReturnsBadRequestWhenTheFileHasAnInvalidLine() throws Exception {
        when(gaugeTableService.createFromCsv(eq("Tanques 1 y 2"), any(String.class)))
                .thenThrow(new InvalidGaugeTableException("line[2]", "detalle de la línea"));

        mockMvc.perform(multipart(TABLES_URL + "/import").file(csvFile("1,1\n2,xyz")).param("name", "Tanques 1 y 2"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields[0].field").value("line[2]"));
    }

    @Test
    void createFromCsvRejectsARequestWithoutFile() throws Exception {
        // El handler no cubre MissingServletRequestPartException: responde el 400 por defecto de Spring
        mockMvc.perform(multipart(TABLES_URL + "/import").param("name", "Tanques 1 y 2"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(gaugeTableService);
    }

    // ---------- GET ----------

    @Test
    void findAllReturnsTheTables() throws Exception {
        when(gaugeTableService.findAll()).thenReturn(List.of(
                GaugeTestData.curve(1L, "Tanques 1 y 2"), GaugeTestData.curve(2L, "Tanques 3 y 4")));

        mockMvc.perform(get(TABLES_URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].name").value("Tanques 1 y 2"))
                .andExpect(jsonPath("$[1].name").value("Tanques 3 y 4"));
    }

    @Test
    void findByIdReturnsTheTable() throws Exception {
        when(gaugeTableService.findById(1L)).thenReturn(GaugeTestData.curve(1L, "Tanques 1 y 2"));

        mockMvc.perform(get(TABLES_URL + "/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Tanques 1 y 2"))
                .andExpect(jsonPath("$.points[4].heightCm").value(55))
                .andExpect(jsonPath("$.points[4].volumeGallons").value(559));
    }

    @Test
    void findByIdReturnsNotFoundWhenTheTableDoesNotExist() throws Exception {
        when(gaugeTableService.findById(99L)).thenThrow(new GaugeTableNotFoundException(99L));

        mockMvc.perform(get(TABLES_URL + "/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("Not found"))
                .andExpect(jsonPath("$.message").value(new GaugeTableNotFoundException(99L).getMessage()))
                .andExpect(jsonPath("$.path").value(TABLES_URL + "/99"));
    }

    // ---------- PUT /gauge-tables/{id} ----------

    @Test
    void updateReturnsTheUpdatedTable() throws Exception {
        when(gaugeTableService.update(eq(1L), any(GaugeTable.class))).thenReturn(GaugeTestData.curve(1L, "Tanques 1 y 2"));

        putTable(1L, validRequest())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1));
    }

    @ParameterizedTest
    @MethodSource("updateFailures")
    void updateReturnsTheStatusOfTheServiceError(RuntimeException failure, HttpStatus expected) throws Exception {
        when(gaugeTableService.update(eq(1L), any(GaugeTable.class))).thenThrow(failure);

        putTable(1L, validRequest()).andExpect(status().is(expected.value()));
    }

    static Stream<Arguments> updateFailures() {
        return Stream.of(
                Arguments.of(new GaugeTableNotFoundException(1L), HttpStatus.NOT_FOUND),
                Arguments.of(new DuplicateGaugeTableNameException("Tanques 1 y 2"), HttpStatus.CONFLICT));
    }

    @Test
    void updateRejectsAnInvalidBody() throws Exception {
        GaugeTableRequest request = validRequest();
        request.setName("");

        putTable(1L, request)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields[0].field").value("name"));
        verifyNoInteractions(gaugeTableService);
    }

    // ---------- PUT /gauge-tables/{id}/import ----------

    @Test
    void replaceFromCsvReturnsTheUpdatedTable() throws Exception {
        when(gaugeTableService.replacePointsFromCsv(eq(1L), any(String.class)))
                .thenReturn(GaugeTestData.curve(1L, "Tanques 1 y 2"));

        mockMvc.perform(multipart(HttpMethod.PUT, TABLES_URL + "/1/import").file(csvFile("1,1\n2,4\n")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1));
        verify(gaugeTableService).replacePointsFromCsv(1L, "1,1\n2,4\n");
    }

    @Test
    void replaceFromCsvReturnsNotFoundWhenTheTableDoesNotExist() throws Exception {
        when(gaugeTableService.replacePointsFromCsv(eq(99L), any(String.class)))
                .thenThrow(new GaugeTableNotFoundException(99L));

        mockMvc.perform(multipart(HttpMethod.PUT, TABLES_URL + "/99/import").file(csvFile("1,1\n2,4\n")))
                .andExpect(status().isNotFound());
    }

    // ---------- GET /gauge-tables/{id}/export ----------

    @Test
    void exportReturnsTheCsvAsAnAttachment() throws Exception {
        String csv = "Altura_cm,Volumen_Galones\n1,1\n2,4\n";
        GaugeTable table = GaugeTestData.curve(1L, "Tanques 1 y 2");
        when(gaugeTableService.findById(1L)).thenReturn(table);
        when(gaugeTableService.toCsv(table)).thenReturn(csv);

        mockMvc.perform(get(TABLES_URL + "/1/export"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"Tabla Aforo.csv\""))
                .andExpect(content().string(csv));
    }

    @Test
    void exportReturnsNotFoundWhenTheTableDoesNotExist() throws Exception {
        when(gaugeTableService.findById(99L)).thenThrow(new GaugeTableNotFoundException(99L));

        mockMvc.perform(get(TABLES_URL + "/99/export"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("Not found"));
    }

    // ---------- GET /tanks/{tankId}/volume ----------

    @ParameterizedTest(name = "a {0} cm: {1} gal")
    @CsvSource({"55, 539.00", "55.5, 546.50"})
    void volumeReturnsTheCalculatedGallons(String heightCm, String gallons) throws Exception {
        when(gaugeTableService.calculateVolume(1L, new BigDecimal(heightCm))).thenReturn(new BigDecimal(gallons));

        mockMvc.perform(get(BASE_URL + "/tanks/1/volume").param("heightCm", heightCm))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tankId").value(1))
                .andExpect(jsonPath("$.heightCm").value(Double.parseDouble(heightCm)))
                .andExpect(jsonPath("$.volumeGallons").value(Double.parseDouble(gallons)));
    }

    @ParameterizedTest(name = "heightCm={0}")
    @MethodSource("invalidHeights")
    void volumeRejectsAnInvalidHeight(String heightCm, String message, ResultMatcher fieldErrors) throws Exception {
        MockHttpServletRequestBuilder request = get(BASE_URL + "/tanks/1/volume");
        if (heightCm != null) {
            request.param("heightCm", heightCm);
        }

        mockMvc.perform(request)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Invalid data"))
                .andExpect(jsonPath("$.message").value(message))
                .andExpect(fieldErrors);
        verifyNoInteractions(gaugeTableService);
    }

    static Stream<Arguments> invalidHeights() {
        ResultMatcher noFields = jsonPath("$.fields").doesNotExist();
        return Stream.of(
                Arguments.of("-1", "One or more parameters failed validation", ResultMatcher.matchAll(
                        jsonPath("$.fields[0].field").value("heightCm"),
                        jsonPath("$.fields[0].message").value("The height cannot be negative"))),
                Arguments.of(null, "The required parameter is missing 'heightCm'", noFields),
                Arguments.of("abc", "The value of parameter 'heightCm' is invalid", noFields));
    }

    @ParameterizedTest
    @MethodSource("volumeFailures")
    void volumeReturnsTheStatusAndMessageOfTheServiceError(RuntimeException failure, HttpStatus expected,
                                                           String error) throws Exception {
        when(gaugeTableService.calculateVolume(1L, new BigDecimal("55"))).thenThrow(failure);

        mockMvc.perform(get(BASE_URL + "/tanks/1/volume").param("heightCm", "55"))
                .andExpect(status().is(expected.value()))
                .andExpect(jsonPath("$.error").value(error))
                .andExpect(jsonPath("$.message").value(failure.getMessage()));
    }

    static Stream<Arguments> volumeFailures() {
        return Stream.of(
                Arguments.of(new HeightExceedsGaugeException(new BigDecimal("238")), HttpStatus.BAD_REQUEST,
                        "Invalid data"),
                Arguments.of(new TankNotFoundException(1L), HttpStatus.NOT_FOUND, "Not found"),
                Arguments.of(new TankWithoutGaugeTableException(1L), HttpStatus.CONFLICT, "Conflict"));
    }

    // ---------- DELETE /gauge-tables/{id} ----------

    @Test
    void deleteReturnsNoContentWhenTableExists() throws Exception {
        mockMvc.perform(delete(TABLES_URL + "/1"))
                .andExpect(status().isNoContent());

        verify(gaugeTableService).delete(1L);
    }

    @Test
    void deleteReturnsNotFoundWhenTableDoesNotExist() throws Exception {
        doThrow(new GaugeTableNotFoundException(99L)).when(gaugeTableService).delete(99L);

        mockMvc.perform(delete(TABLES_URL + "/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("Not found"));
    }

    // ---------- helpers ----------

    private GaugeTableRequest validRequest() {
        GaugeTableRequest request = new GaugeTableRequest();
        request.setName("Tanques 1 y 2");
        request.setPoints(new java.util.ArrayList<>(List.of(
                pointRequest("1", "1"), pointRequest("55", "559"), pointRequest("238", "3090"))));
        return request;
    }

    private GaugePointRequest pointRequest(String heightCm, String volumeGallons) {
        GaugePointRequest point = new GaugePointRequest();
        point.setHeightCm(new BigDecimal(heightCm));
        point.setVolumeGallons(new BigDecimal(volumeGallons));
        return point;
    }

    private MockMultipartFile csvFile(String content) {
        return new MockMultipartFile("file", "aforo.csv", "text/csv", content.getBytes(StandardCharsets.UTF_8));
    }

    private ResultActions postTable(GaugeTableRequest request) throws Exception {
        return mockMvc.perform(post(TABLES_URL)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)));
    }

    private ResultActions putTable(Long id, GaugeTableRequest request) throws Exception {
        return mockMvc.perform(put(TABLES_URL + "/" + id)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)));
    }
}