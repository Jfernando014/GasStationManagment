package com.edu.unicauca.gasstation.backend.sales.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.edu.unicauca.gasstation.backend.sales.application.HistoricalMigrationService;
import com.edu.unicauca.gasstation.backend.sales.domain.models.HistoricalMigrationError;
import com.edu.unicauca.gasstation.backend.sales.domain.models.HistoricalMigrationReport;
import com.edu.unicauca.gasstation.backend.sales.infrastructure.migration.HistoricalMigrationTemplate;
import com.edu.unicauca.gasstation.backend.security.infrastructure.config.SecurityConfig;
import com.edu.unicauca.gasstation.backend.security.infrastructure.jwt.JwtAuthenticationFilter;
import com.edu.unicauca.gasstation.backend.security.infrastructure.jwt.JwtService;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@WebMvcTest(controllers = HistoricalMigrationController.class, properties = "server.port=0")
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtService.class})
@DisplayName("HistoricalMigrationController - C-18 historical migration API")
class HistoricalMigrationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @MockBean
    private HistoricalMigrationService atrService;

    @MockBean
    private UserDetailsService userDetailsService;

    @MockBean
    private AuthenticationProvider authenticationProvider;

    @Test
    void importsAFileAndReturnsTheReport() throws Exception {
        when(atrService.importFile(eq("historico.csv"), any()))
                .thenReturn(HistoricalMigrationReport.imported(2, 1, 1));

        mockMvc.perform(multipart("/api/v1/sales/migration/historical")
                        .file(csvFile())
                        .header("Authorization", token("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IMPORTED"))
                .andExpect(jsonPath("$.totalRows").value(2))
                .andExpect(jsonPath("$.importedRows").value(1))
                .andExpect(jsonPath("$.skippedRows").value(1))
                .andExpect(jsonPath("$.rejectedRows").value(0))
                .andExpect(jsonPath("$.errors").isEmpty());
    }

    @Test
    void returnsUnprocessableEntityWhenTheBatchIsRejected() throws Exception {
        when(atrService.importFile(eq("historico.csv"), any())).thenReturn(HistoricalMigrationReport.rejected(
                2, List.of(new HistoricalMigrationError(3, "documento_vendedor", "No existe un vendedor"))));

        mockMvc.perform(multipart("/api/v1/sales/migration/historical")
                        .file(csvFile())
                        .header("Authorization", token("ADMIN")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.rejectedRows").value(1))
                .andExpect(jsonPath("$.errors[0].lineNumber").value(3))
                .andExpect(jsonPath("$.errors[0].field").value("documento_vendedor"))
                .andExpect(jsonPath("$.errors[0].message").value("No existe un vendedor"));
    }

    @Test
    void rejectsAFileThatIsNotCsvOrXlsx() throws Exception {
        MockMultipartFile objFile = new MockMultipartFile(
                "file", "historico.txt", "text/plain", "contenido".getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/api/v1/sales/migration/historical")
                        .file(objFile)
                        .header("Authorization", token("ADMIN")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("El archivo debe ser CSV o XLSX"));

        verify(atrService, never()).importFile(any(), any());
    }

    @Test
    void forbidsAUserWithoutAdminAuthority() throws Exception {
        mockMvc.perform(multipart("/api/v1/sales/migration/historical")
                        .file(csvFile())
                        .header("Authorization", token("USER")))
                .andExpect(status().isForbidden());

        verify(atrService, never()).importFile(any(), any());
    }

    @Test
    void downloadsTheExcelTemplate() throws Exception {
        MvcResult objResult = mockMvc.perform(get("/api/v1/sales/migration/historical/template")
                        .header("Authorization", token("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(HistoricalMigrationTemplate.MEDIA_TYPE))
                .andExpect(header().string("Content-Disposition",
                        org.hamcrest.Matchers.containsString("plantilla-migracion-historica.xlsx")))
                .andReturn();

        try (XSSFWorkbook objWorkbook = new XSSFWorkbook(
                new ByteArrayInputStream(objResult.getResponse().getContentAsByteArray()))) {
            Sheet objData = objWorkbook.getSheet("Datos");
            org.junit.jupiter.api.Assertions.assertEquals(21, objData.getRow(0).getPhysicalNumberOfCells());
            org.junit.jupiter.api.Assertions.assertEquals("Fecha", objData.getRow(0).getCell(0).getStringCellValue());
        }
    }

    private MockMultipartFile csvFile() {
        String csv = "fecha,consecutivo,documento_vendedor\n2026-09-01,317,1234567890\n";
        return new MockMultipartFile("file", "historico.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8));
    }

    private String token(String prmAuthority) {
        var objUser = User.withUsername("admin")
                .password("unused")
                .authorities(prmAuthority)
                .build();
        when(userDetailsService.loadUserByUsername("admin")).thenReturn(objUser);
        return "Bearer " + jwtService.generateToken(objUser);
    }
}
