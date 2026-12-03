import { ComplianceReport, PerformanceQuery } from './seller-performance.dto';

export interface ScopedComplianceQuery extends PerformanceQuery {
  workerId?: string; workedCode?: string; effectiveRole?: 'TITULAR' | 'APOYO';
}
export interface ScopedComplianceResponse {
  workerId: string | null; workedCode: string | null; effectiveRole: 'TITULAR' | 'APOYO' | null;
  approvedRoleScope: 'ALL_ROLES'; asOf: string; compliance: ComplianceReport;
}
export interface CertifiedIncentives {
  month: string; vendorDocument: string; asOf: string; unit: 'COP';
  state: 'AVAILABLE' | 'PARTIAL' | 'UNAVAILABLE'; reason: string | null; monthTotal: string | null;
  accumulatedState: 'AVAILABLE' | 'PARTIAL' | 'UNAVAILABLE'; accumulatedReason: string | null; accumulatedTotal: string | null;
  accumulatedFrom: string; coverage: { date: string; state: string }[]; source: string;
  daily?: { date: string; state: 'AVAILABLE' | 'UNAVAILABLE'; reason: string | null; total: string | null } | null;
}
export interface ExactWorkerHistory {
  periodFrom: string | null; periodTo: string | null;
  closedShifts: { total: string; asHolder: string; asSupport: string };
  byWeekday: { weekday: string; asHolder: { shifts: string; averageGallons: string | null; performancePercent: string | null }; asSupport: { shifts: string; averageGallons: string | null; performancePercent: string | null } }[];
  maxSale: { gallons: string; date: string; shiftCode: string } | null;
}
