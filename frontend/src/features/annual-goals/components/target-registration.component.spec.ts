import { TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { vi } from 'vitest';
import { TargetRegistrationComponent } from './target-registration.component';
import { SalesTargetsService } from '../../../core/services/sales-targets.service';
import { ApiError } from '../../../shared/models/api-error.model';

describe('Explicit monthly and basket target registration', () => {
  function setup() {
    const api = { create: vi.fn().mockReturnValue(of({ id: '1' })), update: vi.fn().mockReturnValue(of({ id: '1', revision: '3' })), revisions: vi.fn().mockReturnValue(of([])) };
    TestBed.configureTestingModule({ imports: [TargetRegistrationComponent], providers: [{ provide: SalesTargetsService, useValue: api }] });
    const fixture = TestBed.createComponent(TargetRegistrationComponent);
    fixture.componentRef.setInput('year', 2026); fixture.componentRef.setInput('month', 10); fixture.componentRef.setInput('targets', []); fixture.detectChanges();
    return { fixture, component: fixture.componentInstance, api };
  }
  it('requires explicit approval and persists the selected monthly category/unit without annual prorating', () => {
    const { component, api } = setup(); component.category.set('BASKET'); component.value = '123.45';
    component.save(); expect(api.create).not.toHaveBeenCalled(); component.approved = true; component.save();
    expect(api.create).toHaveBeenCalledWith({ year: 2026, month: 10, category: 'BASKET', unit: 'COP', value: '123.45', maximumSale: '' });
    expect(component.success()).toContain('persistida');
  });
  it('requires current revision, reason and explicit confirmation to update a monthly target', () => {
    const { component, fixture, api } = setup();
    const target = { id: '1', year: 2026, month: 10, category: 'FUEL_AGGREGATE', value: '100', maximumSale: null, unit: 'GALLONS', revision: '2' };
    fixture.componentRef.setInput('targets', [target]); fixture.detectChanges();
    expect(component.value).toBe('100'); component.value = '150'; component.approved = true; component.save(); expect(api.update).not.toHaveBeenCalled();
    component.reason = 'Acta corregida'; component.save(); expect(api.update).toHaveBeenCalledWith(target, '150', '', 'Acta corregida'); expect(api.create).not.toHaveBeenCalled();
  });
  it('supports both annual categories with a mandatory maximum, and never invents a missing revision', () => {
    const { component, fixture, api } = setup(); component.period.set('annual'); component.category.set('BASKET'); fixture.detectChanges();
    component.value = '10'; component.approved = true; component.save(); expect(api.create).not.toHaveBeenCalled();
    component.maximum = '15'; component.save(); expect(api.create).toHaveBeenCalledWith(expect.objectContaining({ month: null, category: 'BASKET', unit: 'COP' }));
    component.period.set('monthly'); component.category.set('FUEL_AGGREGATE'); fixture.componentRef.setInput('targets', [{ id: '1', year: 2026, month: 10, category: 'FUEL_AGGREGATE', value: '100', maximumSale: null, unit: 'GALLONS' }]); fixture.detectChanges();
    component.value = '150'; component.reason = 'Acta'; component.approved = true; component.save(); expect(api.update).not.toHaveBeenCalled();
  });
  it.each([401,403,409,500])('shows HTTP %s without claiming success or retaining approval', status => {
    const { component, api } = setup(); api.create.mockReturnValue(throwError(() => new ApiError(status, { detail: 'Rejected test request' })));
    component.value = '10'; component.approved = true; component.save();
    expect(component.success()).toBe(''); expect(component.error()).toContain('Rejected'); expect(component.approved).toBe(false); expect(component.saving()).toBe(false);
  });
});
