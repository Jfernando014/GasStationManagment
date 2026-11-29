import { Component, DestroyRef, effect, inject, input, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { defer, Subject, takeUntil } from 'rxjs';
import { PerformanceDetailsService } from '../../../core/services/performance-details.service';
import { ScopedComplianceQuery, ScopedComplianceResponse } from '../../../shared/models/dtos/performance-details.dto';
import { ActionButtonDirective } from '../../../atomic-design/atoms/action-button/action-button.directive';
import { AvatarComponent } from '../../../atomic-design/atoms/avatar/avatar.component';
import { PercentBarComponent } from '../../../atomic-design/atoms/percent-bar/percent-bar.component';
import { EmptyStateComponent } from '../../../atomic-design/molecules/empty-state/empty-state.component';
import { complianceBarValue, performanceReason } from '../../../shared/helpers/seller-performance.helpers';
import { formatStatistics } from '../../../shared/helpers/sales-statistics.helpers';
import { getErrorMessage, isApiError } from '../../../shared/helpers/problem-details.helpers';
import { dataWorkbook, DataSheet } from '../../../shared/helpers/data-workbook.helpers';
import { saveBlob } from '../../../shared/helpers/file-download.helpers';

@Component({ selector: 'app-approved-compliance', standalone: true, imports: [ActionButtonDirective, AvatarComponent, PercentBarComponent, EmptyStateComponent],
  styleUrl: '../pages/performance-page.component.css', template: `
    <section class="ps-card"><h2>Cumplimiento individual y ranking</h2>
      <p class="ps-nota">Solo metas aprobadas del período y código exactos, sin prorrateo. El orden usa los ratios exactos del servidor; las proyecciones no completan metas ausentes.</p>
      <button type="button" appButton variant="secondary" size="sm" (click)="load()" [disabled]="loading() || !query()">RECONSULTAR</button>
      <button type="button" appButton variant="secondary" size="sm" (click)="export()" [disabled]="!report() || loading() || exporting()">EXPORTAR CUMPLIMIENTO (.xlsx)</button>
      @if (loading()) { <p role="status">Consultando metas aprobadas y ventas confirmadas…</p> }
      @if (error()) { <p class="performance-notice" role="alert">{{ error() }}</p> }
      @if (report(); as result) {
        <p role="status">{{ result.compliance.window.from }} a {{ result.compliance.window.to }} · observable hasta {{ result.asOf }} · {{ result.compliance.availability }}. {{ reason(result.compliance.reason) }}</p>
        <p class="ps-nota">Alcance aprobado: todos los roles del vendedor/turno. Código: {{ result.workedCode ?? 'Todos' }}. {{ query()?.measure === 'FUEL_GALLONS' ? 'Galones' : 'COP' }}.</p>
        @if (result.compliance.reason === 'APPROVAL_ROLE_SCOPE_MISMATCH') { <p class="performance-notice" role="status">Selecciona «Todos los roles» para consultar esta aprobación. El desglose por rol permanece disponible en escenarios; no se divide la meta aprobada.</p> }
        <div class="performance-table-scroll"><table class="ps-tabla table-cards" aria-label="Ranking de cumplimiento aprobado"><thead><tr><th>#</th><th>Vendedor</th><th>Ventas</th><th>Meta aprobada</th><th>Cumplimiento</th><th>Estado / procedencia</th></tr></thead><tbody>
          @for (seller of result.compliance.sellers; track seller.workerId; let index = $index) {
            @if (matches(seller.recordedName, seller.workerId)) {
              <tr><td data-label="Posición">{{ seller.availability === 'AVAILABLE' ? index + 1 : '—' }}</td><td class="tc-title"><app-avatar [name]="seller.recordedName" [workerId]="seller.workerId" /> {{ seller.recordedName }}</td><td data-label="Ventas">{{ format(seller.sales) }}</td><td data-label="Meta aprobada">{{ format(target(seller)) }}</td><td data-label="Cumplimiento">@if (seller.percent !== null) { <app-percent-bar [value]="bar(seller.percent)!" /> } {{ format(seller.percent) }}{{ seller.percent === null ? '' : ' %' }}</td><td data-label="Estado / procedencia">{{ seller.availability }} · {{ reason(seller.reason) }}<small class="performance-source">{{ seller.targetSource }}</small></td></tr>
            }
          }
        </tbody></table></div>
        @if (!visibleCount()) { <app-empty-state heading="Sin vendedores para mostrar" description="Revisa los filtros, la cobertura y la existencia de metas aprobadas. Los datos ausentes no equivalen a cero." /> }
        <details><summary>Cobertura de la consulta</summary><ul>@for (day of result.compliance.coverage; track day.date) { <li>{{ day.date }} · {{ day.status }}</li> } @empty { <li>La fuente no consultó cobertura para este alcance; no se infieren fechas faltantes.</li> }</ul></details>
      } @else if (!loading() && !error()) { <app-empty-state heading="Selecciona un período válido" description="Se requieren fechas para consultar las metas aprobadas." /> }
    </section>` })
export class ApprovedComplianceComponent {
  readonly query = input<ScopedComplianceQuery | null>(null); readonly search = input('');
  private readonly api = inject(PerformanceDetailsService); private readonly destroyRef = inject(DestroyRef); private readonly cancel$ = new Subject<void>();
  readonly report = signal<ScopedComplianceResponse | null>(null); readonly loading = signal(false); readonly error = signal(''); readonly exporting = signal(false);
  readonly format = formatStatistics; readonly reason = performanceReason; readonly bar = complianceBarValue;
  readonly target = (seller: import('../../../shared/models/dtos/seller-performance.dto').SellerCompliance) => seller.reason === 'TARGET_PERIOD_MISMATCH' || seller.reason === 'TARGET_MEASURE_MISMATCH' ? null : seller.target;
  constructor() { effect(() => { this.query(); this.load(); }, { allowSignalWrites: true }); }
  matches(name: string, id: string): boolean { const normalize = (value: string) => value.normalize('NFD').replace(/[\u0300-\u036f]/g, '').trim().toLocaleLowerCase('es-CO'); return normalize(`${name} ${id}`).includes(normalize(this.search())); }
  visibleCount(): number { return this.report()?.compliance.sellers.filter(row => this.matches(row.recordedName, row.workerId)).length ?? 0; }
  load(): void {
    this.cancel$.next(); this.report.set(null); this.error.set(''); const query = this.query(); this.loading.set(!!query); if (!query) return;
    defer(() => this.api.compliance(query)).pipe(takeUntil(this.cancel$), takeUntilDestroyed(this.destroyRef)).subscribe({ next: data => { this.report.set(data); this.loading.set(false); }, error: error => { this.loading.set(false); this.error.set(isApiError(error) ? getErrorMessage(error) : error instanceof Error ? error.message : getErrorMessage(error)); } });
  }
  sheets(result: ScopedComplianceResponse): DataSheet[] {
    return [
      { name: 'Consulta', columns: ['Campo', 'Valor'], rows: Object.entries({ fuente: 'Metas individuales aprobadas y ventas confirmadas', desde: result.compliance.window.from, hasta: result.compliance.window.to, medida: result.compliance.measure, vendedor: result.workerId, turno: result.workedCode, rolSolicitado: result.effectiveRole, alcanceAprobado: result.approvedRoleScope, observableHasta: result.asOf, estado: result.compliance.availability, motivo: result.compliance.reason, búsqueda: this.search() }) },
      { name: 'Cumplimiento', columns: ['Posición servidor', 'ID', 'Nombre registrado o UUID', 'Ventas', 'Meta aprobada aplicable', 'Porcentaje', 'Numerador', 'Denominador', 'Estado', 'Motivo', 'Procedencia'], rows: result.compliance.sellers.map((row, index) => ({ row, index })).filter(({ row }) => this.matches(row.recordedName, row.workerId)).map(({ row, index }) => [row.availability === 'AVAILABLE' ? index + 1 : null, row.workerId, row.recordedName, row.sales, this.target(row), row.percent, row.ratio?.numerator ?? null, row.ratio?.denominator ?? null, row.availability, row.reason, row.targetSource]) },
      { name: 'Cobertura', columns: ['Fecha', 'Estado'], rows: result.compliance.coverage.map(day => [day.date, day.status]) }
    ];
  }
  async export(): Promise<void> { const data = this.report(); if (!data || this.loading() || this.exporting()) return; this.exporting.set(true); try { saveBlob(await dataWorkbook(this.sheets(data)), `cumplimiento-aprobado-${data.compliance.window.from}-${data.compliance.window.to}.xlsx`); } catch (error) { this.error.set(error instanceof Error ? error.message : getErrorMessage(error)); } finally { this.exporting.set(false); } }
}
