import { inject, Injectable } from '@angular/core';
import { HttpClient, HttpHeaders, HttpParams } from '@angular/common/http';
import { map, Observable } from 'rxjs';
import { CreateSalesTargetRequest, SalesTargetCategory, SalesTargetResponse } from '../../shared/models/dtos/sales-target.dto';
import { decimalText, parseSalesTarget, parseSalesTargets } from '../../shared/helpers/sales-target.helpers';
import { getApiBaseUrl } from '../config/api-base';
import { decimal, exactJson } from '../../shared/helpers/sales-statistics.helpers';

@Injectable({ providedIn: 'root' })
export class SalesTargetsService {
  private readonly http = inject(HttpClient);
  private readonly apiUrl = `${getApiBaseUrl()}/api/v1/sales/targets`;

  revisions(id: string) {
    return this.http.get(`${this.apiUrl}/${encodeURIComponent(id)}/revisions`, { responseType: 'text' })
      .pipe(map(text => {
        const rows = exactJson(text) as { revision: string; previousValue: string; value: string; previousMaximum: string | null; maximum: string | null; actor: string; reason: string; changedAt: string }[];
        if (!Array.isArray(rows)) throw new Error('Historial de metas inválido.');
        return rows.map(row => {
          if (!/^\d+$/.test(row.revision) || !row.actor || !row.reason || !row.changedAt) throw new Error('Revisión sin datos de auditoría.');
          return { ...row, previousValue: decimal(row.previousValue), value: decimal(row.value), previousMaximum: row.previousMaximum === null ? null : decimal(row.previousMaximum), maximum: row.maximum === null ? null : decimal(row.maximum) };
        });
      }));
  }

  update(target: SalesTargetResponse, value: string, maximumSale: string, reason: string): Observable<SalesTargetResponse> {
    const amount = decimalText(value), maximum = maximumSale.trim() ? decimalText(maximumSale) : null;
    if (!target.revision || !/^\d+$/.test(target.revision) || amount === null ||
        (maximumSale.trim() && maximum === null) || (target.month === null && maximum === null) || !reason.trim() || reason.trim().length > 500) throw new Error('Revisa valores, motivo y revisión vigente.');
    const body = `{"expectedRevision":${target.revision},"value":${amount},"maximumSale":${maximum},"reason":${JSON.stringify(reason.trim())}}`;
    return this.http.put(`${this.apiUrl}/${encodeURIComponent(target.id)}`, body, {
      headers: new HttpHeaders({ 'Content-Type': 'application/json' }), responseType: 'text'
    }).pipe(map(parseSalesTarget));
  }

  list(year: number): Observable<SalesTargetResponse[]> {
    return this.http.get(this.apiUrl, { params: new HttpParams().set('year', year), responseType: 'text' })
      .pipe(map(parseSalesTargets));
  }

  findById(id: string): Observable<SalesTargetResponse> {
    return this.http.get(`${this.apiUrl}/${encodeURIComponent(id)}`, { responseType: 'text' })
      .pipe(map(parseSalesTarget));
  }

  findByIdentity(year: number, category: SalesTargetCategory, month?: number): Observable<SalesTargetResponse> {
    let params = new HttpParams().set('year', year).set('category', category);
    if (month !== undefined) params = params.set('month', month);
    return this.http.get(`${this.apiUrl}/by-identity`, { params, responseType: 'text' })
      .pipe(map(parseSalesTarget));
  }

  create(request: CreateSalesTargetRequest): Observable<SalesTargetResponse> {
    const value = decimalText(request.value), maximum = decimalText(request.maximumSale);
    const optionalMaximum = request.month != null && request.maximumSale.trim() === '';
    if (value === null || (maximum === null && !optionalMaximum) || !Number.isInteger(request.year)) {
      throw new Error('Solicitud de meta inválida');
    }
    // Send JSON NUMBER tokens exactly; JSON.stringify(Number(value)) would lose precision.
    const metadata = JSON.stringify({ year: request.year, month: request.month ?? null,
      category: request.category, unit: request.unit });
    const body = `${metadata.slice(0, -1)},"value":${value},"maximumSale":${maximum}}`;
    return this.http.post(this.apiUrl, body, {
      headers: new HttpHeaders({ 'Content-Type': 'application/json' }), responseType: 'text'
    }).pipe(map(parseSalesTarget));
  }
}
