package com.edu.unicauca.gasstation.backend.sales.domain.models;

/**
 * A validation problem of a single line of the historical migration file.
 *
 * @author javiersolanop777
 */
public record HistoricalMigrationError(int atrLineNumber, String atrField, String atrMessage) {
}
