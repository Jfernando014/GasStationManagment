import { Component, computed, DestroyRef, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { catchError, forkJoin, of, Subject, switchMap, tap } from 'rxjs';
import { ActionButtonDirective } from '../../../atomic-design/atoms/action-button/action-button.directive';
import { EmptyStateComponent } from '../../../atomic-design/molecules/empty-state/empty-state.component';
import { AvatarComponent } from '../../../atomic-design/atoms/avatar/avatar.component';
import { StatisticsDialogComponent } from './statistics-dialog.component';
import { dateRangeError, localDate, monthRange, formatStatistics } from '../../../shared/helpers/sales-statistics.helpers';
import { basketSellers } from '../../../shared/helpers/statistics-contracts.helpers';
import { getErrorMessage, isApiError } from '../../../shared/helpers/problem-details.helpers';
import { SalesStatisticsService } from '../../../core/services/sales-statistics.service';
import { WorkersService } from '../../../core/services/workers.service';
import { Worker } from '../../../shared/models/dtos/worker.dto';
import { BasketSeller } from '../../../shared/models/dtos/basket-statistics.dto';
import { StatisticsWorkspace } from '../statistics-workspace';
import { customerDocument, customerLabel } from '../../customer-display';

@Component({ selector: 'app-basket-statistics', standalone: true, imports: [FormsModule, ActionButtonDirective, EmptyStateComponent, AvatarComponent, StatisticsDialogComponent],
  templateUrl: './basket-statistics.component.html', styleUrl: '../statistics.css' })
export class BasketStatisticsComponent {
  readonly workspace = inject(StatisticsWorkspace);
  private readonly api = inject(SalesStatisticsService);
  private readonly directory = inject(WorkersService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly queries = new Subject<{ from: string; to: string; label: string }>();
  readonly currentMonth = localDate().slice(0, 7);
  month = this.currentMonth;
  rangeMode = false;
  from = monthRange(this.currentMonth).from;
  to = monthRange(this.currentMonth).to;
  readonly queriedMonth = signal(this.currentMonth);
  readonly loading = signal(false);
  readonly error = signal('');
  readonly workers = signal<Worker[]>([]);
  readonly selected = signal<BasketSeller | null>(null);
  readonly data = this.workspace.basket;
  readonly sellers = computed(() => this.data() ? basketSellers(this.data()!, this.workers()) : []);
  readonly format = formatStatistics;
  readonly documentLabel = customerDocument;
  readonly label = customerLabel;
  readonly status = computed(() => this.data()?.charts.availability ?? 'UNAVAILABLE');
  readonly moneyStatus = computed(() => this.data()?.confirmedAmounts?.availability ?? this.status());
  readonly total = computed(() => this.data()?.confirmedAmounts?.amount ?? this.data()?.summary?.amount ?? null);
  readonly recordedShifts = computed(() => {
    const data = this.data();
    const confirmed = data?.confirmedAmounts;
    if (!confirmed) return data?.summary?.workedShifts ?? null;
    return confirmed.sellerAvailability === 'UNAVAILABLE' ? null
      : confirmed.sellers.reduce((sum, seller) => sum + seller.recordedShifts, 0);
  });
  readonly unavailableMessage = computed(() => {
    switch (this.data()?.charts.reason) {
      case 'INCOMPLETE_HISTORY': return 'El período incluye fechas sin historial confirmado.';
      case 'NO_CONFIRMED_HISTORY': return 'No hay jornadas con historial confirmado en este período.';
      case 'BASKET_DETAIL_INCOMPLETE': return 'Los cierres contienen totales COP de canastilla, pero no el detalle completo de productos, categorías y cantidades. No es posible reconstruirlo desde el total.';
      case 'HISTORICAL_PRODUCT_IDENTITY_MISSING': return 'Las líneas históricas no conservan la identidad del producto. No se reemplazan con el catálogo actual.';
      case 'RECORDED_PRODUCT_CATEGORY_UNSUPPORTED': return 'La categoría registrada requiere una correspondencia de negocio aprobada.';
      case 'ADJUSTMENT_POLICY_REQUIRED': return 'Existen ajustes negativos que requieren una política de tratamiento aprobada.';
      default: return 'Se requieren líneas reales de ventas por vendedor y turnos efectivamente trabajados para calcular los promedios.';
    }
  });
  constructor() {
    this.queries.pipe(tap(dates => { this.queriedMonth.set(dates.label); this.loading.set(true); this.error.set(''); this.data.set(null); this.selected.set(null); }),
      switchMap(dates => { return forkJoin({
        data: this.api.basket(dates.from, dates.to), workers: this.directory.list().pipe(catchError(() => of([] as Worker[])))
      }).pipe(catchError((error: unknown) => {
        this.error.set(isApiError(error) && error.status === 404 ? 'La consulta de ventas por vendedor aún no está disponible en el servidor.' : getErrorMessage(error)); return of(null);
      })); }), takeUntilDestroyed(this.destroyRef)).subscribe(result => {
        this.loading.set(false); if (result) { this.data.set(result.data); this.workers.set(result.workers); }
      });
    this.consult();
  }
  consult(): void { if (this.validMonth()) this.queries.next(this.rangeMode ? { from: this.from, to: this.to, label: `${this.from} a ${this.to}` } : { ...monthRange(this.month), label: this.month }); }
  validMonth(): boolean { return this.rangeMode ? !dateRangeError(this.from, this.to) : /^(?!0000)\d{4}-(0[1-9]|1[0-2])$/.test(this.month); }
  periodLabel(): string {
    const month = this.queriedMonth();
    if (month.length !== 7) return month;
    return new Intl.DateTimeFormat('es-CO', { month: 'long', year: 'numeric', timeZone: 'UTC' })
      .format(new Date(month + '-01T00:00:00Z'));
  }
  reset(): void { this.rangeMode = false; this.month = this.currentMonth; this.consult(); }
}
