import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { map } from 'rxjs';
import { getApiBaseUrl } from '../config/api-base';
import { decimal, exactJson, signedDecimal } from '../../shared/helpers/sales-statistics.helpers';
import { decimalText } from '../../shared/helpers/sales-target.helpers';
import { SalesTargetCategory } from '../../shared/models/dtos/sales-target.dto';

export type Fuel = 'MOTOR' | 'DIESEL' | 'EXTRA' | 'MAX_PRO';
export interface FuelBudget { id: string; fuelType: Fuel; amount: string; source: string; revision: string; actor: string; createdAt: string }
export interface FuelBudgetStatus { state: string; targets: FuelBudget[]; completeFuelTotal: string | null; configuredAggregate: string | null; unit: string }
export interface Totals { official: string; reference: string }
export interface ProjectionQuery { profileId: string; source: 'PLANNED' | 'EFFECTIVE'; from: string; to: string; workedCode?: string }
export interface TargetProjection extends ProjectionQuery {
  targetId: string; revision: string; state: string; reason: string | null; unit: string; total: Totals | null;
  byDate: Record<string, Totals>; byWorker: Record<string, Totals>;
  byShift: { workerId: string; workedCode: string; support: boolean; totals: Totals }[];
  uncoveredHours: { date: string; hour: string }[]; parameterSource: string | null;
}
export interface TargetApproval { workerId: string; from: string; to: string; measure: string; unit: string; amount: string; workedCode: string | null; source: string }
export interface ApprovedTargets { state: string; reason: string | null; targets: TargetApproval[] }
export interface GoalCompliance {
  from: string; to: string; unit: string; state: string; reason: string | null; attendanceReason: string | null;
  coverage: { date: string; status: string }[];
  global: { sales: string | null; target: string | null; percent: string | null; reason: string | null; revision: string | null };
  workers: { workerId: string; sales: string | null; approvedTarget: string | null; percent: string | null; state: string; reason: string | null; source: string | null }[];
}

