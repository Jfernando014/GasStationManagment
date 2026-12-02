import { TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { vi } from 'vitest';
import { ScenariosComponent } from './components/scenarios.component';
import { StatisticsWorkspace } from './statistics-workspace';
import { SalesStatisticsService } from '../../core/services/sales-statistics.service';
import { SalesDistributionService } from '../../core/services/sales-distribution.service';
import { ShiftsScheduleService } from '../../core/services/shifts-schedule.service';
import { SalesVendorCloseService } from '../../core/services/sales-vendor-close.service';
import { DistributionProfileFormComponent } from '../annual-goals/components/distribution-profile-form.component';
import { DailyRecordedClosesComponent } from '../performance/components/daily-recorded-closes.component';
import { factorOrigin } from '../performance/helpers/performance-display';

describe('SR-17 functional closure', () => {
  it('compares holidays from the period selected inside Scenarios and explains absent observations', async () => {
    const api = { historical: vi.fn().mockReturnValue(of({ availability: 'AVAILABLE', reason: null, coverage: [], observations: [],
      analysis: { series: [ { label: 'Festivo / Diurna', average: null, observations: 0, available: false }, { label: 'Festivo / Nocturna', average: null, observations: 0, available: false } ] } })) };
    TestBed.configureTestingModule({ imports: [ScenariosComponent], providers: [StatisticsWorkspace, { provide: SalesStatisticsService, useValue: api }] });
    const fixture = TestBed.createComponent(ScenariosComponent);
    const component = fixture.componentInstance;
    fixture.detectChanges(); await fixture.whenStable();
    const start = fixture.nativeElement.querySelector('input[name=scenarioFrom]') as HTMLInputElement;
    start.value = '2026-08-01'; start.dispatchEvent(new Event('input'));
    const end = fixture.nativeElement.querySelector('input[name=scenarioTo]') as HTMLInputElement;
    end.value = '2026-08-28'; end.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    component.first.dayType = 'HOLIDAY'; component.second.dayType = 'HOLIDAY';
    component.workspace.compare(component.first, component.second); fixture.detectChanges();
    expect(api.historical).toHaveBeenCalledWith(expect.objectContaining({ from: '2026-08-01', to: '2026-08-28' }), expect.objectContaining({ first: expect.objectContaining({ dayType: 'HOLIDAY', journey: 'DAY' }) }));
    expect(fixture.nativeElement.textContent).toContain('No hay observaciones para este escenario');
    expect(fixture.nativeElement.querySelectorAll('.scenario-card select').length).toBe(4);
    component.workspace.invalidateComparison(); fixture.detectChanges();
    expect(fixture.nativeElement.textContent).not.toContain('0 observaciones confirmadas');
    component.workspace.source.set('explicit'); fixture.detectChanges();
    expect(component.first.dayType).toBe('ALL');
    expect(component.second.dayType).toBe('ALL');
    expect(fixture.nativeElement.querySelectorAll('.scenario-card select')).toHaveLength(6);
  });

  it('opens the profile draft explicitly and copies exact parameters without publishing a retrospective review', () => {
    const api = { create: vi.fn().mockReturnValue(of({ id: '2' })) };
    TestBed.configureTestingModule({ imports: [DistributionProfileFormComponent], providers: [
      { provide: SalesDistributionService, useValue: api }, { provide: ShiftsScheduleService, useValue: { getCatalog: () => of([]) } }
    ] });
    const fixture = TestBed.createComponent(DistributionProfileFormComponent);
    fixture.componentRef.setInput('current', { id: '1', profile: { name: 'Perfil vigente', source: 'Excel PARAMETROS!B5:B28',
      hourlyWeights: Array(24).fill('1.123456789012'), historicalDailyGallons: {}, supportShiftCodes: ['12-7'],
      titularShare: '0.700000000000', supportShare: '0.300000000000', referenceTitularShare: '0.500000000000', referenceSupportShare: '0.500000000000' } });
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('form')).toBeNull();
    fixture.componentInstance.begin(); fixture.detectChanges();
    expect(fixture.nativeElement.querySelectorAll('.goals-hours input')).toHaveLength(24);
    expect(fixture.componentInstance.hourly[0]).toBe('1.123456789012');
    expect(fixture.componentInstance.titular).toBe('70');
    expect(fixture.componentInstance.name).toBe('Perfil vigente');
    expect(fixture.componentInstance.source).toBe('Fuente de referencia del perfil');
    expect(fixture.componentInstance.draft().source).toBe('Excel PARAMETROS!B5:B28');
    fixture.componentInstance.approved = true; fixture.componentInstance.save();
    expect(api.create).not.toHaveBeenCalled();
    expect(fixture.componentInstance.error()).toContain('vigencia');
    fixture.componentInstance.effectiveFromMonth = '2099-01';
    fixture.componentInstance.daily = Object.fromEntries(['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY'].map(day => [day, '10']));
    fixture.componentInstance.save();
    expect(api.create).toHaveBeenCalledWith(expect.objectContaining({ effectiveFromMonth: '2099-01', hourlyWeights: Array(24).fill('1.123456789012') }));
  });

  it('applies the existing action directive to closing export and incentive buttons', () => {
    const close = { date: '2026-08-01', vendorDocument: 'test', vendorName: 'Vendedor', shiftName: 'DIA', realDiscrepancy: '0', resultStatus: 'OK' };
    TestBed.configureTestingModule({ imports: [DailyRecordedClosesComponent], providers: [{ provide: SalesVendorCloseService, useValue: { getVendorClosesDocument: () => of(JSON.stringify([close])) } }] });
    const fixture = TestBed.createComponent(DailyRecordedClosesComponent);
    fixture.componentRef.setInput('date', close.date); fixture.detectChanges();
    const buttons = fixture.nativeElement.querySelectorAll('button.ab');
    expect(buttons).toHaveLength(2);
    expect(buttons[0].textContent).toContain('Ver incentivos');
    expect(buttons[1].textContent).toContain('Exportar cierres');
  });

  it('keeps configured, estimated, partially estimated and missing factor origins distinct', () => {
    expect(factorOrigin('registered revision 1: Acta')).toBe('Factor configurado');
    expect(factorOrigin('CALCULATED_FROM_QUERIED_WINDOW_HISTORY: sample')).toBe('Estimado con ventas confirmadas');
    expect(factorOrigin('CALCULATED_FROM_QUERIED_WINDOW_HISTORY: sample / PARTIAL_HISTORY')).toBe('Estimado con cobertura parcial');
    expect(factorOrigin(null)).toBe('Sin factor disponible');
  });
});
