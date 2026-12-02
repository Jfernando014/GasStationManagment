import { TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { vi } from 'vitest';
import { PerformanceParametersComponent } from './performance-parameters.component';
import { PerformanceParametersService } from '../../../core/services/performance-parameters.service';

describe('Performance factor administration', () => {
  function setup() {
    const api = { list: vi.fn().mockReturnValue(of({ targets: [], multipliers: [], classifications: [] })),
      register: vi.fn().mockReturnValue(of({ id: '1' })) };
    TestBed.configureTestingModule({ imports: [PerformanceParametersComponent], providers: [{ provide: PerformanceParametersService, useValue: api }] });
    const fixture = TestBed.createComponent(PerformanceParametersComponent);
    fixture.componentRef.setInput('from', '2026-08-01');
    fixture.componentRef.setInput('to', '2026-08-31');
    fixture.componentRef.setInput('historicalCodes', ['CUSTOM-12H']);
    fixture.detectChanges();
    return { fixture, api, page: fixture.componentInstance };
  }
  it('requires confirmation and sends the configured factor in exact decimal text', () => {
    const { page, api } = setup();
    page.save(); expect(api.register).not.toHaveBeenCalled();
    page.form.patchValue({ value: '1.123456789012', source: 'Ficha de validación' });
    page.form.controls.approved.setValue(true);
    page.save();
    expect(api.register).toHaveBeenCalledWith('multipliers', expect.objectContaining({ period: 'DAY', unit: 'DIMENSIONLESS', measure: 'FUEL_GALLONS' }), '1.123456789012');
    expect(page.form.controls.approved.value).toBe(false);
  });
  it('does not certify an edited value and keeps the form available after a rejected classification', () => {
    const { page, api, fixture } = setup();
    page.form.controls.approved.setValue(true);
    page.form.controls.value.setValue('1.5');
    expect(page.form.controls.approved.value).toBe(false);
    page.form.patchValue({ kind: 'classifications', workedCode: 'CUSTOM-12H', source: 'Acta de validación' });
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('select[formControlName=workedCode] option[value=CUSTOM-12H]')).not.toBeNull();
    page.form.controls.approved.setValue(true);
    api.register.mockReturnValueOnce(throwError(() => new Error('Conflict')));
    page.save();
    expect(api.register).toHaveBeenCalledWith('classifications', expect.objectContaining({ workedCode: 'CUSTOM-12H' }), '1.5');
    expect(page.form.enabled).toBe(true); expect(page.error()).toContain('vigencia');
  });
  it('shows concise factor revisions without approval controls for sellers or technical units', () => {
    const { page, api, fixture } = setup();
    api.list.mockReturnValue(of({ targets: [], multipliers: [{ id: '1', period: 'NIGHT', multiplier: '1.123456789012',
      measure: 'BASKET_COP', unit: 'DIMENSIONLESS', date_from: '2026-08-01', date_to: '2026-08-31', source: 'Acta', created_by: 'admin' }], classifications: [] }));
    page.load(); fixture.detectChanges();
    const content = fixture.nativeElement.querySelector('table').textContent;
    expect(content).toContain('1,1235 ×'); expect(content).toContain('Nocturna');
    expect(content).not.toContain('DIMENSIONLESS');
    expect(fixture.nativeElement.querySelector('select[formControlName=workerId]')).toBeNull();
  });
});