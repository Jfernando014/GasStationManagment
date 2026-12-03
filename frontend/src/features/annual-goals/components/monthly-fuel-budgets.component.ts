import { Component, DestroyRef, computed, effect, inject, input, output, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Subject, takeUntil } from 'rxjs';
import { ActionButtonDirective } from '../../../atomic-design/atoms/action-button/action-button.directive';
import { Fuel, FuelBudget, FuelBudgetStatus, TargetPlanningService } from '../../../core/services/target-planning.service';
import { decimalText } from '../../../shared/helpers/sales-target.helpers';
import { formatStatistics } from '../../../shared/helpers/sales-statistics.helpers';
import { goalError as getErrorMessage } from '../goal-errors';
import { dataWorkbook } from '../../../shared/helpers/data-workbook.helpers';
import { saveBlob } from '../../../shared/helpers/file-download.helpers';
import { goalAmount } from '../goal-display';
import { customerSource, customerDate } from '../../customer-display';

@Component({ selector: 'app-monthly-fuel-budgets', standalone: true, imports: [FormsModule, ActionButtonDirective], styleUrl: '../pages/annual-goals-page.component.css', template: `
  <details class="jr-plegable"><summary>Presupuestos por combustible</summary>
    @if (loading()) { <p role="status">Consultando presupuestos…</p> }
    @if (status(); as data) {
      <p class="goals-notice" role="status">{{ statusText(data.state) }} · Total por combustible {{ amountLabel(data.completeFuelTotal) }} · Meta mensual {{ amountLabel(data.configuredAggregate) }}</p>
      <form class="goals-form" (ngSubmit)="save()">
        <div class="goals-period-toolbar">
        <label class="ps-campo">Combustible<select class="flat-select" name="fuel" [ngModel]="fuel()" (ngModelChange)="fuel.set($event)" [disabled]="saving()">@for (item of fuels; track item) { <option [value]="item">{{ fuelLabel[item] }}</option> }</select></label>
        <label class="ps-campo">Galones<input class="flat-input" name="amount" [(ngModel)]="amount" (ngModelChange)="approved = false" inputmode="decimal" [disabled]="saving()"></label>
        <label class="ps-campo">Procedencia / motivo<input class="flat-input" name="source" [(ngModel)]="source" (ngModelChange)="approved = false" maxlength="500" [disabled]="saving()"></label>
        </div>
        <label><input type="checkbox" name="approved" [(ngModel)]="approved" [disabled]="saving()"> Confirmo el presupuesto {{ current() ? '· revisión vigente ' + current()!.revision : 'inicial' }}</label>
        <div class="goals-actions"><button appButton variant="primary" size="sm" [disabled]="saving() || blocked() || !approved || !valid()">{{ current() ? 'Guardar revisión' : 'Registrar presupuesto' }}</button></div>
      </form>
      <div class="goals-actions">
        <button type="button" appButton variant="secondary" size="sm" (click)="history()" [disabled]="saving()">Historial de {{ fuelLabel[fuel()] }}</button>
        <button type="button" appButton variant="secondary" size="sm" (click)="export()" [disabled]="exporting()">Exportar presupuestos (.xlsx)</button>
      </div>
      @if (historyLoaded()) { <div class="rs-tabla-wrap"><table class="ps-tabla"><thead><tr><th>Revisión</th><th>Galones</th><th>Fuente</th><th>Autor / fecha</th></tr></thead><tbody>@for (row of revisions(); track row.id) { <tr><td>{{ row.revision }}</td><td>{{ format(row.amount) }}</td><td>{{ sourceLabel(row.source) }}</td><td>{{ row.actor }} · {{ dateLabel(row.createdAt) }}</td></tr> } @empty { <tr><td colspan="4">Sin presupuesto registrado para este combustible.</td></tr> }</tbody></table></div> }
    }
    @if (error()) { <p class="goals-error" role="alert">{{ error() }}</p><button type="button" appButton variant="ghost" size="sm" (click)="load()" [disabled]="saving()">RECONSULTAR PRESUPUESTOS</button> }
    @if (success()) { <p role="status">{{ success() }}</p> }
  </details>` })
