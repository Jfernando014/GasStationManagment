package com.edu.unicauca.gasstation.backend.sales.api.dto;

/**
 * JSON view of a historical migration error. Component names stay plain because they are part of the Angular contract.
 *
 * @author javiersolanop777
 */
public record HistoricalMigrationErrorResponse(int lineNumber, String field, String message) {
}
