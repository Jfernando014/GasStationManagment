import { Component, DestroyRef, inject, output, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Subject, takeUntil } from 'rxjs';
import { ActionButtonDirective } from '../../../atomic-design/atoms/action-button/action-button.directive';
import { EmptyStateComponent } from '../../../atomic-design/molecules/empty-state/empty-state.component';
import { AvatarComponent } from '../../../atomic-design/atoms/avatar/avatar.component';
import { PercentBarComponent } from '../../../atomic-design/atoms/percent-bar/percent-bar.component';
import { complianceBarValue } from '../../../shared/helpers/seller-performance.helpers';
import { GoalCompliance, TargetPlanningService } from '../../../core/services/target-planning.service';
import { WorkersService } from '../../../core/services/workers.service';
import { Worker } from '../../../shared/models/dtos/worker.dto';
import { SalesTargetCategory } from '../../../shared/models/dtos/sales-target.dto';
import { dateRangeError, monthRange } from '../../../shared/helpers/sales-statistics.helpers';
import { goalError as getErrorMessage } from '../goal-errors';
import { dataWorkbook, DataSheet } from '../../../shared/helpers/data-workbook.helpers';
import { saveBlob } from '../../../shared/helpers/file-download.helpers';

import { RouterLink } from '@angular/router';
import { goalAmount, goalDate, goalPercent, nextGoalDate } from '../goal-display';

export function goalReason(reason: string | null): string {
  if (!reason) return '';
  return ({ INCOMPLETE_HISTORY: 'Faltan ventas confirmadas para completar el período.', NO_CONFIRMED_HISTORY: 'No hay historial confirmado.',
    TARGET_NOT_CONFIGURED_FOR_SCOPE: 'Falta una meta individual aplicable al período.',
    MONTHLY_TARGET_MISSING: 'Falta la meta mensual de esta categoría.',
    DISTRIBUTION_PROFILE_MISSING: 'Falta configurar las ponderaciones del reparto.',
    MONTHLY_SCHEDULE_MISSING: 'Falta la malla de turnos del mes.',
    MONTHLY_SCHEDULE_INCOMPLETE: 'Faltan fechas en la malla de turnos.',
    NO_ASSIGNMENTS_FOR_EXACT_SCOPE: 'La malla carece de asignaciones de venta para estas fechas.',
    DISTRIBUTION_UNAVAILABLE: 'Revisa los parámetros y turnos del reparto.',
    INCOMPLETE_OR_MISSING_TARGETS: 'Hay indicadores pendientes: revisa los cierres confirmados y las metas de cada vendedor.',
    NO_RECORDED_SELLER_CLOSES: 'Sin cierres registrados del vendedor.', TARGET_NOT_APPROVED_FOR_EXACT_SCOPE: 'Falta una meta aplicable al período.',
    ZERO_TARGET: 'La meta es cero; el porcentaje no es calculable.', ADJUSTMENT_POLICY_REQUIRED: 'Hay ajustes de venta pendientes de revisión.',
    ATTENDANCE_SOURCE_NOT_CONNECTED: 'La fuente de asistencia no está conectada.', ATTENDANCE_INCOMPLETE: 'La asistencia está incompleta.',
    SALES_WITHOUT_VERIFIED_ATTENDANCE: 'Hay ventas sin asistencia verificada.', GLOBAL_TARGET_NOT_EQUIVALENT_TO_FILTER: 'La meta global no corresponde a los filtros individuales.',
    NO_GLOBAL_TARGET_FOR_EXACT_PERIOD: 'No hay meta global para este período exacto.', APPROVAL_SOURCE_NOT_CONNECTED: 'La fuente de aprobaciones no está conectada.',
    INCOMPLETE_OR_UNAPPROVED_TARGETS: 'Faltan metas aplicables.' } as Record<string, string>)[reason] ?? 'Información pendiente de verificar.';
}

