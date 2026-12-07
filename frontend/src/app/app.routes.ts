import { Routes } from '@angular/router';
import { LoginPageComponent } from '../atomic-design/pages/login/login.component';
import { DashboardLayoutComponent } from '../atomic-design/templates/dashboard-layout/dashboard-layout.component';
import { authGuard } from '../core/guards/auth.guard';
import { unsavedStepChangesGuard } from '../core/guards/unsaved-step-changes.guard';

export const routes: Routes = [
  { path: 'login', component: LoginPageComponent },
  {
    path: '',
    component: DashboardLayoutComponent,
    canActivate: [authGuard],
    children: [
      {
        path: 'jornada',
        loadComponent: () => import('../atomic-design/pages/journal/journal-page.component').then(m => m.JournalPageComponent),
        children: [
          {
            path: 'personal',
            canDeactivate: [unsavedStepChangesGuard],
            loadComponent: () => import('../features/shifts/pages/day-staff-page/day-staff-page.component').then(m => m.DayStaffPageComponent)
          },
          {
            path: 'vendedores',
            canDeactivate: [unsavedStepChangesGuard],
            loadComponent: () => import('../features/sales/pages/vendor-close-step2/vendor-close-step2.component')
              .then(m => m.VendorCloseStep2Component)
          },
          {
            path: 'electronicos',
            canDeactivate: [unsavedStepChangesGuard],
            loadComponent: () => import('../features/sales/pages/electronic-payments-step3/electronic-payments-step3.component')
              .then(m => m.ElectronicPaymentsStep3Component)
          },
          {
            path: 'caja',
            canDeactivate: [unsavedStepChangesGuard],
            loadComponent: () => import('../features/sales/pages/cash-balance-step4/cash-balance-step4.component')
              .then(m => m.CashBalanceStep4Component)
          },
          {
            path: 'inventario',
            canDeactivate: [unsavedStepChangesGuard],
            loadComponent: () => import('../features/inventory/pages/journal-step5/journal-step5.component')
              .then(m => m.JournalStep5Component)
          },
          {
            path: 'cierre',
            canDeactivate: [unsavedStepChangesGuard],
            loadComponent: () => import('../features/sales/pages/journal-closing-step6/journal-closing-step6.component')
              .then(m => m.JournalClosingStep6Component)
          },
          {
            path: 'cerrada',
            loadComponent: () => import('../features/sales/pages/journal-closed-page/journal-closed-page.component')
              .then(m => m.JournalClosedPageComponent)
          },
          {
            path: '',
            pathMatch: 'full',
            loadComponent: () => import('../atomic-design/pages/journal/journal-entry-redirect.component')
              .then(m => m.JournalEntryRedirectComponent)
          }
        ]
      },
      {
        path: 'historial',
        loadComponent: () => import('../features/sales/pages/journal-history-page/journal-history-page.component')
          .then(m => m.JournalHistoryPageComponent)
      },
      {
        path: 'personal/vendedores',
        loadComponent: () => import('../features/workers/pages/workers-page/workers-page.component').then(m => m.WorkersPageComponent)
      },
      {
        path: 'personal/vendedores/:workerId',
        loadComponent: () => import('../features/workers/pages/worker-profile-page/worker-profile-page.component')
          .then(m => m.WorkerProfilePageComponent)
      },
      {
        path: 'personal/turnos',
        loadComponent: () => import('../features/shifts/pages/shifts-schedule-page/shifts-schedule-page.component').then(m => m.ShiftsSchedulePageComponent)
      },
      {
        path: 'personal/horas-extra',
        loadComponent: () => import('../features/overtime/pages/overtime-summary-page/overtime-summary-page.component')
          .then(m => m.OvertimeSummaryPageComponent)
      },
      {
        path: 'personal/horas-extra/trabajador/:workerId',
        loadComponent: () => import('../features/overtime/pages/overtime-sheet-page/overtime-sheet-page.component')
          .then(m => m.OvertimeSheetPageComponent)
      },
      {
        path: 'personal/horas-extra/dia/:date',
        loadComponent: () => import('../features/overtime/pages/overtime-day-page/overtime-day-page.component')
          .then(m => m.OvertimeDayPageComponent)
      },
      {
        path: 'resultados/metas',
        loadComponent: () => import('../features/annual-goals/pages/annual-goals-page.component').then(m => m.AnnualGoalsPageComponent)
      },
      {
        path: 'resultados/ganancia',
        loadComponent: () => import('../features/fuel-profit/pages/profit-page/profit-page.component')
          .then(m => m.ProfitPageComponent)
      },
      {
        path: 'resultados/variacion',
        loadComponent: () => import('../features/variation/pages/variation-page/variation-page.component')
          .then(m => m.VariationPageComponent)
      },
      {
        path: 'resultados/rendimiento',
        loadComponent: () => import('../features/performance/pages/performance-page.component').then(m => m.PerformancePageComponent)
      },
      {
        path: 'resultados/estadisticas',
        loadComponent: () => import('../features/statistics/pages/statistics-page.component').then(m => m.StatisticsPageComponent)
      },
      {
        path: 'resultados/conciliaciones',
        loadComponent: () => import('../features/sales/pages/monthly-reconciliation/monthly-reconciliation-page.component')
          .then(m => m.MonthlyReconciliationPageComponent)
      },
      {
        path: 'resultados/incentivos',
        loadComponent: () => import('../features/incentives/pages/incentives-page/incentives-page.component')
          .then(m => m.IncentivesPageComponent),
        children: [
          {
            path: 'aditivos',
            loadComponent: () => import('../features/incentives/pages/additives-tab/additives-tab.component')
              .then(m => m.AdditivesTabComponent)
          },
          {
            path: 'calculo',
            loadComponent: () => import('../features/incentives/pages/calculation-tab/calculation-tab.component')
              .then(m => m.CalculationTabComponent)
          },
          { path: '', pathMatch: 'full', redirectTo: 'aditivos' }
        ]
      },
      {
        path: 'configuracion/tanques',
        loadComponent: () => import('../features/inventory/pages/tanks-page/tanks-page.component').then(m => m.TanksPageComponent)
      },
      {
        path: 'configuracion/umbrales',
        loadComponent: () => import('../features/inventory/pages/autonomy-thresholds-page/autonomy-thresholds-page.component')
          .then(m => m.AutonomyThresholdsPageComponent)
      },
      {
        path: 'configuracion/aforo',
        loadComponent: () => import('../features/inventory/pages/gauge-tables-page/gauge-tables-page.component')
          .then(m => m.GaugeTablesPageComponent)
      },
      {
        path: 'configuracion/productos',
        loadComponent: () => import('../features/configuration/pages/products-page/products-page.component').then(m => m.ProductsPageComponent)
      },
      {
        path: 'configuracion/precios-combustible',
        loadComponent: () => import('../features/configuration/pages/fuel-prices-page/fuel-prices-page.component')
          .then(m => m.FuelPricesPageComponent)
      },
      {
        path: 'configuracion/recepciones',
        loadComponent: () => import('../features/configuration/pages/receptions-page/receptions-page.component').then(m => m.ReceptionsPageComponent)
      },
      {
        path: 'configuracion/inspecciones',
        loadComponent: () => import('../features/configuration/pages/inspections-page/inspections-page.component').then(m => m.InspectionsPageComponent)
      },
      {
        path: 'configuracion/parametros',
        loadComponent: () => import('../features/configuration/pages/parameters-page/parameters-page.component')
          .then(m => m.ParametersPageComponent),
        children: [
          {
            path: 'horas-extra',
            loadComponent: () => import('../features/overtime/pages/overtime-parameters-tab/overtime-parameters-tab.component')
              .then(m => m.OvertimeParametersTabComponent)
          },
          {
            path: 'comision-tarjeta',
            loadComponent: () => import('../features/configuration/pages/commission-tab/commission-tab.component')
              .then(m => m.CommissionTabComponent)
          },
          {
            path: 'colores',
            loadComponent: () => import('../features/configuration/pages/colors-tab/colors-tab.component')
              .then(m => m.ColorsTabComponent)
          },
          { path: '', pathMatch: 'full', redirectTo: 'horas-extra' }
        ]
      },
      {
        path: 'configuracion/backup',
        loadComponent: () => import('../features/configuration/pages/backup-page/backup-page.component').then(m => m.BackupPageComponent)
      },
      {
        path: 'configuracion/migracion-historica',
        loadComponent: () => import('../features/configuration/pages/historical-migration-page/historical-migration-page.component')
          .then(m => m.HistoricalMigrationPageComponent)
      },
      {
        path: 'gastos',
        loadComponent: () => import('../features/expenses/pages/administrative-expenses-page/administrative-expenses-page.component')
          .then(m => m.AdministrativeExpensesPageComponent)
      },
      {
        path: 'alertas',
        loadComponent: () => import('../features/inventory/pages/inventory-alerts-page/inventory-alerts-page.component')
          .then(m => m.InventoryAlertsPageComponent)
      },
      {
        path: '',
        loadComponent: () => import('../atomic-design/pages/home/home-page.component').then(m => m.HomePageComponent)
      }
    ]
  },
  { path: '**', redirectTo: '' }
];
