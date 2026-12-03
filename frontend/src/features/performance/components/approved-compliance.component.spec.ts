import { TestBed } from '@angular/core/testing';
import { of, Subject, throwError } from 'rxjs';
import { vi } from 'vitest';
import { ApprovedComplianceComponent } from './approved-compliance.component';
import { GoalCompliance, TargetPlanningService } from '../../../core/services/target-planning.service';
import { emptyGoalCompliance } from '../../annual-goals/testing/goal-fixtures';

describe('Performance ranking with the shared goal compliance report', () => {
  const query = { from: '2026-08-01', to: '2026-08-31', measure: 'FUEL_GALLONS' };
  const missing = '90123456-abcd-7890-9876-123456789abc';
  function setup() {
    const data = emptyGoalCompliance(query.from, query.to);
    data.workers = [
      { workerId: 'a', sales: '12', approvedTarget: '10', percent: '120', reason: null, state: 'AVAILABLE', source: 'workbook' },
      { workerId: missing, sales: null, approvedTarget: '4', percent: null, reason: 'NO_RECORDED_SELLER_CLOSES', state: 'UNAVAILABLE', source: 'workbook' }
    ];
    const api = { compliance: vi.fn().mockReturnValue(of(data)) };
    TestBed.configureTestingModule({ imports: [ApprovedComplianceComponent], providers: [{ provide: TargetPlanningService, useValue: api }] });
    const fixture = TestBed.createComponent(ApprovedComplianceComponent);
    fixture.componentRef.setInput('query', query);
    fixture.componentRef.setInput('names', new Map([['a', 'Ana']]));
    return { fixture, page: fixture.componentInstance, api, data };
  }
  it('keeps the server rank when filtering locally and preserves a meta without a close', () => {
    const { fixture, page, api, data } = setup(); fixture.detectChanges();
    expect(api.compliance).toHaveBeenCalledWith(query.from, query.to, 'FUEL_AGGREGATE');
    expect(page.sheets(data)[1].rows).toEqual([
      [1, 'Ana', '12', '10', '120', ''],
      [null, 'Vendedor sin nombre registrado', null, '4', null, 'Sin cierres registrados del vendedor.']
    ]);
    expect(fixture.nativeElement.textContent).not.toContain(missing);
    fixture.componentRef.setInput('seller', missing); fixture.detectChanges();
    expect(page.sheets(data)[1].rows).toHaveLength(1);
    expect(api.compliance).toHaveBeenCalledTimes(1);
  });
  it('cancels obsolete requests and clears results on errors', () => {
    const { fixture, page, api, data } = setup();
    const old = new Subject<GoalCompliance>(); api.compliance.mockReturnValueOnce(old);
    fixture.detectChanges();
    fixture.componentRef.setInput('query', { ...query, to: '2026-08-28' }); fixture.detectChanges();
    old.next({ ...data, from: '2000-01-01' });
    expect(page.report()).toBe(data);
    api.compliance.mockReturnValueOnce(throwError(() => new Error('502')));
    page.load(); fixture.detectChanges();
    expect(page.report()).toBeNull(); expect(page.error()).toContain('No se pudo');
    fixture.componentRef.setInput('query', null); fixture.detectChanges();
    expect(page.loading()).toBe(false);
  });
  it('explains a missing close without claiming the existing target is missing', () => {
    const { fixture, data } = setup();
    data.reason = 'INCOMPLETE_OR_MISSING_TARGETS'; fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Las metas están registradas. Faltan cierres confirmados');
    expect(fixture.nativeElement.textContent).not.toContain('pendientes de una meta');
  });
});
