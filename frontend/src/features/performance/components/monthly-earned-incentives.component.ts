import { Component, DestroyRef, effect, inject, input, signal } from '@angular/core';
import { forkJoin, of, catchError, Subscription } from 'rxjs';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { IncentiveCalculationService } from '../../incentives/services/incentive-calculation.service';
import { AdditiveSalesService } from '../../incentives/services/additive-sales.service';
import { VendorIncentivesTableComponent } from '../../incentives/components/vendor-incentives-table/vendor-incentives-table.component';
import { MonthResult, PendingDay } from '../../incentives/models/incentive-calculation.model';
import { getErrorMessage } from '../../../shared/helpers/problem-details.helpers';

/** Actual monthly additive incentives, independently of performance targets and hypothetical bonuses. */
@Component({ selector: 'app-monthly-earned-incentives', standalone: true, imports: [VendorIncentivesTableComponent], template: `
  <section class="ps-card"><h3>Incentivos reales de aditivos · {{ month() }}</h3>
    <p>Liquidación mensual según ventas registradas y reglas vigentes. No equivale a ganancia por cumplir metas, premio podio ni incentivo diario.</p>
    @if (loading()) { <p role="status">Consultando incentivos…</p> }
    @if (result(); as response) {
      @if (response.outcome === 'OK') {
        @if (response.data.vendors.length) { <app-vendor-incentives-table [vendors]="response.data.vendors" [monthName]="month()" [accumulatedFrom]="response.data.accumulatedFrom" /> }
        @else { <p role="status">No hay incentivos registrados para este mes. Esto no acredita que todas las jornadas hayan sido procesadas.</p> }
        @if (unresolved()) { <p role="status">Hay {{ unresolved() }} unidades sin valorar por producto o regla faltante. No están incluidas en los totales.</p> }
      } @else { <p role="alert">{{ response.message }}</p> }
    }
    @if (pending().length) { <p role="status">{{ pending().length }} jornadas pendientes hasta este mes. Los totales pueden estar incompletos.</p> }
    @if (coverageError()) { <p role="alert">No se pudo comprobar la cobertura: {{ coverageError() }}</p> }
    <button class="jr-btn jr-btn--sec" type="button" [disabled]="loading()" (click)="load()">Actualizar incentivos</button>
  </section>` })
export class MonthlyEarnedIncentivesComponent {
  readonly month = input.required<string>();
  private readonly api = inject(IncentiveCalculationService);
  private readonly sales = inject(AdditiveSalesService);
  private readonly destroyRef = inject(DestroyRef);
  readonly result = signal<MonthResult | null>(null);
  readonly pending = signal<PendingDay[]>([]);
  readonly coverageError = signal(''); readonly loading = signal(false);
  private subscription?: Subscription;
  constructor() { effect(onCleanup => { this.load(); onCleanup(() => this.subscription?.unsubscribe()); }); }
  unresolved(): number {
    const result = this.result();
    return result?.outcome === 'OK' ? result.data.vendors.reduce((sum, vendor) => sum + vendor.unresolved.reduce((units, item) => units + item.units, 0), 0) : 0;
  }
  load() {
    this.subscription?.unsubscribe();
    const month = this.month(); this.loading.set(true); this.result.set(null); this.pending.set([]); this.coverageError.set('');
    this.subscription = forkJoin({ result: this.api.getMonth(month), pending: this.sales.listPending().pipe(catchError(error => { this.coverageError.set(getErrorMessage(error)); return of([] as PendingDay[]); })) })
      .pipe(takeUntilDestroyed(this.destroyRef)).subscribe(response => { this.result.set(response.result); this.pending.set(response.pending.filter(day => day.date.slice(0, 7) <= month)); this.loading.set(false); });
  }
}
