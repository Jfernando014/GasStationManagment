import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable, from, map, switchMap } from 'rxjs';
import { DominusDraft, serializeDominusComplement, validateDominusFile } from '../../shared/helpers/dominus-complement.helpers';
import { DownloadedFile } from '../../shared/models/daily-download.model';
import { adaptLubricantsFile, adaptSalesSheet, ReportAdaptationError } from '../../shared/helpers/daily-report-adapter.helpers';
import { getApiBaseUrl } from '../config/api-base';
import { dateRangeError } from '../../shared/helpers/sales-statistics.helpers';

/**
 * Downloads the daily Excel files of one journal (end-of-day step): the files built by the sales
 * module (adapted to the prototype layout) and the VARIACIÓN and COMPLEMENTO DOMINUS reports
 * served already styled by the reports module.
 * The token is added by authInterceptor.
 *
 * @author javiersolanop777
 */
@Injectable({
  providedIn: 'root'
})
export class DailyDownloadService {
  private readonly atrHttp = inject(HttpClient);
  private readonly atrBaseUrl = `${getApiBaseUrl()}/api/v1/sales/downloads`;

  /** PLANILLA VENTAS of the journal of a date (yyyy-MM-dd), in the layout of the prototype. */
  downloadSalesSheet(prmDate: string): Observable<DownloadedFile> {
    return this.fetchBackendFile(prmDate, 'sales-sheet').pipe(
      switchMap((prmContent) => from(adaptSalesSheet(prmContent, prmDate)))
    );
  }

  /** LUBRICANTES Y VARIOS of the journal of a date (yyyy-MM-dd), in the layout of the prototype. */
  downloadLubricantsAndMisc(prmDate: string): Observable<DownloadedFile> {
    return this.fetchBackendFile(prmDate, 'lubricants-and-misc').pipe(
      switchMap((prmContent) => from(adaptLubricantsFile(prmContent, prmDate)))
    );
  }

  /** SCRUM-38: supplied values only, multipart content type/boundary set by the browser. */
  downloadDominusPdf(file: File, draft: DominusDraft): Observable<DownloadedFile> {
    validateDominusFile(file);
    const data = serializeDominusComplement(draft);
    const filename = `dominus-${draft.header.reportDate}-complemento.pdf`;
    const form = new FormData();
    form.append('file', file, file.name);
    form.append('data', new Blob([data], { type: 'application/json' }), 'data.json');
    return this.atrHttp.post(`${getApiBaseUrl()}/api/v1/sales/dominus/cash-complement`, form, { responseType: 'blob' }).pipe(
      map(content => {
        if (!content.size || content.type.split(';')[0].toLowerCase() !== 'application/pdf') throw new ReportAdaptationError('El servidor no devolvió un PDF válido.');
        return { content, fileName: filename };
      })
    );
  }

  /** Existing reports contracts: keep the backend workbook and its recorded/missing-value semantics. */
  downloadVariation(date: string): Observable<DownloadedFile> { return this.downloadReport(date, 'variation', 'variacion'); }
  downloadDominusComplement(date: string): Observable<DownloadedFile> { return this.downloadReport(date, 'dominus-complement', 'complemento-dominus'); }

  downloadOperationalBalance(fromDate: string, toDate: string): Observable<DownloadedFile> {
    const error = dateRangeError(fromDate, toDate); if (error) throw new ReportAdaptationError(error);
    return this.atrHttp.get(`${getApiBaseUrl()}/api/v1/reports/balance`, { responseType: 'blob', params: new HttpParams().set('from', fromDate).set('to', toDate) }).pipe(map(content => {
      if (!content.size || content.type.split(';')[0] !== 'application/vnd.openxmlformats-officedocument.presentationml.presentation') throw new ReportAdaptationError('El servidor no devolvió una presentación válida.');
      return { content, fileName: `balance-${fromDate}-${toDate}.pptx` };
    }));
  }

  private downloadReport(date: string, route: string, filename: string): Observable<DownloadedFile> {
    return this.atrHttp.get(`${getApiBaseUrl()}/api/v1/reports/${route}/${encodeURIComponent(date)}`, { responseType: 'blob' }).pipe(map(content => {
      if (!content.size || content.type.split(';')[0] !== 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet') throw new ReportAdaptationError('El servidor no devolvió un Excel válido.');
      return { content, fileName: `${filename}-${date}.xlsx` };
    }));
  }

  private fetchBackendFile(prmDate: string, prmPath: string): Observable<Blob> {
    return this.atrHttp.get(`${this.atrBaseUrl}/${encodeURIComponent(prmDate)}/${prmPath}`, { responseType: 'blob' });
  }

}
