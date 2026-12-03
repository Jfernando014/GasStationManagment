import { TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { vi } from 'vitest';
import { MonthlyFuelBudgetsComponent } from './monthly-fuel-budgets.component';
import { TargetPlanningService } from '../../../core/services/target-planning.service';

describe('SR-17 monthly fuel budgets', () => {
  function setup() {
    const current = { id: '1', fuelType: 'MOTOR', amount: '10.01', revision: '2', source: 'Acta', actor: 'admin', createdAt: '2026-08-01T00:00:00Z' };
    const api = { fuelStatus: vi.fn().mockReturnValue(of({ state: 'INCOMPLETE_FUEL_TARGETS', targets: [current], completeFuelTotal: null, configuredAggregate: '100', unit: 'GALLONS' })), saveFuel: vi.fn().mockReturnValue(of(current)), fuelHistory: vi.fn().mockReturnValue(of([current])) };
    TestBed.configureTestingModule({ imports: [MonthlyFuelBudgetsComponent], providers: [{ provide: TargetPlanningService, useValue: api }] });
    const fixture = TestBed.createComponent(MonthlyFuelBudgetsComponent); fixture.componentRef.setInput('year', 2026); fixture.componentRef.setInput('month', 8); fixture.detectChanges();
    return { fixture, page: fixture.componentInstance, api };
  }
  it('keeps incomplete totals absent and submits the selected current revision only after confirmation', () => {
    const { page, api, fixture } = setup(); expect(page.status()?.completeFuelTotal).toBeNull(); expect(fixture.nativeElement.textContent).toContain('Faltan presupuestos');
    page.amount = '12'; page.source = 'Acta corregida'; page.save(); expect(api.saveFuel).not.toHaveBeenCalled();
    page.approved = true; page.save(); expect(api.saveFuel).toHaveBeenCalledWith(2026, 8, 'MOTOR', '12', 'Acta corregida', '2'); expect(page.approved).toBe(false);
    page.fuel.set('EXTRA'); fixture.detectChanges(); expect(page.current()).toBeNull(); expect(page.amount).toBe('');
  });
  it('loads history and requires fresh review after a revision conflict', () => {
    const { page, api } = setup(); page.history(); expect(page.revisions()[0].revision).toBe('2');
    api.saveFuel.mockReturnValueOnce(throwError(() => new Error('HTTP 409'))); page.amount = '12'; page.source = 'Acta'; page.approved = true; page.save();
    expect(page.approved).toBe(false); expect(page.error()).toContain('409'); expect(api.fuelStatus).toHaveBeenCalledTimes(2);
  });
});
