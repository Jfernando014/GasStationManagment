import { inject, Injectable } from '@angular/core';
import { HttpClient, HttpHeaders, HttpParams } from '@angular/common/http';
import { map, Observable } from 'rxjs';
import { CompareStatisticsRequest, ExplicitStatisticsRequest, HistoricalStatisticsReport, SalesScenario, SalesStatisticsResponse } from '../../shared/models/dtos/sales-statistics.dto';
import { dateRangeError, decimal, signedDecimal, exactJson, parseStatistics, serializeObservations, validDate } from '../../shared/helpers/sales-statistics.helpers';
import { BasketStatisticsResponse, ReportingCharts } from '../../shared/models/dtos/basket-statistics.dto';
import { parseBasketStatistics, parseReportingCharts } from '../../shared/helpers/statistics-contracts.helpers';
import { getApiBaseUrl } from '../config/api-base';

/** SCRUM-40 explicit calculations and the SCRUM-83 basket contract; never manufactures sales. */
@Injectable({ providedIn: 'root' })
export class SalesStatisticsService {
  balance(from: string, to: string): Observable<OperationalStatisticsBalance> {
    if (dateRangeError(from, to)) throw new Error('Rango de fechas inválido.');
    const params = new HttpParams().set('from', from).set('to', to);
    return this.http.get(getApiBaseUrl() + '/api/v1/reports/balance/data', { params, responseType: 'text' }).pipe(map(text => {
      const data = exactJson(text) as OperationalStatisticsBalance;
      if (!data || data.from !== from || data.to !== to || !Array.isArray(data.days) ||
          !Array.isArray(data.missingDates) || typeof data.dateCoverageComplete !== 'boolean' ||
          data.dateCoverageComplete !== (data.missingDates.length === 0)) throw new Error('Cobertura del balance inválida.');
      const gallons = signedDecimal(data.totalGallons), basket = signedDecimal(data.totalBasket);
      if (gallons === null || basket === null) throw new Error('Totales del balance ausentes.');
      return { ...data, totalGallons: gallons, totalBasket: basket };
    }));
  }
  private readonly http = inject(HttpClient);
  private readonly url = `${getApiBaseUrl()}/api/v1/sales`;
  private readonly options = { responseType: 'text' as const, headers: new HttpHeaders({ 'Content-Type': 'application/json' }) };
  historical(request: ExplicitStatisticsRequest, scenarios?: { first: SalesScenario; second: SalesScenario }): Observable<HistoricalStatisticsReport> {
    if (dateRangeError(request.from, request.to)) throw new Error('Rango de fechas inválido.');
    const { from, to, category, outputScale } = request;
    const params = new HttpParams().set('from', from).set('to', to).set('category', category).set('outputScale', outputScale);
    const response = scenarios
      ? this.http.post(`${this.url}/scenarios/compare`, { from, to, category, outputScale, ...scenarios }, this.options)
      : this.http.get(`${this.url}/averages`, { params, responseType: 'text' });
    return response.pipe(map(text => {
      const report = exactJson(text) as Record<string, unknown>;
      if (!report || !['AVAILABLE', 'PARTIAL', 'NO_DATA', 'UNAVAILABLE'].includes(String(report['availability'])) || !Array.isArray(report['coverage']) || !Array.isArray(report['observations'])) throw new Error('Histórico inválido.');
      const coverage = report['coverage'] as HistoricalStatisticsReport['coverage'];
      if (coverage[0]?.date !== from || coverage.at(-1)?.date !== to || coverage.some(day => !validDate(day.date) || !['PROCESSED', 'PROCESSED_EMPTY', 'PENDING', 'ABSENT'].includes(day.status))) throw new Error('Cobertura histórica inválida.');
      const start = Date.parse(from + 'T00:00:00Z');
      if (coverage.length !== (Date.parse(to + 'T00:00:00Z') - start) / 86400000 + 1 ||
          coverage.some((day, index) => day.date !== new Date(start + index * 86400000).toISOString().slice(0, 10))) throw new Error('Cobertura histórica incompleta o duplicada.');
      if (report['availability'] === 'UNAVAILABLE' ? report['analysis'] !== null || report['observations'].length !== 0
        : report['availability'] !== 'PARTIAL' && (!report['analysis'] || coverage.some(day => day.status !== 'PROCESSED' && day.status !== 'PROCESSED_EMPTY'))) throw new Error('Disponibilidad histórica inconsistente.');
      const observations = report['observations'].map((row: Record<string, unknown>) => {
        if (typeof row['date'] !== 'string' || !validDate(row['date']) || row['date'] < from || row['date'] > to || !['DAY', 'NIGHT'].includes(String(row['journey']))) throw new Error('Observación histórica inválida.');
        return { date: row['date'], journey: row['journey'] as 'DAY' | 'NIGHT', value: decimal(row['value']),
          ...(row['fuelGallons'] === undefined ? {} : { fuelGallons: signedDecimal(row['fuelGallons']), basketCop: signedDecimal(row['basketCop']) }) };
      });
      const confirmedDates = new Set(coverage.filter(day => day.status === 'PROCESSED').map(day => day.date));
      const sellers = (Array.isArray(report['sellers']) ? report['sellers'] : []).map(row => {
        if (!confirmedDates.has(row.date) || typeof row.workerId !== 'string' || typeof row.vendorDocument !== 'string' ||
            typeof row.workedCode !== 'string' || typeof row.sourceShiftName !== 'string') throw new Error('Cierre histórico inválido.');
        return { ...row, fuelGallons: signedDecimal(row.fuelGallons), basketCop: signedDecimal(row.basketCop) };
      });
      return { availability: report['availability'] as HistoricalStatisticsReport['availability'], reason: typeof report['reason'] === 'string' ? report['reason'] : null,
        coverage, observations, sellers, totalBasket: signedDecimal(report['totalBasket'] ?? null),
        analysis: report['analysis'] === null ? null : parseStatistics(JSON.stringify(report['analysis']), request, 'REAL_HISTORICAL_SALES') };
    }));
  }
  trends(from: string, to: string, category: ExplicitStatisticsRequest['category']): Observable<ReportingCharts> {
    if (dateRangeError(from, to)) throw new Error('Rango de fechas inválido.');
    const params = new HttpParams().set('from', from).set('to', to).set('category', category).set('period', 'DAY').set('outputScale', 2);
    return this.http.get(this.url + '/statistics/trends', { params, responseType: 'text' }).pipe(map(text => {
      const result = parseReportingCharts(text);
      if (result.from !== from || result.to !== to) throw new Error('Series de otro período.');
      return result;
    }));
  }
  averages(request: ExplicitStatisticsRequest): Observable<SalesStatisticsResponse> {
    return this.http.post(`${this.url}/averages/explicit`, serializeObservations(request), this.options).pipe(map(text => parseStatistics(text, request)));
  }
  compare(request: CompareStatisticsRequest): Observable<SalesStatisticsResponse> {
    const body = `{"sales":${serializeObservations(request.sales)},"first":${JSON.stringify(request.first)},"second":${JSON.stringify(request.second)}}`;
    return this.http.post(`${this.url}/scenarios/compare/explicit`, body, this.options).pipe(map(text => parseStatistics(text, request.sales)));
  }
  basket(from: string, to: string): Observable<BasketStatisticsResponse> {
    if (dateRangeError(from, to)) throw new Error('Rango de fechas inválido.');
    const params = new HttpParams().set('from', from).set('to', to).set('period', 'DAY').set('outputScale', 2);
    return this.http.get(`${this.url}/statistics/basket`, { params, responseType: 'text' }).pipe(map(text => {
      const data = parseBasketStatistics(text);
      if (data.from !== from || data.to !== to) throw new Error('El período recibido no corresponde a la consulta.');
      return data;
    }));
  }
}

export interface OperationalStatisticsBalance {
  from: string; to: string; days: { date: string }[]; missingDates: string[];
  dateCoverageComplete: boolean; totalGallons: string; totalBasket: string;
}