export class MonthlyFuelBudgetsComponent {
  readonly year = input.required<number>(); readonly month = input.required<number>();
  readonly blocked = input(false); readonly busyChange = output<boolean>();
  private readonly api = inject(TargetPlanningService); private readonly destroyRef = inject(DestroyRef); private readonly cancel$ = new Subject<void>();
  readonly fuels: Fuel[] = ['MOTOR', 'DIESEL', 'EXTRA', 'MAX_PRO']; readonly fuel = signal<Fuel>('MOTOR');
  readonly fuelLabel: Record<Fuel, string> = { MOTOR: 'Corriente', DIESEL: 'Diésel', EXTRA: 'Extra', MAX_PRO: 'Max Pro' };
  readonly amountLabel = goalAmount;
  readonly sourceLabel = customerSource;
  readonly dateLabel = customerDate;
  readonly status = signal<FuelBudgetStatus | null>(null); readonly loading = signal(false); readonly saving = signal(false);
  readonly exporting = signal(false);
  readonly error = signal(''); readonly success = signal(''); readonly revisions = signal<FuelBudget[]>([]); readonly historyLoaded = signal(false);
  readonly current = computed(() => this.status()?.targets.find(row => row.fuelType === this.fuel()) ?? null);
  readonly format = formatStatistics;
  amount = ''; source = ''; approved = false;
  constructor() {
    effect(() => { this.year(); this.month(); this.load(); }, { allowSignalWrites: true });
    effect(() => { const row = this.current(); this.fuel(); this.amount = row?.amount ?? ''; this.source = ''; this.approved = false; this.revisions.set([]); this.historyLoaded.set(false); }, { allowSignalWrites: true });
  }
  statusText(state: string): string { return ({ CONSISTENT: 'Presupuestos consistentes', INCOMPLETE_FUEL_TARGETS: 'Faltan presupuestos por combustible', AGGREGATE_TARGET_NOT_CONFIGURED: 'Falta configurar la meta mensual', AGGREGATE_MISMATCH: 'El total por combustible difiere de la meta mensual' } as Record<string, string>)[state] ?? 'Presupuestos pendientes de consulta'; }
  valid(): boolean { return decimalText(this.amount) !== null && !!this.source.trim() && this.source.length <= 500; }
  async export(): Promise<void> {
    const status = this.status(); if (!status || this.exporting()) return;
    const year = this.year(), month = this.month(); this.exporting.set(true);
    try { saveBlob(await dataWorkbook([
      { name: 'Consulta', columns: ['Campo', 'Valor'], rows: [['Año', year], ['Mes', month], ['Estado', this.statusText(status.state)], ['Unidad', 'Galones'], ['Total por combustible', status.completeFuelTotal], ['Meta mensual', status.configuredAggregate]] },
      { name: 'Presupuestos', columns: ['Combustible', 'Galones', 'Revisión', 'Fuente', 'Autor', 'Creación'], rows: status.targets.map(row => [this.fuelLabel[row.fuelType], row.amount, row.revision, customerSource(row.source), row.actor, customerDate(row.createdAt)]) }
    ]), `presupuestos-${year}-${month}.xlsx`); } catch (error) { this.error.set(getErrorMessage(error)); } finally { this.exporting.set(false); }
  }
  load(): void {
    this.cancel$.next(); this.status.set(null); this.loading.set(true); this.error.set(''); this.approved = false;
    this.api.fuelStatus(this.year(), this.month()).pipe(takeUntil(this.cancel$), takeUntilDestroyed(this.destroyRef)).subscribe({ next: status => { this.status.set(status); this.loading.set(false); }, error: error => { this.loading.set(false); this.error.set(getErrorMessage(error)); } });
  }
  history(): void {
    const fuel = this.fuel(); this.historyLoaded.set(false);
    this.api.fuelHistory(this.year(), this.month(), fuel).pipe(takeUntil(this.cancel$), takeUntilDestroyed(this.destroyRef)).subscribe({ next: rows => { if (fuel === this.fuel()) { this.revisions.set(rows); this.historyLoaded.set(true); } }, error: error => this.error.set(getErrorMessage(error)) });
  }
  save(): void {
    if (!this.status() || !this.valid() || !this.approved || this.saving() || this.blocked()) return;
    this.saving.set(true); this.busyChange.emit(true); this.error.set(''); this.success.set('');
    this.api.saveFuel(this.year(), this.month(), this.fuel(), this.amount, this.source, this.current()?.revision).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => { this.saving.set(false); this.busyChange.emit(false); this.approved = false; this.success.set('Presupuesto persistido.'); this.load(); },
      error: error => { this.saving.set(false); this.busyChange.emit(false); this.approved = false; this.load(); this.error.set(getErrorMessage(error) + ' Reconsulta la revisión vigente antes de volver a guardar.'); }
    });
  }
}
