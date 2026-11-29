import { ActionButtonDirective } from '../../../atomic-design/atoms/action-button/action-button.directive';
import { Component, DestroyRef, computed, effect, inject, input, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Subject, catchError, forkJoin, of, takeUntil } from 'rxjs';
import { SalesDistributionService, ScheduledDistribution, StoredDistributionProfile } from '../../../core/services/sales-distribution.service';
import { WorkersService } from '../../../core/services/workers.service';
import { Worker } from '../../../shared/models/dtos/worker.dto';
import { SalesTargetResponse } from '../../../shared/models/dtos/sales-target.dto';
import { formatStatistics, participation, monthRange } from '../../../shared/helpers/sales-statistics.helpers';
import { getErrorMessage } from '../../../shared/helpers/problem-details.helpers';
import { DistributionProfileFormComponent } from './distribution-profile-form.component';
import { dataWorkbook } from '../../../shared/helpers/data-workbook.helpers';
import { saveBlob } from '../../../shared/helpers/file-download.helpers';
import { StatisticsChartComponent } from '../../statistics/components/statistics-chart.component';
import { JsonPipe } from '@angular/common';
import { PerformanceParametersComponent } from '../../performance/components/performance-parameters.component';

/** Read-only projection of explicit stored parameters and planned assignments. Does not register individual goals. */
@Component({ selector: 'app-scheduled-distribution', standalone: true, imports: [ActionButtonDirective, FormsModule, DistributionProfileFormComponent, StatisticsChartComponent, JsonPipe, PerformanceParametersComponent],
  template: `
    <app-distribution-profile-form (saved)="loadProfiles()" />
    <div class="goals-period-toolbar">
      <label class="ps-campo">Perfil de reparto registrado
        <select class="flat-select" name="distributionProfile" [ngModel]="profileId()" (ngModelChange)="selectProfile($event)">
          <option value="">Selecciona un perfil</option>
          @for (profile of profiles(); track profile.id) { <option [value]="profile.id">{{ profile.profile.name }}</option> }
        </select>
      </label>
      <button type="button" appButton variant="secondary" size="sm" (click)="consult()" [disabled]="loading() || !profileId() || (!fuel() && !basket())">CALCULAR REPARTO</button>
    </div>
    @if (selectedProfile(); as profile) { <details><summary>Consultar parámetros persistidos del perfil seleccionado</summary><pre style="white-space:pre-wrap;overflow-wrap:anywhere">{{ profile.profile | json }}</pre></details> }
    @if (error()) { <p class="goals-notice goals-error" role="alert">{{ error() }}</p> }
    @if (profilesError()) { <p class="goals-notice goals-error" role="alert">No se pudieron consultar los perfiles: {{ profilesError() }}</p><button type="button" appButton variant="secondary" size="sm" (click)="loadProfiles()">Reintentar perfiles</button> }
    @if (!profilesLoading() && !profiles().length && !profilesError()) { <p class="goals-notice" role="status">Falta configuración: no hay perfiles de reparto registrados. No se aplican porcentajes predeterminados.</p> }
    @if (!fuel() || !basket()) { <p class="ps-nota">Presupuesto mensual: {{ !fuel() ? 'falta meta de combustible. ' : '' }}{{ !basket() ? 'falta meta de canastilla.' : '' }} La meta anual no se convierte automáticamente en mensual.</p> }
    @if (loading()) { <p role="status">Calculando con asignaciones persistidas…</p> }
    @if (fuelResult() || basketResult()) {
      <p class="ps-nota">Fuente de parámetros: {{ (fuelResult() ?? basketResult())?.parameterSource }}. Asignaciones: malla persistida, fechas de la hoja mensual.</p>
      @if (uncovered()) { <p class="goals-notice" role="status">Cobertura parcial: {{ uncovered() }} horas sin asignación. Revisa la malla antes de aprobar el reparto.</p> }
    }
    <div class="rs-tabla-wrap"><table class="ps-tabla table-sticky-first table-cards" aria-label="Cálculo de metas distribuidas">
      <thead><tr><th>Vendedor</th><th class="num">% combustible</th><th class="num">Meta galones mes</th><th class="num">Meta canastilla mes (COP)</th><th>Aprobación individual mensual</th></tr></thead>
      <tbody>@for (row of rows(); track row.id) {
        <tr><td class="tc-title">{{ row.name }}</td><td class="num" data-label="Participación combustible">{{ format(row.share) }}{{ row.share === null ? '' : '%' }}</td><td class="num" data-label="Meta combustible">{{ format(row.fuel) }}</td><td class="num" data-label="Meta canastilla">{{ format(row.basket) }}</td><td>
          @if (row.fuel !== null) { <button type="button" appButton variant="ghost" size="sm" [disabled]="!!uncovered()" (click)="propose(row.id, row.fuel, 'FUEL_GALLONS')">Revisar meta de combustible</button> }
          @if (row.basket !== null) { <button type="button" appButton variant="ghost" size="sm" [disabled]="!!uncovered()" (click)="propose(row.id, row.basket, 'BASKET_COP')">Revisar meta de canastilla</button> }
        </td></tr>
      } @empty { <tr><td colspan="5">Selecciona un perfil y calcula el reparto con las metas mensuales disponibles.</td></tr> }</tbody>
      <tfoot><tr><td>Estación</td><td>—</td><td class="num">{{ format(fuelResult()?.monthlyTotal?.official ?? null) }}</td><td class="num">{{ format(basketResult()?.monthlyTotal?.official ?? null) }}</td><td></td></tr></tfoot>
    </table></div>
    <p class="ps-nota">Proyección del reparto oficial del perfil seleccionado. No acredita asistencia, no registra metas individuales automáticamente ni calcula incentivos. Revisa y aprueba cada meta mensual con su procedencia en el formulario; no se convierte en meta diaria.</p>
    @if (proposal(); as proposed) { @if (targetWindow(); as window) {
      <p class="goals-notice">Propuesta para revisión · perfil {{ profileId() }} · vendedor {{ proposed.workerId }} · {{ proposed.amount }} {{ proposed.measure === 'FUEL_GALLONS' ? 'gal' : 'COP' }} · {{ window.from }} a {{ window.to }}. Verifica la asignación y su aprobación antes de registrar.</p>
      <app-performance-parameters [from]="window.from" [to]="window.to" [measure]="proposed.measure" [proposedTarget]="proposed" />
    } }
    @if (fuelResult() || basketResult()) {
      <button type="button" appButton variant="secondary" size="sm" [disabled]="exporting()" (click)="export()">EXPORTAR REPARTO (.xlsx)</button>
      <label class="ps-campo">Gráfica de reparto<select name="distributionChartMeasure" [ngModel]="chartMeasure()" (ngModelChange)="chartMeasure.set($event)"><option value="fuel">Combustibles · galones</option><option value="basket">Canastilla · COP</option></select></label>
      <app-statistics-chart [series]="chartSeries()" kind="bars" [unit]="chartMeasure() === 'fuel' ? 'gal' : 'COP'" sourceLabel="Proyección · perfil aprobado y malla persistida" [showIndicators]="false" description="Reparto mensual por vendedor; no acredita asistencia" />
    }
  `, styleUrl: '../pages/annual-goals-page.component.css'
})
export class ScheduledDistributionComponent {
  readonly fuel = input<SalesTargetResponse | null>(null);
  readonly basket = input<SalesTargetResponse | null>(null);
  private readonly api = inject(SalesDistributionService);
  private readonly directory = inject(WorkersService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly cancel$ = new Subject<void>();
  readonly profiles = signal<StoredDistributionProfile[]>([]);
  readonly profilesLoading = signal(true);
  readonly profilesError = signal('');
  readonly profileId = signal('');
  readonly selectedProfile = computed(() => this.profiles().find(profile => profile.id === this.profileId()) ?? null);
  readonly loading = signal(false);
  readonly error = signal('');
  readonly fuelResult = signal<ScheduledDistribution | null>(null);
  readonly basketResult = signal<ScheduledDistribution | null>(null);
  readonly workers = signal<Worker[]>([]);
  readonly format = formatStatistics;
  readonly exporting = signal(false);
  readonly chartMeasure = signal<'fuel' | 'basket'>('fuel');
  readonly proposal = signal<{ workerId: string; amount: string; measure: 'FUEL_GALLONS' | 'BASKET_COP' } | null>(null);
  readonly targetWindow = computed(() => { const target = this.fuel() ?? this.basket(); return target?.month ? monthRange(`${target.year}-${String(target.month).padStart(2, '0')}`) : null; });
  readonly chartSeries = computed(() => [{ label: this.chartMeasure() === 'fuel' ? 'Meta combustible' : 'Meta canastilla', color: '#FF6B00', points: this.rows().filter(row => row[this.chartMeasure()] !== null).map(row => ({ label: row.name, value: row[this.chartMeasure()]! })) }]);
  readonly uncovered = computed(() => Math.max(this.fuelResult()?.uncoveredHours.length ?? 0, this.basketResult()?.uncoveredHours.length ?? 0));
  readonly rows = computed(() => {
    const fuel = this.fuelResult(), basket = this.basketResult();
    return [...new Set([...Object.keys(fuel?.byWorker ?? {}), ...Object.keys(basket?.byWorker ?? {})])].map(id => ({ id,
      name: this.workers().find(worker => worker.id === id)?.fullName ?? id,
      fuel: fuel?.byWorker[id]?.official ?? null, basket: basket?.byWorker[id]?.official ?? null,
      share: fuel?.byWorker[id] ? participation(fuel.byWorker[id].official, fuel.monthlyTotal.official) : null
    }));
  });
  constructor() {
    this.loadProfiles();
    effect(() => { this.fuel(); this.basket(); this.invalidate(); }, { allowSignalWrites: true });
  }
  loadProfiles(): void {
    this.profilesLoading.set(true); this.profilesError.set('');
    this.api.profiles().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({ next: rows => { this.profiles.set(rows); this.profilesLoading.set(false); }, error: error => { this.profilesError.set(getErrorMessage(error)); this.profilesLoading.set(false); } });
  }
  selectProfile(id: string): void { this.invalidate(); this.profileId.set(id); }
  async export(): Promise<void> {
    const fuel = this.fuelResult(), basket = this.basketResult();
    if ((!fuel && !basket) || this.exporting()) return;
    const rows = this.rows();
    this.exporting.set(true); this.error.set('');
    try {
      const blob = await dataWorkbook([
        { name: 'Consulta', columns: ['Campo', 'Valor'], rows: [['Perfil', (fuel ?? basket)!.profileId], ['Fuente parámetros', (fuel ?? basket)!.parameterSource], ['Asignaciones', (fuel ?? basket)!.assignmentSource],
          ['Meta combustible', fuel?.targetId ?? null], ['Meta canastilla', basket?.targetId ?? null], ['Período', `${(this.fuel() ?? this.basket())!.year}-${(this.fuel() ?? this.basket())!.month}`], ['Alcance', 'Proyección mensual. No acredita asistencia ni registra metas individuales. Decimales exactos como texto.']] },
        { name: 'Reparto', columns: ['ID', 'Vendedor', 'Combustible oficial gal', 'Combustible referencia gal', 'Participación combustible %', 'Canastilla oficial COP', 'Canastilla referencia COP'], rows: rows.map(row => [row.id, row.name, row.fuel, fuel?.byWorker[row.id]?.reference ?? null, row.share, row.basket, basket?.byWorker[row.id]?.reference ?? null]) },
        { name: 'Cobertura pendiente', columns: ['Categoría', 'Fecha', 'Hora'], rows: [...(fuel?.uncoveredHours ?? []).map(row => ['Combustible', row.date, row.hour]), ...(basket?.uncoveredHours ?? []).map(row => ['Canastilla', row.date, row.hour])] }
      ]);
      saveBlob(blob, `reparto-${(fuel ?? basket)!.targetId}-${(fuel ?? basket)!.profileId}.xlsx`);
    } catch (error) { this.error.set(getErrorMessage(error)); } finally { this.exporting.set(false); }
  }
  private invalidate(): void { this.cancel$.next(); this.fuelResult.set(null); this.basketResult.set(null); this.proposal.set(null); this.loading.set(false); this.error.set(''); }
  propose(workerId: string, amount: string, measure: 'FUEL_GALLONS' | 'BASKET_COP'): void {
    const result = measure === 'FUEL_GALLONS' ? this.fuelResult() : this.basketResult();
    if (!this.uncovered() && result?.byWorker[workerId]?.official === amount) this.proposal.set({ workerId, amount, measure });
  }
  consult(): void {
    this.invalidate();
    const profile = this.profileId(), fuel = this.fuel(), basket = this.basket();
    if (!profile || (!fuel && !basket)) return;
    this.loading.set(true);
    forkJoin({ fuel: fuel ? this.api.scheduled(fuel.id, profile) : of(null), basket: basket ? this.api.scheduled(basket.id, profile) : of(null),
      workers: this.directory.list().pipe(catchError(() => of([] as Worker[])))
    }).pipe(takeUntil(this.cancel$), takeUntilDestroyed(this.destroyRef)).subscribe({
      next: result => { this.fuelResult.set(result.fuel); this.basketResult.set(result.basket); this.workers.set(result.workers); this.loading.set(false); },
      error: error => {
        const message = getErrorMessage(error);
        this.error.set(message.includes('Shift role does not match worker role') ? 'La malla contiene un turno incompatible con el rol del vendedor. Revisa la asignación: ' + message :
          message.includes('NO_PERSISTED_ASSIGNMENTS') ? 'No hay asignaciones de turnos guardadas para este mes.' : message);
        this.loading.set(false);
      }
    });
  }
}
