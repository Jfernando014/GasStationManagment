import { HttpClient, HttpEvent } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, map } from 'rxjs';

import { getApiBaseUrl } from '../config/api-base';
import { HistoricalMigrationResponse } from '../../shared/models/dtos/historical-migration.dto';

/** Historical template ready to be saved by the browser. */
export interface HistoricalTemplateDownload {
  blob: Blob;
  fileName: string;
}

/**
 * Upload of the consolidated historical sales file and download of the template.
 * The token is added by authInterceptor.
 *
 * @author javiersolanop777
 */
@Injectable({ providedIn: 'root' })
export class HistoricalMigrationService {
  private readonly atrHttp = inject(HttpClient);
  private readonly atrBaseUrl = `${getApiBaseUrl()}/api/v1/sales/migration/historical`;

  /** Uploads the file. The events include the upload progress. */
  importFile(prmFile: File): Observable<HttpEvent<HistoricalMigrationResponse>> {
    const objForm = new FormData();
    objForm.append('file', prmFile);
    return this.atrHttp.post<HistoricalMigrationResponse>(this.atrBaseUrl, objForm, {
      observe: 'events',
      reportProgress: true
    });
  }

  /** Downloads the Excel template with the expected source columns. */
  downloadTemplate(): Observable<HistoricalTemplateDownload> {
    return this.atrHttp.get(`${this.atrBaseUrl}/template`, { observe: 'response', responseType: 'blob' }).pipe(
      map(prmResponse => ({
        blob: prmResponse.body ?? new Blob(),
        fileName: this.fileNameFrom(prmResponse.headers.get('Content-Disposition'))
      }))
    );
  }

  private fileNameFrom(prmHeader: string | null): string {
    if (!prmHeader) {
      return 'plantilla-migracion-historica.xlsx';
    }
    const encoded = /filename\*=UTF-8''([^;]+)/i.exec(prmHeader);
    if (encoded?.[1]) {
      return decodeURIComponent(encoded[1].trim());
    }
    const plain = /filename="?([^";]+)"?/i.exec(prmHeader);
    return plain?.[1]?.trim() ?? 'plantilla-migracion-historica.xlsx';
  }
}
