import { TestBed } from '@angular/core/testing';
import { of, Subject, throwError } from 'rxjs';
import { vi } from 'vitest';
import { AnnualGoalsPageComponent } from './annual-goals-page.component';
import { SalesTargetsService } from '../../../core/services/sales-targets.service';
import { TargetPlanningService } from '../../../core/services/target-planning.service';
import { WorkersService } from '../../../core/services/workers.service';
import { SalesDistributionService } from '../../../core/services/sales-distribution.service';
import { SalesTargetResponse } from '../../../shared/models/dtos/sales-target.dto';
import { emptyGoalCompliance } from '../testing/goal-fixtures';
import { provideRouter } from '@angular/router';

describe('SR-17 Metas workspace', () => {
  const api = { list: vi.fn() };
  beforeEach(() => {
    api.list.mockReset().mockReturnValue(of([]));
    TestBed.configureTestingModule({ imports: [AnnualGoalsPageComponent], providers: [provideRouter([]),
      { provide: SalesTargetsService, useValue: api }, { provide: WorkersService, useValue: { list: () => of([]) } },
      { provide: SalesDistributionService, useValue: { profiles: () => of([]) } },
      { provide: TargetPlanningService, useValue: { compliance: (from: string, to: string) => of(emptyGoalCompliance(from, to)), fuelStatus: () => of({ state: 'INCOMPLETE_FUEL_TARGETS', targets: [], completeFuelTotal: null, configuredAggregate: null, unit: 'GALLONS' }) } }
    ] });
  });
  it('shows real empty states and keeps registration and profile configuration available', () => {
    const fixture = TestBed.createComponent(AnnualGoalsPageComponent); fixture.detectChanges();
    fixture.componentInstance.tab.set('metas'); fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Falta la meta mensual');
    expect(fixture.nativeElement.textContent).toContain('Falta un perfil de reparto');
    expect(fixture.nativeElement.querySelector('app-target-registration')).not.toBeNull();
    expect(fixture.nativeElement.querySelector('app-monthly-fuel-budgets')).not.toBeNull();
    expect(fixture.componentInstance.monthlyFuel()).toBeNull();
  });
  it('cancels an obsolete year request and never keeps stale budgets after a failure', () => {
    const obsolete = new Subject<SalesTargetResponse[]>(); api.list.mockReturnValueOnce(obsolete);
    const fixture = TestBed.createComponent(AnnualGoalsPageComponent); const page = fixture.componentInstance;
    api.list.mockReturnValueOnce(of([])); page.yearControl.setValue(2028); obsolete.next([{ id: 'old' } as SalesTargetResponse]);
    expect(page.targets()).toEqual([]); expect(page.ready()).toBe(true);
    api.list.mockReturnValueOnce(throwError(() => new Error('Sin conexión'))); page.retry();
    expect(page.ready()).toBe(false); expect(page.targets()).toEqual([]); expect(page.loadError()).toContain('Sin conexión');
  });
  it('selects only the monthly category without substituting an annual target', () => {
    const fixture = TestBed.createComponent(AnnualGoalsPageComponent); const page = fixture.componentInstance;
    page.monthControl.setValue(2);
    page.targets.set([{ id: '1', year: page.year(), month: null, category: 'FUEL_AGGREGATE', value: '100' }, { id: '2', year: page.year(), month: 2, category: 'BASKET', value: '0' }] as SalesTargetResponse[]);
    expect(page.monthlyFuel()).toBeNull(); expect(page.monthlyBasket()?.value).toBe('0');
  });
  it('locks period changes and reloads while a mutation is in progress', () => {
    const fixture = TestBed.createComponent(AnnualGoalsPageComponent); const page = fixture.componentInstance;
    page.setBusy(true); expect(page.yearControl.disabled).toBe(true); expect(page.monthControl.disabled).toBe(true);
    const calls = api.list.mock.calls.length; page.retry(); expect(api.list).toHaveBeenCalledTimes(calls);
    page.setBusy(false); expect(page.yearControl.enabled).toBe(true); expect(page.monthControl.enabled).toBe(true);
  });
});
