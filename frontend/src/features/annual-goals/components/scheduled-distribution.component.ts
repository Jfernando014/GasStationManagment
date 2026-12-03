import { Component, DestroyRef, computed, effect, inject, input, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { customerSource } from '../../customer-display';
import { goalAmount, goalPercent, goalDate } from '../goal-display';
import { decimalText, formatDecimal } from '../../../shared/helpers/sales-target.helpers';
import { WEEKDAYS, participation } from '../../../shared/helpers/sales-statistics.helpers';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Subject, takeUntil } from 'rxjs';
import { ActionButtonDirective } from '../../../atomic-design/atoms/action-button/action-button.directive';
import { SalesDistributionService, StoredDistributionProfile } from '../../../core/services/sales-distribution.service';
import { TargetPlanningService, TargetProjection } from '../../../core/services/target-planning.service';
import { WorkersService } from '../../../core/services/workers.service';
import { Worker } from '../../../shared/models/dtos/worker.dto';
import { SalesTargetResponse } from '../../../shared/models/dtos/sales-target.dto';
import { dateRangeError, formatStatistics, monthRange } from '../../../shared/helpers/sales-statistics.helpers';
import { goalError as getErrorMessage } from '../goal-errors';
import { dataWorkbook, DataSheet } from '../../../shared/helpers/data-workbook.helpers';
import { saveBlob } from '../../../shared/helpers/file-download.helpers';
import { DistributionProfileFormComponent } from './distribution-profile-form.component';

