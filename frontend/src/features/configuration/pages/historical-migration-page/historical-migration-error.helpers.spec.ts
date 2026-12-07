import { ApiError } from '../../../../shared/models/api-error.model';
import { HistoricalMigrationResponse } from '../../../../shared/models/dtos/historical-migration.dto';
import { migrationErrorMessage, reportFromError } from './historical-migration-error.helpers';

const REPORT: HistoricalMigrationResponse = {
  status: 'REJECTED',
  totalRows: 1,
  importedRows: 0,
  skippedRows: 0,
  rejectedRows: 1,
  errors: [{ lineNumber: 2, field: 'fecha', message: 'La fecha no es válida' }]
};

describe('historical migration error helpers', () => {
  it('reads the report from the payload of a 422 error', () => {
    expect(reportFromError(new ApiError(422, {}, REPORT))).toEqual(REPORT);
  });

  it('returns null when the error has no migration report', () => {
    expect(reportFromError(new ApiError(400, { detail: 'Archivo no válido' }))).toBeNull();
    expect(reportFromError(new Error('boom'))).toBeNull();
  });

  it('explains the most common upload errors', () => {
    expect(migrationErrorMessage(new ApiError(413, { detail: 'Muy grande' }))).toBe(
      'El archivo supera el tamaño máximo permitido.'
    );
    expect(migrationErrorMessage(new ApiError(403, { detail: 'Sin permiso' }))).toBe(
      'No tienes permiso para importar la migración histórica.'
    );
    expect(migrationErrorMessage(new ApiError(0, { detail: 'Sin red' }))).toBe('Sin red');
  });
});
