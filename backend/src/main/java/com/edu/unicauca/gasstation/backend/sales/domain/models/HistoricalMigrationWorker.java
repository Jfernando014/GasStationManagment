package com.edu.unicauca.gasstation.backend.sales.domain.models;

import java.util.UUID;

/**
 * Vendor found in the worker catalog for the document of a historical row.
 *
 * @author javiersolanop777
 */
public record HistoricalMigrationWorker(UUID atrId, String atrRoleName) {
}
