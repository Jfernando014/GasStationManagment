/**
 * Data transfer objects of the historical sales migration.
 *
 * @author javiersolanop777
 */

/** One problem found in a row of the uploaded file. */
export interface HistoricalMigrationError {
  lineNumber: number;
  field: string;
  message: string;
}

/** Answer of the import of the consolidated historical file. */
export interface HistoricalMigrationResponse {
  status: 'IMPORTED' | 'REJECTED';
  totalRows: number;
  importedRows: number;
  skippedRows: number;
  rejectedRows: number;
  errors: HistoricalMigrationError[];
}
