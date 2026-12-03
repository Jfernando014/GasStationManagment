import { TestBed } from '@angular/core/testing';
import { of, Subject, throwError } from 'rxjs';
import { vi } from 'vitest';
import { ScheduledDistributionComponent } from './scheduled-distribution.component';
import { TargetPlanningService, TargetProjection } from '../../../core/services/target-planning.service';
import { SalesDistributionService } from '../../../core/services/sales-distribution.service';
import { WorkersService } from '../../../core/services/workers.service';
import { completeProjection } from '../testing/goal-fixtures';

describe('SR-17 configured distribution', () => {
  function setup() {
    const view = completeProjection();
    const api = { projection: vi.fn().mockReturnValue(of(view)), approved: vi.fn().mockReturnValue(of({ state: 'NO_APPROVED_TARGETS', reason: 'NO_APPROVED_TARGET_FOR_EXACT_SCOPE', targets: [] })), approve: vi.fn().mockReturnValue(of({ state: 'APPROVED', targets: [] })) };
    TestBed.configureTestingModule({ imports: [ScheduledDistributionComponent], providers: [
      { provide: TargetPlanningService, useValue: api }, { provide: SalesDistributionService, useValue: { profiles: () => of([{ id: view.profileId, profile: { name: 'Perfil real', source: 'Acta' } }]) } }, { provide: WorkersService, useValue: { list: () => of([]) } }
    ] });
    const fixture = TestBed.createComponent(ScheduledDistributionComponent);
    fixture.componentRef.setInput('fuel', { id: view.targetId, year: 2026, month: 8, category: 'FUEL_AGGREGATE', unit: 'GALLONS', value: '10.01', revision: '2' }); fixture.detectChanges();
    const page = fixture.componentInstance; page.profileId = view.profileId; page.consult();
    return { fixture, page, api, view };
  }
  it('reads the distribution without asking for seller approvals', () => {
    const { page, api, view } = setup();
    expect(page.view()).toEqual(view);
    expect(api.approved).not.toHaveBeenCalled();
    expect(api.approve).not.toHaveBeenCalled();
  });
  it('exports the server distribution and uncovered hours without reallocating', () => {
    const { page, view } = setup(); page.view.set({ ...view, uncoveredHours: [{ date: '2026-08-01', hour: '0' }] });
    const sheets = page.sheets(page.view()!); expect(sheets[1].rows[0][1]).toBe('10.01'); expect(sheets[2].rows[0][0]).toBe('2026-08-01'); expect(sheets[3].rows[0][1]).toBe('T1'); expect(sheets[4].rows).toEqual([['2026-08-01', '0']]);
  });
  it('cancels obsolete projections and exposes a failed read', () => {
    const { page, api, view } = setup(); const obsolete = new Subject<TargetProjection>(); api.projection.mockReturnValueOnce(obsolete); page.consult(); page.workedCode = 'T2'; page.invalidate(); obsolete.next(view); expect(page.view()).toBeNull();
    page.workedCode = ''; api.projection.mockReturnValueOnce(throwError(() => new Error('HTTP 502'))); page.consult();
    expect(page.view()).toBeNull(); expect(page.error()).toContain('502');
  });
});
