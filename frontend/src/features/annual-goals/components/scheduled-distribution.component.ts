import { Component, DestroyRef, computed, effect, inject, input, output, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { JsonPipe } from '@angular/common';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Subject, takeUntil } from 'rxjs';
import { ActionButtonDirective } from '../../../atomic-design/atoms/action-button/action-button.directive';
import { SalesDistributionService, StoredDistributionProfile } from '../../../core/services/sales-distribution.service';
import { ApprovedTargets, TargetPlanningService, TargetProjection } from '../../../core/services/target-planning.service';
import { WorkersService } from '../../../core/services/workers.service';
import { Worker } from '../../../shared/models/dtos/worker.dto';
import { SalesTargetResponse } from '../../../shared/models/dtos/sales-target.dto';
import { dateRangeError, formatStatistics, monthRange } from '../../../shared/helpers/sales-statistics.helpers';
import { goalError as getErrorMessage } from '../goal-errors';
import { dataWorkbook, DataSheet } from '../../../shared/helpers/data-workbook.helpers';
import { saveBlob } from '../../../shared/helpers/file-download.helpers';
import { DistributionProfileFormComponent } from './distribution-profile-form.component';

@Component({ selector: 'app-scheduled-distribution', standalone: true, imports: [FormsModule, JsonPipe, ActionButtonDirective, DistributionProfileFormComponent], styleUrl: '../pages/annual-goals-page.component.css', template: `
  <app-distribution-profile-form (saved)="loadProfiles()" />
  <form class="goals-period-toolbar" (ngSubmit)="consult()">
    <label class="ps-campo">Categoría<select class="flat-select" name="category" [ngModel]="category()" (ngModelChange)="category.set($event); resetPeriod()" [disabled]="saving()"><option value="FUEL_AGGREGATE">Combustibles · galones</option><option value="BASKET">Canastilla · COP</option></select></label>
    <label class="ps-campo">Perfil<select class="flat-select" name="profile" [(ngModel)]="profileId" (ngModelChange)="invalidate()" [disabled]="saving()"><option value="">Selecciona</option>@for (row of profiles(); track row.id) { <option [value]="row.id">{{ row.profile.name }}</option> }</select></label>
    <label class="ps-campo">Asignaciones<select class="flat-select" name="source" [(ngModel)]="source" (ngModelChange)="invalidate()" [disabled]="saving()"><option value="PLANNED">Malla planeada persistida</option><option value="EFFECTIVE">Personal efectivo registrado</option></select></label>
    <label class="ps-campo">Período<select class="flat-select" name="period" [(ngModel)]="period" (ngModelChange)="resetPeriod()" [disabled]="saving()"><option value="month">Mes</option><option value="day">Día</option><option value="week">Semana · rango explícito</option></select></label>
    <label class="ps-campo">Desde<input class="flat-input" type="date" name="from" [(ngModel)]="from" (ngModelChange)="dateChanged()" [disabled]="saving() || period === 'month'"></label>
    <label class="ps-campo">Hasta<input class="flat-input" type="date" name="to" [(ngModel)]="to" (ngModelChange)="invalidate()" [disabled]="saving() || period !== 'week'"></label>
    <label class="ps-campo">Código exacto de turno (opcional)<input class="flat-input" name="workedCode" [(ngModel)]="workedCode" (ngModelChange)="invalidate()" [disabled]="saving()"></label>
    <button appButton variant="secondary" size="sm" [disabled]="loading() || saving() || !target() || !profileId">CONSULTAR PROYECCIÓN</button>
  </form>
  <p class="ps-nota">La semana usa las fechas indicadas dentro del mes, sin inferir semanas parciales. La aprobación abarca todos los roles del vendedor en el período y código elegidos.</p>
  @if (!target()) { <p role="status">Falta la meta mensual de la categoría seleccionada. No se utiliza el presupuesto anual.</p> }
  @if (profilesLoading()) { <p role="status">Consultando perfiles…</p> }
  @if (profilesError()) { <p class="goals-error" role="alert">{{ profilesError() }}</p><button appButton variant="ghost" size="sm" type="button" (click)="loadProfiles()">REINTENTAR PERFILES</button> }
  @if (!profilesLoading() && !profilesError() && !profiles().length) { <p role="status">Falta configuración: no hay perfiles de reparto registrados.</p> }
  @if (selectedProfile(); as profile) { <details><summary>Ponderaciones y procedencia del perfil</summary><pre class="goals-profile">{{ profile.profile | json }}</pre></details> }
  @if (loading()) { <p role="status">Consultando distribución y aprobaciones…</p> }
  @if (error()) { <p class="goals-error" role="alert">{{ error() }}</p> }
  @if (directoryError()) { <p role="status">{{ directoryError() }} Se muestran los identificadores exactos.</p> }
  @if (view(); as result) {
    <p role="status">{{ result.state === 'PROJECTION' ? 'Proyección completa' : result.state === 'PARTIAL_PROJECTION' ? 'Proyección parcial; no puede aprobarse' : 'Proyección no disponible' }} · {{ result.reason }} · Revisión {{ result.revision }} · {{ result.unit }}.</p>
    <p class="ps-nota">{{ result.from }} a {{ result.to }} · Fuente: {{ result.parameterSource }} · Total oficial: {{ format(result.total?.official ?? null) }} · Referencia: {{ format(result.total?.reference ?? null) }}. La proyección no acredita ventas ni aprobación.</p>
    <div class="rs-tabla-wrap"><table class="ps-tabla table-cards"><thead><tr><th>Vendedor</th><th>Oficial</th><th>Referencia</th><th>Aprobación</th></tr></thead><tbody>
      @for (row of workerRows(); track row.id) { <tr><td class="tc-title">{{ workerName(row.id) }}</td><td data-label="Oficial">{{ format(row.official) }}</td><td data-label="Referencia">{{ format(row.reference) }}</td><td><button type="button" appButton variant="ghost" size="sm" [disabled]="result.state !== 'PROJECTION' || saving()" (click)="propose(row.id)">REVISAR APROBACIÓN</button></td></tr> }
      @empty { <tr><td colspan="4">Sin asignaciones distribuibles para este alcance.</td></tr> }
    </tbody></table></div>
    <details><summary>Distribución por día</summary><div class="rs-tabla-wrap"><table class="ps-tabla"><thead><tr><th>Fecha</th><th>Oficial</th><th>Referencia</th></tr></thead><tbody>@for (row of dateRows(); track row.date) { <tr><td>{{ row.date }}</td><td>{{ format(row.official) }}</td><td>{{ format(row.reference) }}</td></tr> } @empty { <tr><td colspan="3">Sin distribución diaria.</td></tr> }</tbody></table></div></details>
    <details><summary>Distribución por turno y vendedor</summary><div class="rs-tabla-wrap"><table class="ps-tabla"><thead><tr><th>Vendedor</th><th>Código / rol</th><th>Oficial</th><th>Referencia</th></tr></thead><tbody>@for (row of result.byShift; track $index) { <tr><td>{{ workerName(row.workerId) }}</td><td>{{ row.workedCode }} · {{ row.support ? 'Apoyo' : 'Titular' }}</td><td>{{ format(row.totals.official) }}</td><td>{{ format(row.totals.reference) }}</td></tr> } @empty { <tr><td colspan="4">Sin distribución por turno.</td></tr> }</tbody></table></div></details>
    @if (result.uncoveredHours.length) { <details><summary>{{ result.uncoveredHours.length }} horas ponderadas sin cobertura del mes</summary><ul>@for (hour of result.uncoveredHours; track $index) { <li>{{ hour.date }} · {{ hour.hour }}</li> }</ul></details> }
    @if (proposal(); as id) { <form class="ps-card" (ngSubmit)="approve()">
      <p>Revisar meta individual para {{ workerName(id) }}: {{ format(result.byWorker[id].official) }} {{ result.unit }} · {{ result.from }} a {{ result.to }} · {{ result.workedCode || 'Todos los códigos' }} · revisión {{ result.revision }}.</p>
      <label class="ps-campo">Procedencia y motivo de aprobación<input class="flat-input" name="approvalReason" [(ngModel)]="reason" (ngModelChange)="confirmed = false" maxlength="200" [disabled]="saving()"></label>
      <label><input type="checkbox" name="confirmed" [(ngModel)]="confirmed" [disabled]="saving()"> Apruebo explícitamente esta meta individual y su alcance.</label>
      <button appButton variant="primary" size="sm" [disabled]="saving() || blocked() || !confirmed || !reason.trim()">APROBAR META INDIVIDUAL</button>
    </form> }
    <button type="button" appButton variant="secondary" size="sm" [disabled]="exporting() || approvalLoading()" (click)="export()">EXPORTAR REPARTO Y APROBACIONES (.xlsx)</button>
  }
  @if (approvalLoading()) { <p role="status">Consultando aprobaciones persistidas…</p> }
  @if (approvedTargets(); as data) { <details><summary>Metas aprobadas para el alcance consultado</summary><p>{{ data.state }} · {{ data.reason }}</p><div class="rs-tabla-wrap"><table class="ps-tabla"><thead><tr><th>Vendedor</th><th>Meta / unidad</th><th>Fuente</th></tr></thead><tbody>@for (row of data.targets; track row.workerId) { <tr><td>{{ workerName(row.workerId) }}</td><td>{{ format(row.amount) }} {{ row.unit }}</td><td>{{ row.source }}</td></tr> } @empty { <tr><td colspan="3">Sin metas aprobadas para este período y turno exactos.</td></tr> }</tbody></table></div></details> }
  @if (success()) { <p role="status">{{ success() }}</p> }
` })
export class ScheduledDistributionComponent {
  readonly fuel = input<SalesTargetResponse | null>(null); readonly basket = input<SalesTargetResponse | null>(null); readonly saved = output<void>();
  readonly blocked = input(false); readonly busyChange = output<boolean>();
  private readonly api = inject(TargetPlanningService); private readonly profileApi = inject(SalesDistributionService); private readonly directory = inject(WorkersService); private readonly destroyRef = inject(DestroyRef);
  private readonly cancel$ = new Subject<void>(); private readonly profileCancel$ = new Subject<void>(); private readonly approvalCancel$ = new Subject<void>();
  readonly profiles = signal<StoredDistributionProfile[]>([]); readonly profilesLoading = signal(false); readonly profilesError = signal(''); readonly workers = signal<Worker[]>([]); readonly directoryError = signal('');
  readonly category = signal<'FUEL_AGGREGATE' | 'BASKET'>('FUEL_AGGREGATE'); readonly target = computed(() => this.category() === 'BASKET' ? this.basket() : this.fuel());
  readonly view = signal<TargetProjection | null>(null); readonly approvedTargets = signal<ApprovedTargets | null>(null); readonly proposal = signal<string | null>(null);
  readonly loading = signal(false); readonly saving = signal(false); readonly exporting = signal(false); readonly error = signal(''); readonly success = signal('');
  readonly approvalLoading = signal(false);
  readonly selectedProfile = computed(() => this.profiles().find(row => row.id === this.selectedProfileId()) ?? null); private readonly selectedProfileId = signal('');
  readonly workerRows = computed(() => Object.entries(this.view()?.byWorker ?? {}).map(([id, amount]) => ({ id, ...amount })));
  readonly dateRows = computed(() => Object.entries(this.view()?.byDate ?? {}).map(([date, amount]) => ({ date, ...amount })));
  readonly format = formatStatistics;
  profileId = ''; source: 'PLANNED' | 'EFFECTIVE' = 'PLANNED'; period = 'month'; from = ''; to = ''; workedCode = ''; reason = ''; confirmed = false;
  constructor() {
    this.loadProfiles();
    this.directory.list().pipe(takeUntilDestroyed()).subscribe({ next: workers => this.workers.set(workers), error: error => this.directoryError.set(getErrorMessage(error)) });
    effect(() => { this.fuel(); this.basket(); this.resetPeriod(); }, { allowSignalWrites: true });
  }
  workerName(id: string): string { return this.workers().find(row => row.id === id)?.fullName ?? id; }
  loadProfiles(): void {
    this.profileCancel$.next(); this.invalidate(); this.profilesLoading.set(true); this.profilesError.set(''); this.profiles.set([]);
    this.profileApi.profiles().pipe(takeUntil(this.profileCancel$), takeUntilDestroyed(this.destroyRef)).subscribe({ next: rows => { this.profiles.set(rows); this.profilesLoading.set(false); }, error: error => { this.profilesLoading.set(false); this.profilesError.set(getErrorMessage(error)); } });
  }
  resetPeriod(): void {
    this.invalidate(); const target = this.target();
    if (target?.month) { const range = monthRange(`${target.year}-${String(target.month).padStart(2, '0')}`); this.from = this.period === 'week' ? '' : range.from; this.to = this.period === 'month' ? range.to : this.from; }
    else { this.from = ''; this.to = ''; }
  }
  dateChanged(): void { if (this.period === 'day') this.to = this.from; this.invalidate(); }
  invalidate(): void { this.cancel$.next(); this.approvalCancel$.next(); this.view.set(null); this.approvedTargets.set(null); this.approvalLoading.set(false); this.proposal.set(null); this.loading.set(false); this.error.set(''); this.success.set(''); this.confirmed = false; this.reason = ''; this.selectedProfileId.set(this.profileId); }
  consult(): void {
    if (this.saving()) return;
    this.invalidate(); const target = this.target(); const to = this.period === 'day' ? this.from : this.to;
    if (!target || !this.profiles().some(row => row.id === this.profileId)) { this.error.set('Selecciona una meta mensual y un perfil registrado.'); return; }
    const error = dateRangeError(this.from, to); if (error) { this.error.set(error); return; }
    this.loading.set(true);
    this.api.projection(target.id, { profileId: this.profileId, source: this.source, from: this.from, to, ...(this.workedCode.trim() ? { workedCode: this.workedCode.trim() } : {}) }).pipe(takeUntil(this.cancel$), takeUntilDestroyed(this.destroyRef)).subscribe({
      next: view => { this.view.set(view); this.loading.set(false); this.loadApproved(view); }, error: error => { this.loading.set(false); this.error.set(getErrorMessage(error)); }
    });
  }
  private loadApproved(view: TargetProjection): void {
    this.approvalCancel$.next(); this.approvedTargets.set(null); this.approvalLoading.set(true);
    this.api.approved(view.from, view.to, view.unit === 'COP' ? 'BASKET' : 'FUEL_AGGREGATE', view.workedCode ?? undefined).pipe(takeUntil(this.approvalCancel$), takeUntil(this.cancel$), takeUntilDestroyed(this.destroyRef)).subscribe({ next: data => { this.approvedTargets.set(data); this.approvalLoading.set(false); }, error: error => { this.approvalLoading.set(false); this.error.set('No se pudieron consultar aprobaciones: ' + getErrorMessage(error)); } });
  }
  propose(id: string): void { if (this.view()?.state !== 'PROJECTION' || this.saving()) return; this.proposal.set(id); this.reason = ''; this.confirmed = false; }
  approve(): void {
    const view = this.view(), id = this.proposal(); if (!view || !id || !this.confirmed || !this.reason.trim() || this.reason.length > 200 || this.saving() || this.blocked() || view.state !== 'PROJECTION') return;
    this.saving.set(true); this.busyChange.emit(true); this.error.set('');
    this.api.approve(view, id, this.reason).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({ next: () => { this.saving.set(false); this.busyChange.emit(false); this.proposal.set(null); this.confirmed = false; this.success.set('Meta individual aprobada y persistida.'); if (this.view() === view) this.loadApproved(view); this.saved.emit(); }, error: error => { this.saving.set(false); this.busyChange.emit(false); this.invalidate(); this.error.set(getErrorMessage(error) + ' Consulta nuevamente la proyección y las aprobaciones antes de reintentar.'); } });
  }
  sheets(view: TargetProjection): DataSheet[] {
    return [
      { name: 'Consulta', columns: ['Campo', 'Valor'], rows: Object.entries({ tipo: 'Proyección; no acredita ventas', meta: view.targetId, revision: view.revision, perfil: view.profileId, asignaciones: view.source, desde: view.from, hasta: view.to, turno: view.workedCode ?? null, unidad: view.unit, estado: view.state, motivo: view.reason, fuente: view.parameterSource, oficial: view.total?.official ?? null, referencia: view.total?.reference ?? null, aprobaciones: this.approvedTargets()?.state ?? 'NO_CONSULTADAS' }) },
      { name: 'Vendedores', columns: ['ID', 'Nombre', 'Oficial', 'Referencia'], rows: Object.entries(view.byWorker).map(([id, row]) => [id, this.workerName(id), row.official, row.reference]) },
      { name: 'Días', columns: ['Fecha', 'Oficial', 'Referencia'], rows: Object.entries(view.byDate).map(([date, row]) => [date, row.official, row.reference]) },
      { name: 'Turnos', columns: ['ID', 'Código', 'Rol', 'Oficial', 'Referencia'], rows: view.byShift.map(row => [row.workerId, row.workedCode, row.support ? 'APOYO' : 'TITULAR', row.totals.official, row.totals.reference]) },
      { name: 'Cobertura pendiente', columns: ['Fecha', 'Hora'], rows: view.uncoveredHours.map(row => [row.date, row.hour]) },
      { name: 'Aprobadas', columns: ['ID', 'Desde', 'Hasta', 'Medida', 'Unidad', 'Meta', 'Código', 'Procedencia'], rows: (this.approvedTargets()?.targets ?? []).map(row => [row.workerId, row.from, row.to, row.measure, row.unit, row.amount, row.workedCode, row.source]) }
    ];
  }
  async export(): Promise<void> { const view = this.view(); if (!view || this.exporting() || this.approvalLoading()) return; this.exporting.set(true); try { saveBlob(await dataWorkbook(this.sheets(view)), `reparto-${view.targetId}-${view.from}-${view.to}.xlsx`); } catch (error) { this.error.set(getErrorMessage(error)); } finally { this.exporting.set(false); } }
}
