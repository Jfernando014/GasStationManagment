import { inject, Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { map } from 'rxjs';
import { getApiBaseUrl } from '../config/api-base';
import { ExactWorkerHistory, ScopedComplianceQuery } from '../../shared/models/dtos/performance-details.dto';
import { parseCertifiedIncentives, parseScopedCompliance, validateComplianceScope } from '../../shared/helpers/performance-details.helpers';
import { exactJson, monthRange, signedDecimal } from '../../shared/helpers/sales-statistics.helpers';

@Injectable({ providedIn: 'root' })
export class PerformanceDetailsService {
  private readonly http = inject(HttpClient); private readonly url = `${getApiBaseUrl()}/api/v1/statistics/seller-performance`;
  compliance(query: ScopedComplianceQuery) {
    validateComplianceScope(query); const scope = { ...query };
    let params = new HttpParams();
    for (const [name, value] of Object.entries(scope)) if (value !== undefined) params = params.set(name, value);
    return this.http.get(`${this.url}/compliance`, { params, responseType: 'text' }).pipe(map(text => parseScopedCompliance(text, scope)));
  }
  incentives(month: string, vendorDocument: string, date?: string) {
    monthRange(month); const document = vendorDocument.trim(); if (!document) throw new Error('Introduce el documento del vendedor.');
    let params = new HttpParams().set('month', month).set('vendorDocument', document);
    if (date) params = params.set('date', date);
    return this.http.get(`${this.url}/incentives`, { params, responseType: 'text' }).pipe(map(text => parseCertifiedIncentives(text, month, document, date)));
  }
  history(workerId: string) {
    if (!/^[\da-f]{8}(?:-[\da-f]{4}){3}-[\da-f]{12}$/i.test(workerId)) throw new Error('Selecciona el vendedor del historial.');
    return this.http.get(`${getApiBaseUrl()}/api/v1/statistics/workers/${encodeURIComponent(workerId)}/performance`, { responseType: 'text' }).pipe(map(text => {
      const data = exactJson(text) as ExactWorkerHistory;
      if (!data?.closedShifts || !Array.isArray(data.byWeekday) || data.byWeekday.length !== 8) throw new Error('Historial del vendedor inválido.');
      data.byWeekday.forEach(day => [day.asHolder, day.asSupport].forEach(role => {
        if (!role || !/^\d+$/.test(role.shifts)) throw new Error('Conteos históricos inválidos.');
        role.averageGallons = signedDecimal(role.averageGallons); role.performancePercent = signedDecimal(role.performancePercent);
      }));
      if (data.maxSale) data.maxSale.gallons = signedDecimal(data.maxSale.gallons)!;
      return data;
    }));
  }
}