@Component({
  selector: 'app-goal-compliance',
  standalone: true,
  imports: [FormsModule, ActionButtonDirective, EmptyStateComponent, AvatarComponent, PercentBarComponent, RouterLink],
  styleUrl: '../pages/annual-goals-page.component.css',
  templateUrl: './goal-compliance.component.html'
})
export class GoalComplianceComponent {
  private readonly api = inject(TargetPlanningService); private readonly directory = inject(WorkersService); private readonly destroyRef = inject(DestroyRef); private readonly cancel$ = new Subject<void>();
  readonly today = new Intl.DateTimeFormat('en-CA', { timeZone: 'America/Bogota', year: 'numeric', month: '2-digit', day: '2-digit' }).format(new Date());
  period = 'month'; month = this.today.slice(0, 7); year = this.today.slice(0, 4); from = this.today; to = this.today; category: SalesTargetCategory = 'FUEL_AGGREGATE'; workerId = '';
  readonly report = signal<GoalCompliance | null>(null); readonly loading = signal(false); readonly error = signal(''); readonly directoryError = signal(''); readonly workers = signal<Worker[]>([]); readonly exporting = signal(false);
  readonly configure = output<string>();
  readonly amount = goalAmount;
  readonly percent = goalPercent;
  readonly date = goalDate;
  readonly reason = goalReason;
  readonly bar = complianceBarValue;
  readonly periods = [{ value: 'day', label: 'Día' }, { value: 'week', label: 'Semana' }, { value: 'month', label: 'Mes' }, { value: 'year', label: 'Año' }];
  readonly coverageLabel = (status: string): string => status === 'PENDING' ? 'Procesamiento pendiente' : 'Sin cierre confirmado';
  confirmed(status: string): boolean { return status === 'PROCESSED' || status === 'PROCESSED_EMPTY'; }
  gaps(coverage: GoalCompliance['coverage']): { from: string; to: string; status: string }[] {
    const groups: { from: string; to: string; status: string }[] = [];
    for (const day of [...coverage].sort((a, b) => a.date.localeCompare(b.date))) {
      if (this.confirmed(day.status)) continue;
      const status = this.coverageLabel(day.status);
      const last = groups.at(-1);
      if (last && last.status === status && nextGoalDate(last.to) === day.date) last.to = day.date;
      else groups.push({ from: day.date, to: day.date, status });
    }
    return groups;
  }
  selectPeriod(period: string): void {
    this.period = period;
    this.invalidate();
    if (period !== 'week') this.consult();
  }
  datesConfirmed(data: GoalCompliance): number {
    return data.coverage.filter(day => this.confirmed(day.status)).length;
  }
  visibleRows(data: GoalCompliance): GoalCompliance['workers'] {
    return this.workerId ? data.workers.filter(row => row.workerId === this.workerId) : data.workers;
  }

  constructor() { this.directory.list().pipe(takeUntilDestroyed()).subscribe({ next: rows => this.workers.set(rows), error: error => this.directoryError.set(getErrorMessage(error)) }); this.consult(); }
  workerName(id: string): string { return this.workers().find(row => row.id === id)?.fullName ?? 'Vendedor sin nombre en el catálogo'; }
  invalidate(): void { this.cancel$.next(); this.report.set(null); this.error.set(''); this.loading.set(false); }
  consult(): void {
    this.invalidate(); let range: { from: string; to: string };
    try {
      if (this.period === 'year') range = { from: `${this.year}-01-01`, to: `${this.year}-12-31` };
      else if (this.period === 'month') range = monthRange(this.month);
      else range = { from: this.from, to: this.period === 'day' ? this.from : this.to };
    } catch { this.error.set('Selecciona un mes válido.'); return; }
    const error = dateRangeError(range.from, range.to); if (error) { this.error.set(error); return; }
    this.loading.set(true);
    this.api.compliance(range.from, range.to, this.category, undefined, undefined).pipe(takeUntil(this.cancel$), takeUntilDestroyed(this.destroyRef)).subscribe({ next: data => { this.report.set(data); this.loading.set(false); }, error: error => { this.loading.set(false); this.error.set(getErrorMessage(error)); } });
  }
  sheets(data: GoalCompliance): DataSheet[] {
    return [
      { name: 'Consulta', columns: ['Campo', 'Valor'], rows: Object.entries({ desde: data.from, hasta: data.to, unidad: data.unit === 'COP' ? 'COP' : 'Galones', observación: goalReason(data.reason), vendedor: this.workerId ? this.workerName(this.workerId) : 'Todos' }) },
      { name: 'Estación', columns: ['Ventas', 'Meta', 'Porcentaje', 'Revisión', 'Motivo'], rows: [[data.global.sales, data.global.target, data.global.percent, data.global.revision, goalReason(data.global.reason)]] },
      { name: 'Cumplimiento', columns: ['Vendedor', 'Ventas', 'Meta aplicable', 'Porcentaje', 'Observación'], rows: this.visibleRows(data).map(row => [this.workerName(row.workerId), row.sales, row.approvedTarget, row.percent, goalReason(row.reason)]) },
      { name: 'Cobertura', columns: ['Fecha', 'Estado'], rows: data.coverage.map(row => [row.date, this.confirmed(row.status) ? 'Confirmada' : this.coverageLabel(row.status)]) }
    ];
  }
  async export(): Promise<void> { const data = this.report(); if (!data || this.exporting()) return; this.exporting.set(true); try { saveBlob(await dataWorkbook(this.sheets(data)), `cumplimiento-${data.from}-${data.to}-${data.unit === 'COP' ? 'canastilla' : 'combustibles'}.xlsx`); } catch (error) { this.error.set(getErrorMessage(error)); } finally { this.exporting.set(false); } }
}
