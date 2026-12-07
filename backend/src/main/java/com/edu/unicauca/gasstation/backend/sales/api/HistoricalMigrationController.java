package com.edu.unicauca.gasstation.backend.sales.api;

import com.edu.unicauca.gasstation.backend.sales.api.dto.HistoricalMigrationResponse;
import com.edu.unicauca.gasstation.backend.sales.application.HistoricalMigrationService;
import com.edu.unicauca.gasstation.backend.sales.domain.models.HistoricalMigrationReport;
import com.edu.unicauca.gasstation.backend.sales.infrastructure.migration.HistoricalMigrationTemplate;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * C-18 historical migration screen API. Uploading a file is all or nothing and only the ADMIN can use it.
 *
 * @author javiersolanop777
 */
@RestController
@RequestMapping("/api/v1/sales/migration/historical")
@Tag(name = "Historical migration", description = "Import of consolidated historical sales by journal, vendor and shift")
@RequiredArgsConstructor
public class HistoricalMigrationController {

    private static final MediaType XLSX_MEDIA_TYPE = MediaType.parseMediaType(HistoricalMigrationTemplate.MEDIA_TYPE);

    private final HistoricalMigrationService atrService;

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Import a consolidated historical file",
            description = "Requires ADMIN. Accepts CSV or XLSX. If any row is invalid, nothing is written and every "
                    + "problem is returned with its line number.")
    public ResponseEntity<HistoricalMigrationResponse> importFile(
            @RequestParam("file") MultipartFile prmFile, Authentication prmAuthentication) {
        SalesAdminAuthorization.requireAdmin(prmAuthentication);
        String objFileName = prmFile.getOriginalFilename();
        String objLowerName = objFileName == null ? "" : objFileName.toLowerCase(Locale.ROOT);
        if (!objLowerName.endsWith(".csv") && !objLowerName.endsWith(".xlsx")) {
            throw new IllegalArgumentException("El archivo debe ser CSV o XLSX");
        }
        byte[] objContent;
        try {
            objContent = prmFile.getBytes();
        } catch (IOException objException) {
            throw new IllegalArgumentException("No se pudo leer el archivo", objException);
        }
        HistoricalMigrationReport objReport = atrService.importFile(objFileName, objContent);
        HistoricalMigrationResponse objBody = HistoricalMigrationResponse.from(objReport);
        if (HistoricalMigrationReport.REJECTED.equals(objReport.atrStatus())) {
            return ResponseEntity.unprocessableEntity().body(objBody);
        }
        return ResponseEntity.ok(objBody);
    }

    @GetMapping(value = "/template", produces = HistoricalMigrationTemplate.MEDIA_TYPE)
    @Operation(summary = "Download the consolidated Excel template",
            description = "Requires ADMIN. Source columns only, one row per journal, vendor and shift, with "
                    + "instructions and two visual sample rows.")
    public ResponseEntity<byte[]> downloadTemplate(Authentication prmAuthentication) {
        SalesAdminAuthorization.requireAdmin(prmAuthentication);
        ContentDisposition objDisposition = ContentDisposition.attachment()
                .filename(HistoricalMigrationTemplate.FILE_NAME, StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .contentType(XLSX_MEDIA_TYPE)
                .header(HttpHeaders.CONTENT_DISPOSITION, objDisposition.toString())
                .body(HistoricalMigrationTemplate.xlsx());
    }
}
