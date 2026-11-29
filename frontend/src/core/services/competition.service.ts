import { inject, Injectable } from '@angular/core';
import { HttpClient, HttpHeaders, HttpParams } from '@angular/common/http';
import { map, Observable } from 'rxjs';
import { Competitor, CompetitorRequest, FuelType, PriceComparison, PriceObservation, PriceObservationRequest, PriceSimulation, PriceSimulationRequest } from '../../shared/models/dtos/competition.dto';
import { parseComparison, parseCompetitor, parseCompetitors, parsePriceObservation, parseSimulation } from '../../shared/helpers/statistics-contracts.helpers';
import { decimalText } from '../../shared/helpers/sales-target.helpers';
import { decimal, exactJson, dateRangeError } from '../../shared/helpers/sales-statistics.helpers';
import { getApiBaseUrl } from '../config/api-base';

export interface CompetitionCharts {
  from: string; to: string; availability: 'AVAILABLE' | 'NO_DATA'; source: string;
  series: { id: string; label: string; chartType: 'BAR' | 'LINE'; unit: 'COP_PER_GALLON';
    fuelType: string; competitorId: string | null; points: { key: string; at: string | null; value: string | null }[] }[];
}
@Injectable({ providedIn: 'root' })
export class CompetitionService {
  private readonly http = inject(HttpClient);
  private readonly url = `${getApiBaseUrl()}/api/v1/competition`;
  private readonly options = { responseType: 'text' as const, headers: new HttpHeaders({ 'Content-Type': 'application/json' }) };
  list(): Observable<Competitor[]> { return this.http.get(`${this.url}/competitors`, { responseType: 'text' }).pipe(map(parseCompetitors)); }
  register(body: CompetitorRequest): Observable<Competitor> { return this.http.post(`${this.url}/competitors`, body, this.options).pipe(map(parseCompetitor)); }
  compare(asOf?: string): Observable<PriceComparison> {
    const params = asOf ? new HttpParams().set('asOf', asOf) : new HttpParams();
    return this.http.get(`${this.url}/comparison`, { params, responseType: 'text' }).pipe(map(parseComparison));
  }
  charts(from: string, to: string, fuelType?: FuelType): Observable<CompetitionCharts> {
    if (dateRangeError(from, to)) throw new Error('Rango de fechas inválido.');
    const start = new Date(from + 'T00:00:00-05:00').toISOString();
    const end = new Date(Math.min(Date.parse(to + 'T23:59:59.999-05:00'), Date.now())).toISOString();
    if (Date.parse(start) > Date.parse(end)) throw new Error('No hay sondeos confirmados en fechas futuras.');
    let params = new HttpParams().set('from', start).set('to', end);
    if (fuelType) params = params.set('fuelType', fuelType);
    return this.http.get(this.url + '/charts', { params, responseType: 'text' }).pipe(map(text => {
      const result = exactJson(text) as CompetitionCharts;
      if (!result || !['AVAILABLE', 'NO_DATA'].includes(result.availability) || !Array.isArray(result.series) ||
          Date.parse(result.from) !== Date.parse(start) || Date.parse(result.to) !== Date.parse(end))
        throw new Error('Series de competencia inválidas.');
      return { ...result, series: result.series.map(series => {
        if (series.unit !== 'COP_PER_GALLON' || !['BAR', 'LINE'].includes(series.chartType) || !Array.isArray(series.points))
          throw new Error('Unidad o serie de competencia inválida.');
        return { ...series, points: series.points.map(point => ({ ...point,
          value: point.value === null ? null : decimal(point.value) })) };
      }) };
    }));
  }
  observe(request: PriceObservationRequest): Observable<PriceObservation> {
    if (!/^[1-9]\d*$/.test(request.competitorId)) throw new Error('Selecciona una estación válida.');
    const price = this.money(request.pricePerGallon, false);
    const body = `{"competitorId":${request.competitorId},"fuelType":${JSON.stringify(request.fuelType)},"pricePerGallon":${price},"observedAt":${JSON.stringify(request.observedAt)}}`;
    return this.http.post(`${this.url}/observations`, body, this.options).pipe(map(parsePriceObservation));
  }
  simulate(request: PriceSimulationRequest): Observable<PriceSimulation> {
    const price = this.money(request.proposedPrice, false), cost = request.acquisitionCost === null ? 'null' : this.money(request.acquisitionCost, true);
    const metadata = JSON.stringify({ fuelType: request.fuelType, ...(request.asOf ? { asOf: request.asOf } : {}) });
    const body = `${metadata.slice(0, -1)},"proposedPrice":${price},"acquisitionCost":${cost}}`;
    return this.http.post(`${this.url}/simulation`, body, this.options).pipe(map(parseSimulation));
  }
  private money(value: string, allowZero: boolean): string {
    const normalized = decimalText(value);
    if (normalized === null || normalized.split('.')[0].length > 10 || (normalized.split('.')[1]?.length ?? 0) > 2 || (!allowZero && normalized === '0')) throw new Error('Precio inválido: máximo 10 enteros y dos decimales.');
    return normalized;
  }
}
