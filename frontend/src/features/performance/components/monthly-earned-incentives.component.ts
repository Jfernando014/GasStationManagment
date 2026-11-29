import { Component, DestroyRef, effect, inject, input, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { defer, Subject, takeUntil } from 'rxjs';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { PerformanceDetailsService } from '../../../core/services/performance-details.service';
import { CertifiedIncentives } from '../../../shared/models/dtos/performance-details.dto';
import { ActionButtonDirective } from '../../../atomic-design/atoms/action-button/action-button.directive';
import { formatStatistics } from '../../../shared/helpers/sales-statistics.helpers';
import { getErrorMessage, isApiError } from '../../../shared/helpers/problem-details.helpers';
import { dataWorkbook, DataSheet } from '../../../shared/helpers/data-workbook.helpers';
import { saveBlob } from '../../../shared/helpers/file-download.helpers';

/** Certified amounts for the exact vendor document; independent month/accumulated availability. */
@Component({ selector: 'app-monthly-earned-incentives', standalone: true, imports: [FormsModule, ActionButtonDirective], styleUrl: '../pages/performance-page.component.css', template: `
  <section class="ps-card"><h3>Incentivos mensuales y acumulados</h3>
    <p class="ps-nota">Consulta por documento, según unidades registradas, reglas vigentes y cobertura de sincronización. El mes y el acumulado se certifican por separado.</p>
    <form class="performance-scope" (ngSubmit)="load()">
      <label class="ps-campo">Mes de incentivos<input type="month" class="flat-input" name="incentiveMonth" [(ngModel)]="selectedMonth" (ngModelChange)="invalidate()"></label>
      <label class="ps-campo">Documento del vendedor<input class="flat-input" name="vendorDocument" [(ngModel)]="document" (ngModelChange)="invalidate()" autocomplete="off"></label>
      <button appButton variant="secondary" size="sm" [disabled]="loading() || !document.trim()">CONSULTAR INCENTIVOS</button>
      <button type="button" appButton variant="secondary" size="sm" (click)="export()" [disabled]="!result() || exporting()">EXPORTAR INCENTIVOS (.xlsx)</button>
    </form>
    @if (!document.trim()) { <p role="status">Selecciona un vendedor o introduce su documento. El UUID no se interpreta como documento.</p> }
    @if (loading()) { <p role="status">Consultando incentivos certificados…</p> }
    @if (error()) { <p class="performance-notice" role="alert">{{ error() }}</p> }
    @if (result(); as data) {
      <p>Documento {{ data.vendorDocument }} · {{ data.month }} · observable hasta {{ data.asOf }} · COP.</p>
      <div class="performance-table-scroll"><table class="ps-tabla"><thead><tr><th>Alcance</th><th>Importe certificado (COP)</th><th>Estado / motivo</th></tr></thead><tbody>
        <tr><td>Mes {{ data.month }}</td><td>{{ data.state === 'AVAILABLE' ? format(data.monthTotal) : '—' }}</td><td>{{ data.state }} · {{ reason(data.reason) }}</td></tr>
        <tr><td>Acumulado desde {{ data.accumulatedFrom }}</td><td>{{ data.accumulatedState === 'AVAILABLE' ? format(data.accumulatedTotal) : '—' }}</td><td>{{ data.accumulatedState }} · {{ reason(data.accumulatedReason) }}</td></tr>
      </tbody></table></div>
      <p class="ps-nota">Fuente: {{ data.source }}. Un importe ausente no equivale a cero; no se deriva del ranking ni del cumplimiento.</p>
      <details><summary>Cobertura desde {{ data.accumulatedFrom }}</summary><ul>@for (day of data.coverage; track day.date) { <li>{{ day.date }} · {{ dayState(day.state) }}</li> }</ul></details>
    }
  </section>` })
export class MonthlyEarnedIncentivesComponent {
  readonly month = input.required<string>(); readonly vendorDocument = input('');
  private readonly api = inject(PerformanceDetailsService); private readonly destroyRef = inject(DestroyRef); private readonly cancel$ = new Subject<void>();
  readonly result = signal<CertifiedIncentives | null>(null); readonly loading = signal(false); readonly error = signal(''); readonly exporting = signal(false);
  readonly format = formatStatistics; selectedMonth = ''; document = '';
  constructor() { effect(() => { this.selectedMonth = this.month(); this.document = this.vendorDocument(); this.invalidate(); if (this.document.trim()) this.load(); }, { allowSignalWrites: true }); }
  invalidate(): void { this.cancel$.next(); this.result.set(null); this.error.set(''); this.loading.set(false); }
  reason(reason: string | null): string { return reason === 'INCOMPLETE_SYNC' ? 'Faltan jornadas cerradas y sincronizadas para certificar este importe.' : reason === 'UNRESOLVED_RULES' ? 'Hay unidades sin producto o regla vigente; el importe no está certificado.' : reason ?? ''; }
  dayState(state: string): string { return ({ PROCESSED: 'Confirmada', ABSENT_JOURNAL: 'Sin jornada', OPEN_JOURNAL: 'Jornada abierta', ABSENT_SYNC: 'Sin sincronización', PENDING_SYNC: 'Sincronización pendiente', INVALID_SYNC: 'Metadatos de sincronización incompletos' } as Record<string, string>)[state] ?? state; }
  load(): void {
    this.invalidate(); if (!this.document.trim()) return; this.loading.set(true);
    defer(() => this.api.incentives(this.selectedMonth, this.document.trim())).pipe(takeUntil(this.cancel$), takeUntilDestroyed(this.destroyRef)).subscribe({ next: data => { this.result.set(data); this.loading.set(false); }, error: error => { this.loading.set(false); this.error.set(isApiError(error) ? getErrorMessage(error) : error instanceof Error ? error.message : getErrorMessage(error)); } });
  }
  sheets(data: CertifiedIncentives): DataSheet[] {
    return [
      { name: 'Consulta', columns: ['Campo', 'Valor'], rows: Object.entries({ mes: data.month, documento: data.vendorDocument, observableHasta: data.asOf, unidad: data.unit, fuente: data.source, acumuladoDesde: data.accumulatedFrom }) },
      { name: 'Incentivos', columns: ['Alcance', 'Estado', 'Motivo', 'Importe certificado COP'], rows: [['Mes', data.state, data.reason, data.state === 'AVAILABLE' ? data.monthTotal : null], ['Acumulado', data.accumulatedState, data.accumulatedReason, data.accumulatedState === 'AVAILABLE' ? data.accumulatedTotal : null]] },
      { name: 'Cobertura', columns: ['Fecha', 'Estado'], rows: data.coverage.map(day => [day.date, day.state]) }
    ];
  }
  async export(): Promise<void> { const data = this.result(); if (!data || this.exporting()) return; this.exporting.set(true); try { saveBlob(await dataWorkbook(this.sheets(data)), `incentivos-${data.vendorDocument}-${data.month}.xlsx`); } catch (error) { this.error.set(error instanceof Error ? error.message : getErrorMessage(error)); } finally { this.exporting.set(false); } }
}
