import { TestBed } from '@angular/core/testing';
import { Subject, of, throwError } from 'rxjs';
import { vi } from 'vitest';
import { ScheduledDistributionComponent } from './scheduled-distribution.component';
import { SalesDistributionService, ScheduledDistribution } from '../../../core/services/sales-distribution.service';
import { WorkersService } from '../../../core/services/workers.service';
import { SalesTargetResponse } from '../../../shared/models/dtos/sales-target.dto';
import { ApiError } from '../../../shared/models/api-error.model';

describe('C-14 persisted schedule distribution', () => {
  const fuel: SalesTargetResponse = { id: '5', year: 2026, month: 8, category: 'FUEL_AGGREGATE', unit: 'GALLONS', value: '100', maximumSale: null, createdAt: '2026-08-01T00:00:00Z' };
  const result: ScheduledDistribution = { targetId: '5', profileId: '8', parameterSource: 'Approved registered profile', assignmentSource: 'PERSISTED_SCHEDULE_WORKSHEET_DATES',
    monthlyTotal: { official: '100', reference: '100' }, byWorker: { worker: { official: '100', reference: '100' } }, uncoveredHours: [] };
  function setup(profileError = false) {
    const api = { profiles: vi.fn().mockReturnValue(profileError ? throwError(() => new ApiError(502, { detail: 'Fuente no disponible' })) : of([{ id: '8', profile: { name: 'Stored', source: 'Approved' } }])), scheduled: vi.fn().mockReturnValue(of(result)) };
    TestBed.configureTestingModule({ imports: [ScheduledDistributionComponent], providers: [{ provide: SalesDistributionService, useValue: api }, { provide: WorkersService, useValue: { list: () => of([]) } }] });
    const fixture = TestBed.createComponent(ScheduledDistributionComponent); fixture.componentRef.setInput('fuel', fuel); fixture.detectChanges();
    return { api, fixture, component: fixture.componentInstance };
  }
  it('requires an explicit registered profile and displays computed official allocation without persisting individual goals', () => {
    const { component, api } = setup(); expect(component.profileId()).toBe(''); component.consult(); expect(api.scheduled).not.toHaveBeenCalled();
    component.selectProfile('8'); component.consult(); expect(api.scheduled).toHaveBeenCalledWith('5', '8'); expect(component.rows()[0].fuel).toBe('100'); expect(component.rows()[0].share).toBe('100.00'); expect(component.rows()[0].basket).toBeNull();
  });
  it('cancels a previous monthly calculation when targets change', () => {
    const { component, api, fixture } = setup(); const response = new Subject<ScheduledDistribution>(); api.scheduled.mockReturnValue(response);
    component.selectProfile('8'); component.consult(); expect(component.loading()).toBe(true);
    fixture.componentRef.setInput('fuel', { ...fuel, id: '6', month: 9 }); fixture.detectChanges(); response.next(result);
    expect(component.fuelResult()).toBeNull(); expect(component.rows()).toEqual([]); expect(component.loading()).toBe(false);
  });
  it('proposes only a computed official monthly amount for explicit individual approval, never a daily prorating', () => {
    const { component } = setup(); component.selectProfile('8'); component.consult();
    component.propose('worker','100','FUEL_GALLONS');
    expect(component.proposal()).toEqual({ workerId:'worker',amount:'100',measure:'FUEL_GALLONS' });
    expect(component.targetWindow()).toEqual({from:'2026-08-01',to:'2026-08-31'});
    component.selectProfile(''); expect(component.proposal()).toBeNull();
  });
  it('does not propose individual targets from an incomplete coverage or an amount not returned by the server', () => {
    const { component, api } = setup(); api.scheduled.mockReturnValue(of({...result,uncoveredHours:[{date:'2026-08-01',hour:'0'}]}));
    component.selectProfile('8'); component.consult(); component.propose('worker','100','FUEL_GALLONS'); expect(component.proposal()).toBeNull();
    api.scheduled.mockReturnValue(of(result)); component.consult(); component.propose('worker','200','FUEL_GALLONS'); expect(component.proposal()).toBeNull();
  });
  it('retains a profile source failure across month changes instead of claiming missing configuration', () => {
    const { component, fixture } = setup(true); expect(component.profilesError()).toContain('Fuente no disponible');
    fixture.componentRef.setInput('fuel', null); fixture.detectChanges(); expect(component.profilesError()).toContain('Fuente no disponible');
    expect(fixture.nativeElement.textContent).not.toContain('Falta configuración: no hay perfiles');
  });
});
