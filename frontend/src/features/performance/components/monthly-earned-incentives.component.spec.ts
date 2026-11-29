import { TestBed } from '@angular/core/testing';
import { of, Subject, throwError } from 'rxjs';
import { vi } from 'vitest';
import { MonthlyEarnedIncentivesComponent } from './monthly-earned-incentives.component';
import { IncentiveCalculationService } from '../../incentives/services/incentive-calculation.service';
import { AdditiveSalesService } from '../../incentives/services/additive-sales.service';
import { MonthResult } from '../../incentives/models/incentive-calculation.model';
import { ApiError } from '../../../shared/models/api-error.model';

describe('Actual monthly incentives in performance/goals', () => {
  function setup() {
    const api = { getMonth: vi.fn().mockReturnValue(of({ outcome: 'OK', data: { month: '2026-10', accumulatedFrom: '2025-11', vendors: [] } })) };
    const sales = { listPending: vi.fn().mockReturnValue(of([{ date: '2026-10-24', attempts: 1 }, { date: '2026-11-01', attempts: 1 }])) };
    TestBed.configureTestingModule({ imports: [MonthlyEarnedIncentivesComponent], providers: [{ provide: IncentiveCalculationService, useValue: api }, { provide: AdditiveSalesService, useValue: sales }] });
    const fixture = TestBed.createComponent(MonthlyEarnedIncentivesComponent); fixture.componentRef.setInput('month', '2026-10'); return { fixture, component: fixture.componentInstance, api, sales };
  }
  it('queries the explicit month and distinguishes missing earnings from incomplete coverage and hypothetical bonuses', () => {
    const { fixture, component, api } = setup(); fixture.detectChanges();
    expect(api.getMonth).toHaveBeenCalledWith('2026-10'); expect(component.pending()).toHaveLength(1);
    expect(fixture.nativeElement.textContent).toContain('No hay incentivos registrados'); expect(fixture.nativeElement.textContent).toContain('no acredita');
  });
  it('retains coverage errors and invalid-month states without showing zero incentives', () => {
    const { fixture, component, api, sales } = setup();
    api.getMonth.mockReturnValue(of({ outcome: 'INVALID_MONTH', message: 'Mes sin contrato de incentivos' })); sales.listPending.mockReturnValue(throwError(() => new ApiError(502, { detail: 'Coverage unavailable' }))); fixture.detectChanges();
    expect(component.coverageError()).toContain('Coverage unavailable'); expect(fixture.nativeElement.textContent).toContain('Mes sin contrato');
    expect(fixture.nativeElement.textContent).not.toContain('No hay incentivos registrados');
  });
  it('cancels stale requests when the month changes', () => {
    const { fixture, component, api } = setup(); const old = new Subject<MonthResult>(); api.getMonth.mockReturnValueOnce(old); fixture.detectChanges();
    fixture.componentRef.setInput('month', '2026-11'); fixture.detectChanges();
    old.next({ outcome: 'ERROR', message: 'stale' });
    expect(component.result()?.outcome).toBe('OK'); expect(api.getMonth).toHaveBeenLastCalledWith('2026-11');
  });
});
