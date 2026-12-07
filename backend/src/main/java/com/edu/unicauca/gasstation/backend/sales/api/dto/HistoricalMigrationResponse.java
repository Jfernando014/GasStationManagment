package com.edu.unicauca.gasstation.backend.sales.api.dto;

import com.edu.unicauca.gasstation.backend.sales.domain.models.HistoricalMigrationReport;
import java.util.List;

/**
 * JSON view of the historical migration result. Component names stay plain because they are part of the Angular
 * contract.
 *
 * @author javiersolanop777
 */
public record HistoricalMigrationResponse(
        String status,
        int totalRows,
        int importedRows,
        int skippedRows,
        int rejectedRows,
        List<HistoricalMigrationErrorResponse> errors) {

    public static HistoricalMigrationResponse from(HistoricalMigrationReport prmReport) {
        return new HistoricalMigrationResponse(prmReport.atrStatus(), prmReport.atrTotalRows(),
                prmReport.atrImportedRows(), prmReport.atrSkippedRows(), prmReport.atrRejectedRows(),
                prmReport.atrErrors().stream()
                        .map(prmError -> new HistoricalMigrationErrorResponse(
                                prmError.atrLineNumber(), prmError.atrField(), prmError.atrMessage()))
                        .toList());
    }
}