@Component({
  selector: 'app-scheduled-distribution',
  standalone: true,
  imports: [FormsModule, ActionButtonDirective, DistributionProfileFormComponent, RouterLink],
  styleUrl: '../pages/annual-goals-page.component.css',
  templateUrl: './scheduled-distribution.component.html'
})
export class ScheduledDistributionComponent {
  readonly fuel = input<SalesTargetResponse | null>(null); readonly basket = input<SalesTargetResponse | null>(null);
  readonly blocked = input(false);
  private readonly api = inject(TargetPlanningService); private readonly profileApi = inject(SalesDistributionService); private readonly directory = inject(WorkersService); private readonly destroyRef = inject(DestroyRef);
  private readonly cancel$ = new Subject<void>(); private readonly profileCancel$ = new Subject<void>();
  readonly profiles = signal<StoredDistributionProfile[]>([]); readonly profilesLoading = signal(false); readonly profilesError = signal(''); readonly workers = signal<Worker[]>([]); readonly directoryError = signal('');
  readonly category = signal<'FUEL_AGGREGATE' | 'BASKET'>('FUEL_AGGREGATE'); readonly target = computed(() => this.category() === 'BASKET' ? this.basket() : this.fuel());
  readonly view = signal<TargetProjection | null>(null);
  readonly loading = signal(false); readonly saving = this.blocked; readonly exporting = signal(false); readonly error = signal('');
  readonly selectedProfile = computed(() => this.profiles().find(row => row.id === this.selectedProfileId()) ?? null); private readonly selectedProfileId = signal('');
  readonly workerRows = computed(() => Object.entries(this.view()?.byWorker ?? {}).map(([id, amount]) => ({ id, ...amount })));
  readonly dateRows = computed(() => Object.entries(this.view()?.byDate ?? {}).map(([date, amount]) => ({ date, ...amount })));
  readonly format = formatStatistics;
  readonly sourceLabel = customerSource;
  readonly parameter = (value: string) => formatDecimal(decimalText(value));
  readonly hourLabel = (hour: number) => String(hour).padStart(2, '0') + ':00';
  readonly amount = goalAmount;
  readonly date = goalDate;
  readonly days = WEEKDAYS;
  readonly projectionIssue = (reason: string | null): string => ({
    NO_PERSISTED_ASSIGNMENTS: 'Falta la malla de turnos del mes. Cárgala desde Personal.',
    INCOMPLETE_PERSISTED_SCHEDULE: 'Faltan fechas en la malla mensual. Completa la malla para usar el reparto en cumplimiento.',
    NO_ASSIGNMENTS_FOR_EXACT_SCOPE: 'La malla no tiene asignaciones de venta para el período.',
    CLOSED_WORKED_SHIFTS_INCOMPLETE: 'Faltan jornadas cerradas o confirmaciones de personal para comparar con lo trabajado.',
    DISTRIBUTION_PROFILE_NOT_EFFECTIVE_FOR_MONTH: 'El perfil seleccionado no está vigente para el mes consultado. Selecciona su versión histórica.'
  } as Record<string, string>)[reason ?? ''] ?? '';
  share(amount: string, total: string | null): string { const value = total === null ? null : participation(amount, total); return goalPercent(value); }
  profileId = ''; source: 'PLANNED' | 'EFFECTIVE' = 'PLANNED'; period = 'month'; from = ''; to = ''; workedCode = '';
  constructor() {
    this.loadProfiles();
    this.directory.list().pipe(takeUntilDestroyed()).subscribe({ next: workers => this.workers.set(workers), error: error => this.directoryError.set(getErrorMessage(error)) });
    effect(() => { this.fuel(); this.basket(); this.resetPeriod(); }, { allowSignalWrites: true });
  }
  workerName(id: string): string { return this.workers().find(row => row.id === id)?.fullName ?? 'Vendedor sin nombre en el catálogo'; }
  loadProfiles(): void {
    this.profileCancel$.next(); this.invalidate(); this.profilesLoading.set(true); this.profilesError.set(''); this.profiles.set([]);
    this.profileApi.profiles().pipe(takeUntil(this.profileCancel$), takeUntilDestroyed(this.destroyRef)).subscribe({ next: rows => { this.profiles.set(rows); this.selectEffectiveProfile(); this.profilesLoading.set(false); }, error: error => { this.profilesLoading.set(false); this.profilesError.set(getErrorMessage(error)); } });
  }
  resetPeriod(): void {
    this.invalidate(); const target = this.target();
    if (target?.month) { const range = monthRange(`${target.year}-${String(target.month).padStart(2, '0')}`); this.from = this.period === 'week' ? '' : range.from; this.to = this.period === 'month' ? range.to : this.from; }
    else { this.from = ''; this.to = ''; }
    this.selectEffectiveProfile();
  }
  private selectEffectiveProfile(): void {
    const target = this.target();
    const month = target?.month ? `${target.year}-${String(target.month).padStart(2, '0')}-01` : '';
    const dated = this.profiles().filter(row => row.effectiveFromMonth && row.effectiveFromMonth <= month)
      .sort((left, right) => right.effectiveFromMonth!.localeCompare(left.effectiveFromMonth!));
    const legacy = this.profiles().filter(row => !row.effectiveFromMonth);
    this.profileId = dated[0]?.id ?? (legacy.length === 1 ? legacy[0].id : '');
    this.selectedProfileId.set(this.profileId);
  }
  dateChanged(): void { if (this.period === 'day') this.to = this.from; this.invalidate(); }
  invalidate(): void { this.cancel$.next(); this.view.set(null); this.loading.set(false); this.error.set(''); this.selectedProfileId.set(this.profileId); }
  consult(): void {
    if (this.saving()) return;
    this.invalidate(); const target = this.target(); const to = this.period === 'day' ? this.from : this.to;
    if (!target || !this.profiles().some(row => row.id === this.profileId)) { this.error.set('Selecciona una meta mensual y un perfil registrado.'); return; }
    const error = dateRangeError(this.from, to); if (error) { this.error.set(error); return; }
    this.loading.set(true);
    this.api.projection(target.id, { profileId: this.profileId, source: this.source, from: this.from, to, ...(this.workedCode.trim() ? { workedCode: this.workedCode.trim() } : {}) }).pipe(takeUntil(this.cancel$), takeUntilDestroyed(this.destroyRef)).subscribe({
      next: view => { this.view.set(view); this.loading.set(false); }, error: error => { this.loading.set(false); this.error.set(getErrorMessage(error)); }
    });
  }
  sheets(view: TargetProjection): DataSheet[] {
    return [
      { name: 'Consulta', columns: ['Campo', 'Valor'], rows: Object.entries({ revisión: view.revision, perfil: customerSource(this.selectedProfile()?.profile.name ?? ''), asignaciones: view.source === 'PLANNED' ? 'Malla programada' : 'Turnos trabajados', desde: view.from, hasta: view.to, unidad: view.unit === 'COP' ? 'COP' : 'Galones', observación: this.projectionIssue(view.reason), oficial: view.total?.official ?? null, referencia: view.total?.reference ?? null }) },
      { name: 'Vendedores', columns: ['Vendedor', 'Oficial', 'Referencia'], rows: Object.entries(view.byWorker).map(([id, row]) => [this.workerName(id), row.official, row.reference]) },
      { name: 'Días', columns: ['Fecha', 'Oficial', 'Referencia'], rows: Object.entries(view.byDate).map(([date, row]) => [date, row.official, row.reference]) },
      { name: 'Turnos', columns: ['Vendedor', 'Turno', 'Rol', 'Oficial', 'Referencia'], rows: view.byShift.map(row => [this.workerName(row.workerId), row.workedCode, row.support ? 'Apoyo' : 'Titular', row.totals.official, row.totals.reference]) },
      { name: 'Horas sin cobertura', columns: ['Fecha', 'Hora'], rows: view.uncoveredHours.map(row => [row.date, row.hour]) }
    ];
  }
  async export(): Promise<void> {
    const view = this.view();
    if (!view || this.exporting()) return;
    this.exporting.set(true);
    const category = view.unit === 'COP' ? 'canastilla' : 'combustibles';
    try {
      saveBlob(await dataWorkbook(this.sheets(view)), `reparto-${category}-${view.from}-${view.to}.xlsx`);
    } catch (error) {
      this.error.set(getErrorMessage(error));
    } finally {
      this.exporting.set(false);
    }
  }
}
