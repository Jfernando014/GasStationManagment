import { inject, Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { map } from 'rxjs';
import { getApiBaseUrl } from '../config/api-base';
import { decimal, exactJson } from '../../shared/helpers/sales-statistics.helpers';

export interface StoredDistributionProfile { id: string; profile: { name: string; source: string } }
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
