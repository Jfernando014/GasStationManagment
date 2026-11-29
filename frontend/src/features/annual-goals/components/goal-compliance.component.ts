import { Component, DestroyRef, inject, signal } from '@angular/core';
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
import { dateRangeError, formatStatistics, monthRange } from '../../../shared/helpers/sales-statistics.helpers';
import { goalError as getErrorMessage } from '../goal-errors';
import { dataWorkbook, DataSheet } from '../../../shared/helpers/data-workbook.helpers';
import { saveBlob } from '../../../shared/helpers/file-download.helpers';

export function goalReason(reason: string | null): string {
  if (!reason) return '';
  return ({ INCOMPLETE_HISTORY: 'Faltan ventas confirmadas para completar el período.', NO_CONFIRMED_HISTORY: 'No hay historial confirmado.',
    NO_RECORDED_SELLER_CLOSES: 'Sin cierres registrados del vendedor.', TARGET_NOT_APPROVED_FOR_EXACT_SCOPE: 'Falta una meta aprobada para este período y turno exactos.',
    ZERO_TARGET: 'La meta es cero; el porcentaje no es calculable.', ADJUSTMENT_POLICY_REQUIRED: 'Hay ajustes negativos que requieren una política definida.',
    ATTENDANCE_SOURCE_NOT_CONNECTED: 'La fuente de asistencia no está conectada.', ATTENDANCE_INCOMPLETE: 'La asistencia está incompleta.',
    SALES_WITHOUT_VERIFIED_ATTENDANCE: 'Hay ventas sin asistencia verificada.', GLOBAL_TARGET_NOT_EQUIVALENT_TO_FILTER: 'La meta global no corresponde a los filtros individuales.',
    NO_GLOBAL_TARGET_FOR_EXACT_PERIOD: 'No hay meta global para este período exacto.', APPROVAL_SOURCE_NOT_CONNECTED: 'La fuente de aprobaciones no está conectada.',
    INCOMPLETE_OR_UNAPPROVED_TARGETS: 'Hay metas incompletas o sin aprobación.' } as Record<string, string>)[reason] ?? reason;
}