@Injectable({ providedIn: 'root' })
export class TargetPlanningService {
  private readonly http = inject(HttpClient);
  private readonly url = `${getApiBaseUrl()}/api/v1/sales`;
  private params(values: Record<string, string | number | undefined>) {
    let params = new HttpParams();
    for (const [key, value] of Object.entries(values)) if (value !== undefined && value !== '') params = params.set(key, value);
    return params;
  }
  private read<T>(path: string, values: Record<string, string | number | undefined>) {
    return this.http.get(`${this.url}/${path}`, { params: this.params(values), responseType: 'text' }).pipe(map(text => exactJson(text) as T));
  }
  private write<T>(method: 'POST' | 'PUT', path: string, body: string, values: Record<string, string | number | undefined> = {}) {
    return this.http.request(method, `${this.url}/${path}`, { body, params: this.params(values), headers: { 'Content-Type': 'application/json' }, responseType: 'text' }).pipe(map(text => exactJson(text) as T));
  }
  private fuelRows(rows: FuelBudget[]): FuelBudget[] {
    if (!Array.isArray(rows)) throw new Error('Presupuestos por combustible inválidos.');
    return rows.map(row => {
      if (!['MOTOR', 'DIESEL', 'EXTRA', 'MAX_PRO'].includes(row.fuelType) || !/^\d+$/.test(row.revision) || !row.source || !row.actor || !row.createdAt) throw new Error('Presupuesto sin revisión o procedencia válida.');
      return { ...row, amount: decimal(row.amount) };
    });
  }
  fuelStatus(year: number, month: number) { return this.read<FuelBudgetStatus>('fuel-targets/monthly/status', { year, month }).pipe(map(status => {
    if (!status || status.unit !== 'GALLONS' || !['CONSISTENT', 'INCOMPLETE_FUEL_TARGETS', 'AGGREGATE_TARGET_NOT_CONFIGURED', 'AGGREGATE_MISMATCH'].includes(status.state)) throw new Error('Estado de presupuestos inválido.');
    status.targets = this.fuelRows(status.targets);
    if (new Set(status.targets.map(row => row.fuelType)).size !== status.targets.length) throw new Error('Presupuestos duplicados.');
    status.completeFuelTotal = status.completeFuelTotal === null ? null : decimal(status.completeFuelTotal);
    status.configuredAggregate = status.configuredAggregate === null ? null : decimal(status.configuredAggregate);
    return status;
  })); }
  fuelHistory(year: number, month: number, fuel: Fuel) { return this.read<FuelBudget[]>(`fuel-targets/monthly/${fuel}/history`, { year, month }).pipe(map(rows => this.fuelRows(rows))); }
  saveFuel(year: number, month: number, fuel: Fuel, amount: string, source: string, revision?: string) {
    const value = decimalText(amount);
    if (value === null || !source.trim() || source.length > 500 || (revision !== undefined && !/^\d+$/.test(revision))) throw new Error('Revisa importe, fuente y revisión del presupuesto.');
    return this.write<FuelBudget>(revision === undefined ? 'POST' : 'PUT', `fuel-targets/monthly/${fuel}`,
      `{"amount":${value},"source":${JSON.stringify(source.trim())}${revision === undefined ? '' : `,"expectedRevision":${revision}`}}`, { year, month });
  }
  projection(id: string, query: ProjectionQuery) {
    return this.read<TargetProjection>(`targets/${encodeURIComponent(id)}/distribution/view`, { ...query, outputScale: 12 }).pipe(map(view => {
      if (view.targetId !== id || view.profileId !== query.profileId || view.source !== query.source || view.from !== query.from || view.to !== query.to ||
          (view.workedCode ?? '') !== (query.workedCode ?? '') || !['GALLONS', 'COP'].includes(view.unit) || !/^\d+$/.test(view.revision) || !['PROJECTION', 'PARTIAL_PROJECTION', 'UNAVAILABLE'].includes(view.state) ||
          !view.byDate || !view.byWorker || !Array.isArray(view.byShift) || !Array.isArray(view.uncoveredHours)) throw new Error('La proyección no corresponde a la consulta.');
      const totals = (row: Totals) => { row.official = decimal(row.official); row.reference = decimal(row.reference); };
      if (view.total) totals(view.total);
      Object.values(view.byDate).forEach(totals); Object.values(view.byWorker).forEach(totals); view.byShift.forEach(row => totals(row.totals));
      if (view.state === 'PROJECTION' && (!view.total || !Object.keys(view.byWorker).length)) throw new Error('Reparto sin importes válidos.');
      return view;
    }));
  }
  approve(view: TargetProjection, workerId: string, reason: string) {
    if (view.state !== 'PROJECTION' || !view.byWorker[workerId] || !reason.trim() || reason.length > 200) throw new Error('Selecciona una proyección completa, vendedor y motivo de aprobación.');
    const metadata = JSON.stringify({ profileId: view.profileId, source: view.source, from: view.from, to: view.to, workedCode: view.workedCode ?? null, outputScale: 2, workerId, approved: true, reason: reason.trim() });
    // IDs and revisions are numeric JSON tokens without Number conversion.
    const body = metadata.replace(`"profileId":${JSON.stringify(view.profileId)}`, `"profileId":${view.profileId}`).slice(0, -1) + `,"expectedRevision":${view.revision}}`;
    return this.write<ApprovedTargets>('POST', `targets/${encodeURIComponent(view.targetId)}/distribution/approvals`, body);
  }
  approved(from: string, to: string, category: SalesTargetCategory, workedCode?: string) {
    const measure = category === 'BASKET' ? 'BASKET_COP' : 'FUEL_GALLONS';
    return this.read<ApprovedTargets>('targets/individual', { from, to, measure, workedCode }).pipe(map(data => {
      if (!data || !Array.isArray(data.targets) || !['APPROVED', 'NO_APPROVED_TARGETS', 'UNAVAILABLE'].includes(data.state)) throw new Error('Respuesta de aprobaciones inválida.');
      if (new Set(data.targets.map(row => row.workerId)).size !== data.targets.length) throw new Error('Aprobaciones duplicadas.');
      data.targets.forEach(row => {
        if (row.from !== from || row.to !== to || row.measure !== measure || row.unit !== (category === 'BASKET' ? 'COP' : 'GALLONS') || (row.workedCode ?? '') !== (workedCode ?? '') || !row.workerId || !row.source) throw new Error('Aprobación fuera del alcance consultado.');
        row.amount = decimal(row.amount);
      });
      return data;
    }));
  }
  compliance(from: string, to: string, category: SalesTargetCategory, workedCode?: string, workerId?: string) {
    return this.read<GoalCompliance>('targets/compliance', { from, to, category, workedCode, workerId, outputScale: 3 }).pipe(map(data => {
      if (!data || data.from !== from || data.to !== to || data.unit !== (category === 'BASKET' ? 'COP' : 'GALLONS') || !['AVAILABLE', 'PARTIAL', 'UNAVAILABLE'].includes(data.state) ||
          !data.global || !Array.isArray(data.workers) || !Array.isArray(data.coverage)) throw new Error('Respuesta de cumplimiento fuera del alcance consultado.');
      if (new Set(data.workers.map(row => row.workerId)).size !== data.workers.length || data.workers.some(row => !row.workerId || workerId && row.workerId !== workerId || !['AVAILABLE', 'UNAVAILABLE'].includes(row.state))) throw new Error('Vendedores de cumplimiento inválidos.');
      if (data.workers.some(row => row.state !== 'AVAILABLE' && row.percent !== null) ||
          data.global.reason !== null && data.global.reason !== 'INCOMPLETE_HISTORY' && data.global.percent !== null) throw new Error('La fuente devolvió porcentajes sin certificar.');
      if (data.coverage.some(day => !day.date || day.date < from || day.date > to || !day.status) || new Set(data.coverage.map(day => day.date)).size !== data.coverage.length) throw new Error('Cobertura de cumplimiento inválida.');
      data.global.sales = signedDecimal(data.global.sales); data.global.target = signedDecimal(data.global.target); data.global.percent = signedDecimal(data.global.percent);
      data.workers.forEach(row => { row.sales = signedDecimal(row.sales); row.approvedTarget = signedDecimal(row.approvedTarget); row.percent = signedDecimal(row.percent); });
      return data;
    }));
  }
}
