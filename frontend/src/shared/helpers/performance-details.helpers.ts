import { CertifiedIncentives, ScopedComplianceQuery, ScopedComplianceResponse } from '../models/dtos/performance-details.dto';
import { exactJson, monthRange, signedDecimal, validDate } from './sales-statistics.helpers';
import { parseSellerPerformance, validatePerformanceQuery } from './seller-performance.helpers';

export function validateComplianceScope(query: ScopedComplianceQuery): void {
  validatePerformanceQuery(query);
  if (query.workerId !== undefined && (!/^[\da-f]{8}(?:-[\da-f]{4}){3}-[\da-f]{12}$/i.test(query.workerId) || /^0{8}(?:-0{4}){3}-0{12}$/.test(query.workerId)) ||
      query.workedCode !== undefined && (!query.workedCode.trim() || query.workedCode.length > 100) ||
      query.effectiveRole !== undefined && !['TITULAR', 'APOYO'].includes(query.effectiveRole)) throw new Error('Selecciona vendedor, código exacto y rol válidos.');
}
export function parseScopedCompliance(text: string, query: ScopedComplianceQuery): ScopedComplianceResponse {
  validateComplianceScope(query);
  const data = exactJson(text) as ScopedComplianceResponse;
  if (!data || data.workerId !== (query.workerId ?? null) || data.workedCode !== (query.workedCode ?? null) || data.effectiveRole !== (query.effectiveRole ?? null) ||
      data.approvedRoleScope !== 'ALL_ROLES' || !validDate(data.asOf)) throw new Error('El cumplimiento no corresponde al alcance consultado.');
  // This endpoint returns the C-14 report directly; the remaining envelope fields describe the request.
  const envelope = { source: 'CONFIRMED_SHIFT_SALES_HISTORY', unit: query.measure === 'FUEL_GALLONS' ? 'GALLONS' : 'COP',
    outputScale: query.outputScale, roundingMode: 'HALF_EVEN', asOf: data.asOf, compliance: data.compliance };
  // Do not serialize exactJson's decimal strings as numeric JS values.
  const decoded = parseSellerPerformance(JSON.stringify(envelope), query);
  if (query.workerId && decoded.compliance.sellers.some(row => row.workerId !== query.workerId) ||
      query.effectiveRole && decoded.compliance.reason !== 'APPROVAL_ROLE_SCOPE_MISMATCH') throw new Error('La aprobación no corresponde al alcance solicitado.');
  return { ...data, compliance: decoded.compliance };
}
export function parseCertifiedIncentives(text: string, month: string, document: string, date?: string): CertifiedIncentives {
  const data = exactJson(text) as CertifiedIncentives;
  monthRange(month);
  if (!data || data.month !== month || data.vendorDocument !== document || data.unit !== 'COP' || !validDate(data.asOf) ||
      data.source !== 'RECORDED_ADDITIVE_UNITS_AND_EFFECTIVE_DATED_RULES' || !Array.isArray(data.coverage)) throw new Error('Los incentivos no corresponden al mes y documento consultados.');
  const start = monthRange(data.accumulatedFrom).from;
  if (data.accumulatedFrom > month || month > data.asOf.slice(0, 7)) throw new Error('Período de incentivos inválido.');
  const amount = (state: string, reason: string | null, value: string | null) => {
    if (state === 'AVAILABLE' && reason === null && value !== null) return signedDecimal(value);
    if (state === 'PARTIAL' && reason === 'INCOMPLETE_SYNC' && value !== null) return signedDecimal(value);
    if (state === 'UNAVAILABLE' && ['INCOMPLETE_SYNC', 'UNRESOLVED_RULES'].includes(String(reason)) && value === null) return null;
    throw new Error('La fuente devolvió incentivos sin certificación válida.');
  };
  data.monthTotal = amount(data.state, data.reason, data.monthTotal);
  data.accumulatedTotal = amount(data.accumulatedState, data.accumulatedReason, data.accumulatedTotal);
  const end = monthRange(month).to < data.asOf ? monthRange(month).to : data.asOf;
  const count = (Date.parse(end + 'T00:00:00Z') - Date.parse(start + 'T00:00:00Z')) / 86400000 + 1;
  if (data.coverage.length !== count || data.coverage.some((day, index) => day.date !== new Date(Date.parse(start + 'T00:00:00Z') + index * 86400000).toISOString().slice(0, 10) ||
      !['PROCESSED', 'ABSENT_JOURNAL', 'OPEN_JOURNAL', 'ABSENT_SYNC', 'PENDING_SYNC', 'INVALID_SYNC'].includes(day.state))) throw new Error('Cobertura de incentivos incompleta o inválida.');
  if (data.state === 'AVAILABLE' && data.coverage.some(day => day.date >= monthRange(month).from && day.state !== 'PROCESSED') ||
      data.accumulatedState === 'AVAILABLE' && data.coverage.some(day => day.state !== 'PROCESSED')) throw new Error('Importes sin cobertura confirmada.');
  if (date) {
    if (!data.daily || data.daily.date !== date ||
        data.daily.state === 'AVAILABLE' && !data.coverage.some(day => day.date === date && day.state === 'PROCESSED'))
      throw new Error('El incentivo diario no corresponde a la fecha consultada.');
    data.daily.total = amount(data.daily.state, data.daily.reason, data.daily.total);
  }
  return data;
}
