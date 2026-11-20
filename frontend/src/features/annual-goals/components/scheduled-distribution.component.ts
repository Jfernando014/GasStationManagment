import { Component, DestroyRef, computed, effect, inject, input, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Subject, catchError, forkJoin, of, takeUntil } from 'rxjs';
import { SalesDistributionService, ScheduledDistribution, StoredDistributionProfile } from '../../../core/services/sales-distribution.service';
import { WorkersService } from '../../../core/services/workers.service';
import { Worker } from '../../../shared/models/dtos/worker.dto';
import { SalesTargetResponse } from '../../../shared/models/dtos/sales-target.dto';
import { formatStatistics, participation } from '../../../shared/helpers/sales-statistics.helpers';
import { getErrorMessage } from '../../../shared/helpers/problem-details.helpers';

/** Read-only projection of explicit stored parameters and planned assignments. Does not register individual goals. */
@Component({ selector: 'app-scheduled-distribution', standalone: true, imports: [FormsModule],
  template: `
    <div class="goals-period-toolbar">
      <label class="ps-campo">Perfil de reparto registrado
        <select class="flat-select" name="distributionProfile" [ngModel]="profileId()" (ngModelChange)="selectProfile($event)">
          <option value="">Selecciona un perfil</option>
          @for (profile of profiles(); track profile.id) { <option [value]="profile.id">{{ profile.profile.name }}</option> }
        </select>
      </label>
      <button type="button" class="jr-btn jr-btn--sec" (click)="consult()" [disabled]="loading() || !profileId() || (!fuel() && !basket())">CALCULAR REPARTO</button>
    </div>
    @if (error()) { <p class="goals-notice goals-error" role="alert">{{ error() }}</p> }
    @if (profilesError()) { <p class="goals-notice goals-error" role="alert">No se pudieron consultar los perfiles: {{ profilesError() }}</p><button type="button" class="jr-btn jr-btn--sec" (click)="loadProfiles()">Reintentar perfiles</button> }
    @if (!profilesLoading() && !profiles().length && !profilesError()) { <p class="goals-notice" role="status">Falta configuración: no hay perfiles de reparto registrados. No se aplican porcentajes predeterminados.</p> }
    @if (!fuel() || !basket()) { <p class="ps-nota">Presupuesto mensual: {{ !fuel() ? 'falta meta de combustible. ' : '' }}{{ !basket() ? 'falta meta de canastilla.' : '' }} La meta anual no se convierte automáticamente en mensual.</p> }
    @if (loading()) { <p role="status">Calculando con asignaciones persistidas…</p> }
    @if (fuelResult() || basketResult()) {
      <p class="ps-nota">Fuente de parámetros: {{ (fuelResult() ?? basketResult())?.parameterSource }}. Asignaciones: malla persistida, fechas de la hoja mensual.</p>
      @if (uncovered()) { <p class="goals-notice" role="status">Cobertura parcial: {{ uncovered() }} horas sin asignación. Revisa la malla antes de aprobar el reparto.</p> }
    }
    <div class="rs-tabla-wrap"><table class="ps-tabla" aria-label="Cálculo de metas distribuidas">
      <thead><tr><th>Vendedor</th><th class="num">% combustible</th><th class="num">Meta galones mes</th><th class="num">Meta canastilla mes (COP)</th></tr></thead>
      <tbody>@for (row of rows(); track row.id) {
        <tr><td>{{ row.name }}</td><td class="num">{{ format(row.share) }}{{ row.share === null ? '' : '%' }}</td><td class="num">{{ format(row.fuel) }}</td><td class="num">{{ format(row.basket) }}</td></tr>
      } @empty { <tr><td colspan="4">Selecciona un perfil y calcula el reparto con las metas mensuales disponibles.</td></tr> }</tbody>
      <tfoot><tr><td>Estación</td><td>—</td><td class="num">{{ format(fuelResult()?.monthlyTotal?.official ?? null) }}</td><td class="num">{{ format(basketResult()?.monthlyTotal?.official ?? null) }}</td></tr></tfoot>
    </table></div>
    <p class="ps-nota">Proyección del reparto oficial del perfil seleccionado. No acredita asistencia, no registra metas individuales ni calcula incentivos.</p>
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
  readonly loading = signal(false);
  readonly error = signal('');
  readonly fuelResult = signal<ScheduledDistribution | null>(null);
  readonly basketResult = signal<ScheduledDistribution | null>(null);
  readonly workers = signal<Worker[]>([]);
  readonly format = formatStatistics;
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
  private invalidate(): void { this.cancel$.next(); this.fuelResult.set(null); this.basketResult.set(null); this.loading.set(false); this.error.set(''); }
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
