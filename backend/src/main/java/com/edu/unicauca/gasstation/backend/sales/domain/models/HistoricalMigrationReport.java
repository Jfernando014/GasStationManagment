package com.edu.unicauca.gasstation.backend.sales.domain.models;

import java.util.List;

/**
 * Result of processing a historical migration file. REJECTED means nothing was written.
 *
 * @author javiersolanop777
 */
public record HistoricalMigrationReport(
        String atrStatus,
        int atrTotalRows,
        int atrImportedRows,
        int atrSkippedRows,
        int atrRejectedRows,
        List<HistoricalMigrationError> atrErrors) {

    public static final String IMPORTED = "IMPORTED";
    public static final String REJECTED = "REJECTED";

    public static HistoricalMigrationReport imported(int prmTotalRows, int prmImportedRows, int prmSkippedRows) {
        return new HistoricalMigrationReport(IMPORTED, prmTotalRows, prmImportedRows, prmSkippedRows, 0, List.of());
    }

    public static HistoricalMigrationReport rejected(int prmTotalRows, List<HistoricalMigrationError> prmErrors) {
        return new HistoricalMigrationReport(REJECTED, prmTotalRows, 0, 0, prmErrors.size(), List.copyOf(prmErrors));
    }
}