@Component({ selector: 'app-goal-compliance', standalone: true, imports: [FormsModule, ActionButtonDirective, EmptyStateComponent, AvatarComponent, PercentBarComponent], styleUrl: '../pages/annual-goals-page.component.css', template: `
  <form class="goals-period-toolbar" (ngSubmit)="consult()">
    <label class="ps-campo">Período<select name="period" [(ngModel)]="period" (ngModelChange)="invalidate()"><option value="month">Mes</option><option value="day">Día</option><option value="week">Semana · rango explícito</option></select></label>
    @if (period === 'month') { <label class="ps-campo">Mes<input class="flat-input" type="month" name="month" [(ngModel)]="month" (ngModelChange)="invalidate()"></label> }
    @else { <label class="ps-campo">Desde<input class="flat-input" type="date" name="from" [(ngModel)]="from" (ngModelChange)="invalidate()"></label>
      @if (period === 'week') { <label class="ps-campo">Hasta<input class="flat-input" type="date" name="to" [(ngModel)]="to" (ngModelChange)="invalidate()"></label> }
    }
    <label class="ps-campo">Categoría<select name="category" [(ngModel)]="category" (ngModelChange)="invalidate()"><option value="FUEL_AGGREGATE">Combustibles · galones</option><option value="BASKET">Canastilla · COP</option></select></label>
    <label class="ps-campo">Vendedor<select name="worker" [(ngModel)]="workerId" (ngModelChange)="invalidate()"><option value="">Todos</option>@for (worker of workers(); track worker.id) { <option [value]="worker.id">{{ worker.fullName }} · {{ worker.document }}</option> }</select></label>
    <label class="ps-campo">Código exacto de turno (opcional)<input class="flat-input" name="code" [(ngModel)]="workedCode" (ngModelChange)="invalidate()"></label>
    <button appButton variant="secondary" size="sm" [disabled]="loading()">CONSULTAR</button>
    <button type="button" appButton variant="secondary" size="sm" (click)="export()" [disabled]="!report() || exporting()">EXPORTAR CUMPLIMIENTO (.xlsx)</button>
  </form>
  <p class="ps-nota">Ventas confirmadas contra metas aprobadas del período y código exactos. Las proyecciones no completan metas ausentes. Selecciona las fechas de la semana sin inferir una regla de semanas parciales.</p>
  @if (directoryError()) { <p role="status">{{ directoryError() }} Se muestran identificadores de vendedor.</p> }
  @if (error()) { <p class="goals-error" role="alert">{{ error() }}</p> }
  @if (loading()) { <p role="status">Consultando ventas confirmadas…</p> }
  @if (report(); as data) {
    <p role="status">{{ data.from }} a {{ data.to }} · {{ data.unit }} · {{ data.state }}. {{ reason(data.reason) }} {{ reason(data.attendanceReason) }}</p>
    <div class="goals-preview-tiles">
      <div class="goals-tile"><span>Ventas estación</span><b>{{ format(data.global.sales) }}</b></div>
      <div class="goals-tile"><span>Meta global · revisión {{ data.global.revision ?? 'no disponible' }}</span><b>{{ format(data.global.target) }}</b></div>
      <div class="goals-tile"><span>Cumplimiento estación</span><b>{{ format(data.global.percent) }}{{ data.global.percent === null ? '' : ' %' }}</b><small>{{ reason(data.global.reason) }}</small></div>
    </div>
    <details><summary>Cobertura de ventas confirmadas</summary><ul>@for (day of data.coverage; track day.date) { <li>{{ day.date }} · {{ day.status }}</li> } @empty { <li>La fuente no devolvió cobertura.</li> }</ul></details>
    <div class="rs-tabla-wrap"><table class="ps-tabla table-cards" aria-label="Cumplimiento de metas aprobadas"><thead><tr><th>Vendedor</th><th>Ventas</th><th>Meta aprobada</th><th>Cumplimiento</th><th>Estado / procedencia</th></tr></thead><tbody>
      @for (row of data.workers; track row.workerId) { <tr><td class="tc-title"><div class="compliance-person"><app-avatar [name]="workerName(row.workerId)" [workerId]="row.workerId" />{{ workerName(row.workerId) }}</div></td><td data-label="Ventas">{{ format(row.sales) }}</td><td data-label="Meta aprobada">{{ format(row.approvedTarget) }}</td><td data-label="Cumplimiento"><div class="compliance-progress">@if (bar(row.percent); as value) { <app-percent-bar [value]="value" /> } @else if (row.percent === '0') { <app-percent-bar [value]="0" /> } {{ format(row.percent) }}{{ row.percent === null ? '' : ' %' }}</div></td><td data-label="Estado / procedencia">{{ row.state }} · {{ reason(row.reason) }}<small class="compliance-reason">{{ row.source }}</small></td></tr> }
      @empty { <tr><td colspan="5"><app-empty-state heading="Sin datos de ventas o metas aprobadas" description="Consulta la cobertura y el motivo del reporte. No se sustituyen importes ausentes por cero." /></td></tr> }
    </tbody></table></div>
  } @else if (!loading()) { <app-empty-state heading="Selecciona el período y consulta" description="El cumplimiento se obtiene de las ventas confirmadas y de las aprobaciones persistidas." /> }
` })
export class GoalComplianceComponent {
  private readonly api = inject(TargetPlanningService); private readonly directory = inject(WorkersService); private readonly destroyRef = inject(DestroyRef); private readonly cancel$ = new Subject<void>();
  readonly today = new Intl.DateTimeFormat('en-CA', { timeZone: 'America/Bogota', year: 'numeric', month: '2-digit', day: '2-digit' }).format(new Date());
  period = 'month'; month = this.today.slice(0, 7); from = this.today; to = this.today; category: SalesTargetCategory = 'FUEL_AGGREGATE'; workerId = ''; workedCode = '';
  readonly report = signal<GoalCompliance | null>(null); readonly loading = signal(false); readonly error = signal(''); readonly directoryError = signal(''); readonly workers = signal<Worker[]>([]); readonly exporting = signal(false);
  readonly format = formatStatistics; readonly reason = goalReason; readonly bar = complianceBarValue;
  private filters = { workerId: '', workedCode: '' };
  constructor() { this.directory.list().pipe(takeUntilDestroyed()).subscribe({ next: rows => this.workers.set(rows), error: error => this.directoryError.set(getErrorMessage(error)) }); this.consult(); }
  workerName(id: string): string { return this.workers().find(row => row.id === id)?.fullName ?? id; }
  invalidate(): void { this.cancel$.next(); this.report.set(null); this.error.set(''); this.loading.set(false); }
  consult(): void {
    this.invalidate(); let range: { from: string; to: string };
    try { range = this.period === 'month' ? monthRange(this.month) : { from: this.from, to: this.period === 'day' ? this.from : this.to }; } catch { this.error.set('Selecciona un mes válido.'); return; }
    const error = dateRangeError(range.from, range.to); if (error) { this.error.set(error); return; }
    this.filters = { workerId: this.workerId, workedCode: this.workedCode.trim() }; this.loading.set(true);
    this.api.compliance(range.from, range.to, this.category, this.filters.workedCode || undefined, this.workerId || undefined).pipe(takeUntil(this.cancel$), takeUntilDestroyed(this.destroyRef)).subscribe({ next: data => { this.report.set(data); this.loading.set(false); }, error: error => { this.loading.set(false); this.error.set(getErrorMessage(error)); } });
  }
  sheets(data: GoalCompliance): DataSheet[] {
    return [
      { name: 'Consulta', columns: ['Campo', 'Valor'], rows: Object.entries({ desde: data.from, hasta: data.to, unidad: data.unit, estado: data.state, motivo: data.reason, asistencia: data.attendanceReason, ...this.filters, precisión: 'Decimales exactos como texto. Vacío significa dato no certificado.' }) },
      { name: 'Estación', columns: ['Ventas', 'Meta', 'Porcentaje', 'Revisión', 'Motivo'], rows: [[data.global.sales, data.global.target, data.global.percent, data.global.revision, data.global.reason]] },
      { name: 'Cumplimiento', columns: ['ID', 'Nombre', 'Ventas', 'Meta aprobada', 'Porcentaje', 'Estado', 'Motivo', 'Procedencia'], rows: data.workers.map(row => [row.workerId, this.workerName(row.workerId), row.sales, row.approvedTarget, row.percent, row.state, row.reason, row.source]) },
      { name: 'Cobertura', columns: ['Fecha', 'Estado'], rows: data.coverage.map(row => [row.date, row.status]) }
    ];
  }
  async export(): Promise<void> { const data = this.report(); if (!data || this.exporting()) return; this.exporting.set(true); try { saveBlob(await dataWorkbook(this.sheets(data)), `cumplimiento-${data.from}-${data.to}-${data.unit}.xlsx`); } catch (error) { this.error.set(getErrorMessage(error)); } finally { this.exporting.set(false); } }
}
