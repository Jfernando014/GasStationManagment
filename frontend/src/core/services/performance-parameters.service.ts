import { inject, Injectable } from '@angular/core';
import { HttpClient, HttpHeaders, HttpParams } from '@angular/common/http';
import { map } from 'rxjs';
import { getApiBaseUrl } from '../config/api-base';
import { exactJson } from '../../shared/helpers/sales-statistics.helpers';
import { decimalText } from '../../shared/helpers/sales-target.helpers';

export interface PerformanceParameterRows { targets: Record<string, string>[]; multipliers: Record<string, string>[]; classifications: Record<string, string>[] }
@Injectable({ providedIn: 'root' })
export class PerformanceParametersService {
  private readonly http = inject(HttpClient);
  private readonly url = `${getApiBaseUrl()}/api/v1/statistics/seller-performance/parameters`;
  list(from: string, to: string) {
    return this.http.get(this.url, { responseType: 'text', params: new HttpParams().set('from',from).set('to',to) }).pipe(map(text => {
      const data = exactJson(text) as PerformanceParameterRows;
      if (!data || !['targets','multipliers','classifications'].every(key => Array.isArray(data[key as keyof PerformanceParameterRows]))) throw new Error('Configuración de rendimiento inválida.');
      return data;
    }));
  }
  register(kind: 'targets' | 'multipliers' | 'classifications', metadata: Record<string, string>, value?: string) {
    let body = JSON.stringify(metadata);
    if (kind !== 'classifications') {
      const amount = decimalText(value ?? ''); if (amount === null) throw new Error('Valor decimal inválido.');
      body = body.slice(0,-1) + `,"${kind === 'targets' ? 'amount' : 'multiplier'}":${amount}}`;
    }
    return this.http.post(`${this.url}/${kind}`, body, { responseType: 'text', headers: new HttpHeaders({ 'Content-Type':'application/json' }) }).pipe(map(exactJson));
  }
}
