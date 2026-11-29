import { TestBed } from '@angular/core/testing';
import { of, Subject, throwError } from 'rxjs';
import { vi } from 'vitest';
import { ScheduledDistributionComponent } from './scheduled-distribution.component';
import { TargetPlanningService, TargetProjection } from '../../../core/services/target-planning.service';
import { SalesDistributionService } from '../../../core/services/sales-distribution.service';
import { WorkersService } from '../../../core/services/workers.service';
import { completeProjection } from '../testing/goal-fixtures';

describe('SR-17 projection and explicit approval', () => {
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
  it('separates projections from persisted approvals and requires review, source and confirmation', () => {
    const { page, api, view } = setup(); expect(api.approve).not.toHaveBeenCalled();
    page.propose('worker-id'); page.approve(); expect(api.approve).not.toHaveBeenCalled();
    page.reason = 'Acta 17'; page.approve(); expect(api.approve).not.toHaveBeenCalled();
    page.confirmed = true; page.approve(); expect(api.approve).toHaveBeenCalledWith(view, 'worker-id', 'Acta 17');
    expect(api.approved).toHaveBeenCalledTimes(2); expect(page.proposal()).toBeNull(); expect(page.confirmed).toBe(false);
  });
  it('never approves partial coverage, and exports every server distribution level without reallocation', () => {
    const { page, api, view } = setup(); page.view.set({ ...view, state: 'PARTIAL_PROJECTION', uncoveredHours: [{ date: '2026-08-01', hour: '0' }] });
    page.propose('worker-id'); expect(page.proposal()).toBeNull(); page.confirmed = true; page.approve(); expect(api.approve).not.toHaveBeenCalled();
    const sheets = page.sheets(page.view()!); expect(sheets[1].rows[0][2]).toBe('10.01'); expect(sheets[2].rows[0][0]).toBe('2026-08-01'); expect(sheets[3].rows[0][1]).toBe('T1'); expect(sheets[4].rows).toEqual([['2026-08-01', '0']]);
  });
  it('cancels obsolete projections and invalidates a rejected revision before any retry', () => {
    const { page, api, view } = setup(); const obsolete = new Subject<TargetProjection>(); api.projection.mockReturnValueOnce(obsolete); page.consult(); page.workedCode = 'T2'; page.invalidate(); obsolete.next(view); expect(page.view()).toBeNull();
    page.workedCode = ''; page.consult(); page.propose('worker-id'); page.reason = 'Acta'; page.confirmed = true; api.approve.mockReturnValueOnce(throwError(() => new Error('HTTP 409'))); page.approve();
    expect(page.view()).toBeNull(); expect(page.proposal()).toBeNull(); expect(page.error()).toContain('409'); page.approve(); expect(api.approve).toHaveBeenCalledTimes(1);
  });
  it('preserves a complete projection when only the approval source fails', () => {
    const { page, api } = setup(); api.approved.mockReturnValueOnce(throwError(() => new Error('HTTP 502'))); page.consult(); expect(page.view()?.state).toBe('PROJECTION'); expect(page.approvedTargets()).toBeNull(); expect(page.error()).toContain('502');
  });
  it('waits for refreshed persisted approvals before enabling the combined export', () => {
    const { page, api, fixture } = setup(); const refreshed = new Subject<{state: string; reason: null; targets: never[]}>();
    api.approved.mockReturnValueOnce(refreshed); page.propose('worker-id'); page.reason = 'TEST approved'; page.confirmed = true; page.approve(); fixture.detectChanges();
    expect(page.approvalLoading()).toBe(true); expect(page.approvedTargets()).toBeNull();
    const button = [...fixture.nativeElement.querySelectorAll('button') as NodeListOf<HTMLButtonElement>].find(row => row.textContent?.includes('EXPORTAR REPARTO'))!;
    expect(button.disabled).toBe(true); refreshed.next({state:'APPROVED',reason:null,targets:[]}); fixture.detectChanges(); expect(page.approvalLoading()).toBe(false); expect(button.disabled).toBe(false);
  });
});
