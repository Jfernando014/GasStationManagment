import { ApiError } from '../../../../shared/models/api-error.model';
import {
  HistoricalMigrationError,
  HistoricalMigrationResponse
} from '../../../../shared/models/dtos/historical-migration.dto';

/**
 * Helpers to read the import report and to explain upload errors.
 *
 * @author javiersolanop777
 */

/** Report carried by a 422 answer; null when the error is not a migration report. */
export function reportFromError(prmError: unknown): HistoricalMigrationResponse | null {
  if (!(prmError instanceof ApiError)) {
    return null;
  }
  const objPayload = prmError.payload as Partial<HistoricalMigrationResponse> | null | undefined;
  if (!objPayload || typeof objPayload !== 'object') {
    return null;
  }
  if (objPayload.status !== 'IMPORTED' && objPayload.status !== 'REJECTED') {
    return null;
  }
  return {
    status: objPayload.status,
    totalRows: Number(objPayload.totalRows ?? 0),
    importedRows: Number(objPayload.importedRows ?? 0),
    skippedRows: Number(objPayload.skippedRows ?? 0),
    rejectedRows: Number(objPayload.rejectedRows ?? 0),
    errors: Array.isArray(objPayload.errors)
      ? objPayload.errors as HistoricalMigrationError[]
      : []
  };
}

/** Message for the user when the file could not be processed. */
export function migrationErrorMessage(prmError: unknown): string {
  if (!(prmError instanceof ApiError)) {
    return 'No se pudo procesar el archivo. Intenta de nuevo.';
  }
  switch (prmError.status) {
    case 0:
      return prmError.detail ?? 'No se pudo conectar con el servidor.';
    case 400:
      return prmError.detail ?? 'El archivo no se puede leer. Verifica el formato e intenta de nuevo.';
    case 403:
      return 'No tienes permiso para importar la migración histórica.';
    case 413:
      return 'El archivo supera el tamaño máximo permitido.';
    default:
      return prmError.detail ?? 'No se pudo procesar el archivo. Intenta de nuevo.';
  }
}
