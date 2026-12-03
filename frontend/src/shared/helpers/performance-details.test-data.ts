import { CertifiedIncentives, ScopedComplianceQuery, ScopedComplianceResponse } from '../models/dtos/performance-details.dto';
import { emptyPerformanceFixture, performanceQuery } from './seller-performance.test-data';
import { parseSellerPerformance } from './seller-performance.helpers';
import { monthRange } from './sales-statistics.helpers';

export function scopedComplianceFixture(query: ScopedComplianceQuery = performanceQuery): ScopedComplianceResponse {
  const base = parseSellerPerformance(JSON.stringify(emptyPerformanceFixture(query)), query);
  return { workerId: query.workerId ?? null, workedCode: query.workedCode ?? null, effectiveRole: query.effectiveRole ?? null,
    approvedRoleScope: 'ALL_ROLES', asOf: query.to, compliance: query.effectiveRole ? { ...base.compliance, availability: 'UNAVAILABLE', reason: 'APPROVAL_ROLE_SCOPE_MISMATCH', coverage: [] } : base.compliance };
}
export function certifiedIncentivesFixture(month = '2026-08', document = '001234'): CertifiedIncentives {
  const range = monthRange(month); const first = Date.parse(range.from + 'T00:00:00Z'), end = Date.parse(range.to + 'T00:00:00Z');
  return { month, vendorDocument: document, asOf: range.to, unit: 'COP', state: 'AVAILABLE', reason: null, monthTotal: '0',
    accumulatedState: 'AVAILABLE', accumulatedReason: null, accumulatedTotal: '0', accumulatedFrom: month,
    source: 'RECORDED_ADDITIVE_UNITS_AND_EFFECTIVE_DATED_RULES', coverage: Array.from({ length: (end - first) / 86400000 + 1 }, (_, index) => ({ date: new Date(first + index * 86400000).toISOString().slice(0, 10), state: 'PROCESSED' })) };
}
