import { GoalCompliance, TargetProjection } from '../../../core/services/target-planning.service';
export function emptyGoalCompliance(from = '2026-08-01', to = '2026-08-31'): GoalCompliance {
  return { from, to, unit: 'GALLONS', state: 'UNAVAILABLE', reason: 'NO_CONFIRMED_HISTORY', attendanceReason: null,
    coverage: [{ date: from, status: 'ABSENT' }], global: { sales: null, target: null, percent: null, reason: 'NO_CONFIRMED_HISTORY', revision: null }, workers: [] };
}
export function completeProjection(): TargetProjection {
  return { targetId: '9007199254740993', revision: '2', profileId: '9007199254740994', source: 'PLANNED', from: '2026-08-01', to: '2026-08-31',
    state: 'PROJECTION', reason: null, unit: 'GALLONS', total: { official: '10.01', reference: '10' },
    byDate: { '2026-08-01': { official: '10.01', reference: '10' } }, byWorker: { 'worker-id': { official: '10.01', reference: '10' } },
    byShift: [{ workerId: 'worker-id', workedCode: 'T1', support: false, totals: { official: '10.01', reference: '10' } }], uncoveredHours: [], parameterSource: 'Acta aprobada' };
}
