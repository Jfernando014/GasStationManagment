import { TestBed } from '@angular/core/testing';
import { of, Subject, throwError } from 'rxjs';
import { vi } from 'vitest';
import { GoalComplianceComponent } from '../components/goal-compliance.component';
import { GoalCompliance, TargetPlanningService } from '../../../core/services/target-planning.service';
import { WorkersService } from '../../../core/services/workers.service';
import { emptyGoalCompliance } from '../testing/goal-fixtures';
import { provideRouter } from '@angular/router';

describe('SR-17 confirmed goal compliance', () => {
  const api = { compliance: vi.fn() };
  beforeEach(() => {
    api.compliance.mockReset().mockImplementation((from: string, to: string) => of(emptyGoalCompliance(from, to)));
    TestBed.configureTestingModule({ imports: [GoalComplianceComponent], providers: [provideRouter([]), { provide: TargetPlanningService, useValue: api }, { provide: WorkersService, useValue: { list: () => of([]) } }] });
  });
  it('queries days, leap months and explicit weeks while filtering sellers on the same station report', () => {
    const fixture = TestBed.createComponent(GoalComplianceComponent); const page = fixture.componentInstance;
    page.period = 'day'; page.from = '2026-08-03'; page.workerId = 'worker-id'; page.consult();
    expect(api.compliance).toHaveBeenLastCalledWith('2026-08-03', '2026-08-03', 'FUEL_AGGREGATE', undefined, undefined);
    page.period = 'month'; page.month = '2028-02'; page.category = 'BASKET'; page.consult();
    expect(api.compliance).toHaveBeenLastCalledWith('2028-02-01', '2028-02-29', 'BASKET', undefined, undefined);
    page.period = 'week'; page.from = '2026-08-03'; page.to = '2026-08-08'; page.consult();
    expect(api.compliance).toHaveBeenLastCalledWith('2026-08-03', '2026-08-08', 'BASKET', undefined, undefined);
    page.to = '2026-08-01'; const calls = api.compliance.mock.calls.length; page.consult(); expect(api.compliance).toHaveBeenCalledTimes(calls); expect(page.report()).toBeNull();
  });
  it('preserves certified zero and unavailable values separately in the UI and exports', () => {
    const data = emptyGoalCompliance(); data.state = 'PARTIAL'; data.reason = 'INCOMPLETE_OR_UNAPPROVED_TARGETS';
    data.workers = [{ workerId: 'zero', sales: '0', approvedTarget: '10', percent: '0', state: 'AVAILABLE', reason: null, source: 'Acta' }, { workerId: 'missing', sales: null, approvedTarget: '10', percent: null, state: 'UNAVAILABLE', reason: 'INCOMPLETE_HISTORY', source: 'Acta' }];
    api.compliance.mockReturnValue(of(data)); const fixture = TestBed.createComponent(GoalComplianceComponent); fixture.detectChanges(); const page = fixture.componentInstance;
    expect(fixture.nativeElement.textContent).toContain('0 %'); expect(fixture.nativeElement.textContent).toContain('Faltan ventas confirmadas');
    expect(page.sheets(data)[2].rows[1][1]).toBeNull(); expect(page.sheets(data)[2].rows[0][3]).toBe('0');
    expect(page.sheets(data)[1].rows[0][0]).toBeNull();
  });
  it('cancels obsolete requests, clears stale exports and reports source failures', () => {
    const fixture = TestBed.createComponent(GoalComplianceComponent); const page = fixture.componentInstance;
    const obsolete = new Subject<GoalCompliance>(); api.compliance.mockReturnValueOnce(obsolete); page.consult(); page.invalidate(); obsolete.next(emptyGoalCompliance()); expect(page.report()).toBeNull();
    api.compliance.mockReturnValueOnce(throwError(() => new Error('HTTP 502'))); page.consult(); expect(page.report()).toBeNull(); expect(page.loading()).toBe(false); expect(page.error()).toContain('502');
  });
});
