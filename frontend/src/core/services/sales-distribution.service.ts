import { inject, Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { map } from 'rxjs';
import { getApiBaseUrl } from '../config/api-base';
import { addExact, decimal, exactJson } from '../../shared/helpers/sales-statistics.helpers';
import { decimalText } from '../../shared/helpers/sales-target.helpers';

export interface DistributionProfileDraft {
  effectiveFromMonth?: string;
  name: string; source: string; hourlyWeights: string[]; historicalDailyGallons: Record<string, string>;
  supportShiftCodes: string[]; titularShare: string; supportShare: string; referenceTitularShare: string; referenceSupportShare: string;
}

export function serializeDistributionProfile(draft: DistributionProfileDraft): string {
  const number = (value: string): string => { const result = decimalText(value); if (result === null) throw new Error('Introduce decimales no negativos, hasta 18 enteros y 12 decimales.'); return result; };
  const hourly = draft.hourlyWeights.map(number);
  const days = ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY'];
  const daily = days.map(day => number(draft.historicalDailyGallons[day] ?? ''));
  const shares = [draft.titularShare, draft.supportShare, draft.referenceTitularShare, draft.referenceSupportShare].map(number);
  if (!draft.name.trim() || draft.name.length > 100 || !draft.source.trim() || draft.source.length > 500 || hourly.length !== 24 ||
    hourly.every(value => value === '0') || daily.every(value => value === '0') ||
    addExact(shares[0], shares[1]) !== '1' || addExact(shares[2], shares[3]) !== '1' || draft.supportShiftCodes.some(code => !code.trim() || code.length > 30)) {
    throw new Error('Revisa nombre, procedencia, 24 pesos horarios, 7 ventas diarias y participaciones: cada pareja debe sumar 1, sin porcentajes predeterminados.');
  }
  if (draft.effectiveFromMonth !== undefined && !/^\d{4}-(0[1-9]|1[0-2])$/.test(draft.effectiveFromMonth)) throw new Error('Selecciona el mes de vigencia.');
  const metadata = JSON.stringify({ name: draft.name.trim(), source: draft.source.trim(), effectiveFromMonth: draft.effectiveFromMonth, supportShiftCodes: [...new Set(draft.supportShiftCodes.map(code => code.trim()))] });
  return `${metadata.slice(0, -1)},"hourlyWeights":[${hourly.join(',')}],"historicalDailyGallons":{${days.map((day, i) => `"${day}":${daily[i]}`).join(',')}},"titularShare":${shares[0]},"supportShare":${shares[1]},"referenceTitularShare":${shares[2]},"referenceSupportShare":${shares[3]}}`;
}

export interface StoredDistributionProfile {
  effectiveFromMonth?: string | null;
  id: string;
  profile: Pick<DistributionProfileDraft, 'name' | 'source'> & Partial<DistributionProfileDraft>;
}
export interface ScheduledDistribution {
  targetId: string; profileId: string; parameterSource: string; assignmentSource: string;
  monthlyTotal: { official: string; reference: string };
  byWorker: Record<string, { official: string; reference: string }>;
  uncoveredHours: { date: string; hour: string }[];
}

@Injectable({ providedIn: 'root' })
export class SalesDistributionService {
  private readonly http = inject(HttpClient);
  private readonly url = `${getApiBaseUrl()}/api/v1/sales`;
  create(draft: DistributionProfileDraft) {
    return this.http.post(`${this.url}/distribution-profiles`, serializeDistributionProfile(draft), {
      headers: { 'Content-Type': 'application/json' }, responseType: 'text'
    }).pipe(map(text => exactJson(text) as StoredDistributionProfile));
  }
  profiles() {
    return this.http.get(`${this.url}/distribution-profiles`, { responseType: 'text' }).pipe(map(text => {
      const rows = exactJson(text) as StoredDistributionProfile[];
      if (!Array.isArray(rows) || rows.some(row => !/^\d+$/.test(row.id) || !row.profile?.name || !row.profile?.source)) throw new Error('Perfiles de reparto inválidos.');
      return rows;
    }));
  }
  scheduled(targetId: string, profileId: string) {
    return this.http.get(`${this.url}/targets/${encodeURIComponent(targetId)}/distribution/scheduled`, {
      responseType: 'text', params: new HttpParams().set('profileId', profileId).set('outputScale', 2)
    }).pipe(map(text => {
      const row = exactJson(text) as ScheduledDistribution;
      if (row.targetId !== targetId || row.profileId !== profileId || row.assignmentSource !== 'PERSISTED_SCHEDULE_WORKSHEET_DATES' ||
          !row.byWorker || !Array.isArray(row.uncoveredHours) || typeof row.parameterSource !== 'string') throw new Error('El reparto no corresponde a la consulta.');
      row.monthlyTotal = { official: decimal(row.monthlyTotal.official), reference: decimal(row.monthlyTotal.reference) };
      Object.values(row.byWorker).forEach(total => { total.official = decimal(total.official); total.reference = decimal(total.reference); });
      return row;
    }));
  }
}
