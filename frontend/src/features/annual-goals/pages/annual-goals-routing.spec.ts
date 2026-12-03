import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { of } from 'rxjs';
import { routes } from '../../../app/app.routes';
import { AuthService } from '../../../core/services/auth.service';
import { InventoryAlertsService } from '../../../core/services/inventory-alerts.service';
import { SalesTargetsService } from '../../../core/services/sales-targets.service';
import { SalesDistributionService } from '../../../core/services/sales-distribution.service';
import { TargetPlanningService } from '../../../core/services/target-planning.service';
import { WorkersService } from '../../../core/services/workers.service';
import { emptyGoalCompliance } from '../testing/goal-fixtures';

describe('C-14 dashboard route', () => {
  it('uses the existing protected layout and marks the new navigation link active', async () => {
    TestBed.configureTestingModule({ providers: [provideRouter(routes),
      { provide: AuthService, useValue: { hasToken: () => true, logout: () => undefined } },
      { provide: InventoryAlertsService, useValue: { pending$: of(0), refreshPending: () => undefined } },
      { provide: SalesTargetsService, useValue: { list: () => of([]) } },
      { provide: WorkersService, useValue: { list: () => of([]) } },
      { provide: SalesDistributionService, useValue: { profiles: () => of([]) } },
      { provide: TargetPlanningService, useValue: {
        compliance: (from: string, to: string) => of(emptyGoalCompliance(from, to)),
        fuelStatus: () => of({ state: 'INCOMPLETE_FUEL_TARGETS', targets: [] })
      } }
    ] });
    const harness = await RouterTestingHarness.create('/resultados/metas');
    await harness.fixture.whenStable();
    harness.detectChanges();
    const layout = harness.routeNativeElement;
    expect(layout?.querySelectorAll('.app-floating-sidebar').length).toBe(1);
    expect(layout?.querySelectorAll('.app-floating-header').length).toBe(1);
    expect(layout?.querySelector('a[href="/resultados/metas"]')?.getAttribute('aria-current')).toBe('page');
    expect(layout?.querySelector('.trail-active')?.textContent).toContain('Resultados / Metas y cumplimiento');
    expect(layout?.querySelector('app-annual-goals-page h1')?.textContent).toBe('Metas y cumplimiento');
  });

  it('redirects unauthenticated access to login through the existing guard', async () => {
    TestBed.configureTestingModule({ providers: [provideRouter(routes),
      { provide: AuthService, useValue: { hasToken: () => false } }
    ] });
    const harness = await RouterTestingHarness.create('/resultados/metas');
    expect(harness.routeNativeElement?.querySelector('#view-login')).not.toBeNull();
    expect(harness.routeNativeElement?.querySelector('app-annual-goals-page')).toBeNull();
  });
});
