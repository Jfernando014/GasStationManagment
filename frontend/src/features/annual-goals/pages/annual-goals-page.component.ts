import { Component, inject, signal, computed } from '@angular/core';
import { FormControl, ReactiveFormsModule } from '@angular/forms';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Subject, catchError, of, switchMap } from 'rxjs';
import { ActionButtonDirective } from '../../../atomic-design/atoms/action-button/action-button.directive';
import { TabsComponent, TabItem } from '../../../atomic-design/molecules/tabs/tabs.component';
import { SelectFieldComponent, SelectOption } from '../../../atomic-design/molecules/select-field/select-field.component';
import { SalesTargetsService } from '../../../core/services/sales-targets.service';
import { SalesTargetResponse } from '../../../shared/models/dtos/sales-target.dto';
import { goalError as getErrorMessage } from '../goal-errors';
import { formatDecimal } from '../../../shared/helpers/sales-target.helpers';
import { dataWorkbook } from '../../../shared/helpers/data-workbook.helpers';
import { saveBlob } from '../../../shared/helpers/file-download.helpers';
import { TargetRegistrationComponent } from '../components/target-registration.component';
import { MonthlyFuelBudgetsComponent } from '../components/monthly-fuel-budgets.component';
import { ScheduledDistributionComponent } from '../components/scheduled-distribution.component';
import { GoalComplianceComponent } from '../components/goal-compliance.component';
import { goalAmount } from '../goal-display';

const MONTHS = ['Enero', 'Febrero', 'Marzo', 'Abril', 'Mayo', 'Junio', 'Julio', 'Agosto', 'Septiembre', 'Octubre', 'Noviembre', 'Diciembre'];

@Component({ selector: 'app-annual-goals-page', standalone: true,
  imports: [ReactiveFormsModule, ActionButtonDirective, TabsComponent, SelectFieldComponent, TargetRegistrationComponent, MonthlyFuelBudgetsComponent, ScheduledDistributionComponent, GoalComplianceComponent],
  templateUrl: './annual-goals-page.component.html', styleUrl: './annual-goals-page.component.css' })
export class AnnualGoalsPageComponent {
  private readonly api = inject(SalesTargetsService); private readonly reload$ = new Subject<number>();
  readonly mutationError = signal('');
  readonly mutationSuccess = signal('');
  readonly busy = signal(false);
  setBusy(value: boolean): void {
    this.busy.set(value);
    if (value) { this.yearControl.disable({ emitEvent: false }); this.monthControl.disable({ emitEvent: false }); }
    else { this.yearControl.enable({ emitEvent: false }); this.monthControl.enable({ emitEvent: false }); }
  }
  readonly today = new Intl.DateTimeFormat('en-CA', { timeZone: 'America/Bogota', year: 'numeric', month: '2-digit', day: '2-digit' }).format(new Date());
  readonly currentYear = Number(this.today.slice(0, 4)); readonly year = signal(this.currentYear); readonly month = signal(Number(this.today.slice(5, 7)));
  readonly yearControl = new FormControl<number | null>(this.currentYear); readonly monthControl = new FormControl(this.month(), { nonNullable: true });
  readonly yearOptions: SelectOption<number>[] = Array.from({ length: 21 }, (_, i) => ({ value: this.currentYear - 10 + i, label: String(this.currentYear - 10 + i) }));
  readonly tab = signal<'cumplimiento' | 'metas'>('cumplimiento'); readonly tabs: TabItem[] = [{ id: 'cumplimiento', label: 'Cumplimiento' }, { id: 'metas', label: 'Metas' }];
  readonly targets = signal<SalesTargetResponse[]>([]); readonly loading = signal(false); readonly ready = signal(false); readonly loadError = signal(''); readonly exporting = signal(false); readonly exportError = signal('');
  readonly monthlyFuel = computed(() => this.targets().find(row => row.month === this.month() && row.category === 'FUEL_AGGREGATE') ?? null);
  readonly monthlyBasket = computed(() => this.targets().find(row => row.month === this.month() && row.category === 'BASKET') ?? null);
  readonly annualTargets = computed(() => this.targets().filter(row => row.month === null));
  readonly selectedBudgets = computed(() => [this.monthlyFuel(), this.monthlyBasket()].filter(row => row !== null));
  readonly months = MONTHS;
  readonly amount = goalAmount;
  readonly format = formatDecimal;
  constructor() {
    this.reload$.pipe(switchMap(year => this.api.list(year).pipe(catchError(error => { this.loadError.set(getErrorMessage(error)); return of(null); }))), takeUntilDestroyed()).subscribe(rows => { this.loading.set(false); this.targets.set(rows ?? []); this.ready.set(rows !== null); });
    this.yearControl.valueChanges.pipe(takeUntilDestroyed()).subscribe(year => { if (year !== null) { this.mutationError.set(''); this.mutationSuccess.set(''); this.year.set(year); this.ready.set(false); this.targets.set([]); this.retry(); } });
    this.monthControl.valueChanges.pipe(takeUntilDestroyed()).subscribe(month => { this.mutationError.set(''); this.mutationSuccess.set(''); this.month.set(Number(month)); });
    this.retry();
  }
  retry(): void { if (this.busy()) return; this.loadError.set(''); this.exportError.set(''); this.loading.set(true); this.reload$.next(this.year()); }
  configure(date: string): void {
    const year = Number(date.slice(0, 4));
    if (year !== this.year()) this.yearControl.setValue(year);
    this.monthControl.setValue(Number(date.slice(5, 7)));
    this.tab.set('metas');
  }
  async exportTargets(): Promise<void> {
    if (!this.ready() || this.exporting()) return; const year = this.year(), targets = this.targets(); this.exporting.set(true); this.exportError.set('');
    try { saveBlob(await dataWorkbook([{ name: 'Metas configuradas', columns: ['Año', 'Período', 'Categoría', 'Unidad', 'Meta', 'Venta máxima', 'Revisión', 'Creación'], rows: targets.map(row => [row.year, row.month === null ? 'Anual' : MONTHS[row.month - 1], row.category === 'BASKET' ? 'Canastilla' : 'Combustibles', row.unit === 'COP' ? 'COP' : 'Galones', row.value, row.maximumSale, row.revision ?? null, row.createdAt]) }]), 'metas-' + year + '.xlsx'); }
    catch (error) { this.exportError.set(getErrorMessage(error)); } finally { this.exporting.set(false); }
  }
}
