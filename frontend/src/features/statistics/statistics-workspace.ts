import { computed, DestroyRef, inject, Injectable, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Subject, catchError, map, of, switchMap, takeUntil, tap } from 'rxjs';
import { SalesStatisticsService } from '../../core/services/sales-statistics.service';
import { getErrorMessage, isApiError } from '../../shared/helpers/problem-details.helpers';
import { dateRangeError, localDate } from '../../shared/helpers/sales-statistics.helpers';
import { CompareStatisticsRequest, ExplicitStatisticsRequest, SalesObservation, SalesScenario, SalesStatisticsResponse } from '../../shared/models/dtos/sales-statistics.dto';
import { SalesTargetCategory } from '../../shared/models/dtos/sales-target.dto';
import { BasketStatisticsResponse, ReportingCharts } from '../../shared/models/dtos/basket-statistics.dto';
import { StatisticsChartSeries } from '../../shared/models/dtos/sales-statistics.dto';

/** Page-scoped, ephemeral observations. Nothing is persisted or promoted to real sales. */
@Injectable()
export class StatisticsWorkspace {
  private readonly api = inject(SalesStatisticsService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly cancel$ = new Subject<void>();
  private readonly comparisonChanged$ = new Subject<void>();
  private readonly averages$ = new Subject<ExplicitStatisticsRequest>();
  private readonly comparisons$ = new Subject<CompareStatisticsRequest>();
  readonly today = localDate();
  readonly from = signal(this.today.slice(0, 8) + '01');
  readonly to = signal(this.today);
  readonly category = signal<SalesTargetCategory>('FUEL_AGGREGATE');
  readonly observations = signal<SalesObservation[]>([]);
  readonly source = signal<'historical' | 'explicit'>('historical');
  readonly historicalObservations = signal<SalesObservation[]>([]);
  readonly historicalSellers = signal<import('../../shared/models/dtos/sales-statistics.dto').HistoricalSellerShift[]>([]);
  readonly totalBasket = signal<string | null>(null);
  readonly historicalPartial = signal(false);
  readonly historyReason = signal<string | null>(null);
  readonly coverage = signal<{ date: string; status: string }[]>([]);
  readonly sourceLabel = computed(() => this.source() === 'historical' ? 'Histórico confirmado por turno' : 'Observaciones proporcionadas por el cliente');
  readonly availabilityMessage = computed(() => {
    const reason = this.historyReason();
    if (reason === 'INCOMPLETE_HISTORY') return 'El período tiene fechas sin historial confirmado. Las cifras corresponden a las jornadas disponibles.';
    if (reason === 'ADJUSTMENT_POLICY_REQUIRED') return 'Las fechas con ajustes pendientes quedan fuera de los promedios. Los cierres conservan los importes registrados.';
    if (reason === 'NO_CONFIRMED_HISTORY') return 'No existe historial confirmado para este período.';
    if (reason === 'WORKED_SHIFT_CLASSIFICATION_MISSING') return 'El catálogo de turnos no permite clasificar todos los códigos históricos como día o noche.';
    if (reason === 'NO_RECORDED_SELLER_SHIFTS') return 'Las jornadas están procesadas, sin turnos de vendedor registrados.';
    return this.source() === 'historical' ? 'Selecciona las fechas y pulsa CONSULTAR para leer las jornadas confirmadas.' : 'Puedes cargar totales por fecha y jornada para analizarlos.';
  });
  readonly rangeError = computed(() => dateRangeError(this.from(), this.to()));
  readonly averages = signal<SalesStatisticsResponse | null>(null);
  readonly comparison = signal<SalesStatisticsResponse | null>(null);
  readonly trends = signal<ReportingCharts | null>(null);
  readonly trendsError = signal('');
  readonly loadingTrends = signal(false);
  private readonly trends$ = new Subject<ExplicitStatisticsRequest>();
  readonly basket = signal<BasketStatisticsResponse | null>(null);
  readonly competitionChartError = signal('');
  readonly competitionChartLoading = signal(false);
  readonly competitionBars = signal<StatisticsChartSeries[]>([]);
  readonly competitionPercentBars = signal<StatisticsChartSeries[]>([]);
  readonly competitionLines = signal<StatisticsChartSeries[]>([]);
  readonly loadingAverages = signal(false);
  readonly loadingComparison = signal(false);
  readonly error = signal('');
  readonly selected = computed(() => (this.source() === 'historical' ? this.historicalObservations() : this.observations()).filter(row => row.date >= this.from() && row.date <= this.to()));
  readonly unit = computed(() => this.category() === 'BASKET' ? 'COP' : 'gal');

  constructor() {
    this.trends$.pipe(
      tap(() => { this.trends.set(null); this.trendsError.set(''); this.loadingTrends.set(true); }),
      switchMap(request => this.api.trends(request.from, request.to, request.category).pipe(
        takeUntil(this.cancel$), catchError((error: unknown) => { this.trendsError.set(this.message(error)); return of(null); }))),
      takeUntilDestroyed(this.destroyRef)
    ).subscribe(result => { this.trends.set(result); this.loadingTrends.set(false); });
    this.averages$.pipe(
      tap(() => { this.loadingAverages.set(true); this.averages.set(null); this.clearHistory(); this.error.set(''); }),
      switchMap(request => (this.source() === 'historical' ? this.api.historical(request).pipe(map(report => this.acceptHistory(report))) : this.api.averages(request)).pipe(takeUntil(this.cancel$), catchError((error: unknown) => {
        this.error.set(this.message(error)); return of(null);
      }))), takeUntilDestroyed(this.destroyRef)
    ).subscribe(result => { this.averages.set(result); this.loadingAverages.set(false); });
    this.comparisons$.pipe(
      tap(() => { this.loadingComparison.set(true); this.comparison.set(null); this.error.set(''); }),
      switchMap(request => (this.source() === 'historical' ? this.api.historical(request.sales, { first: request.first, second: request.second }).pipe(map(report => this.acceptHistory(report))) : this.api.compare(request)).pipe(takeUntil(this.cancel$), takeUntil(this.comparisonChanged$), catchError((error: unknown) => {
        this.error.set(this.message(error)); return of(null);
      }))), takeUntilDestroyed(this.destroyRef)
    ).subscribe(result => { this.comparison.set(result); this.loadingComparison.set(false); });
  }
  setRange(from: string, to: string): void {
    if (from === this.from() && to === this.to()) return;
    this.invalidate(); this.from.set(from); this.to.set(to);
  }
  replaceObservations(category: SalesTargetCategory, observations: SalesObservation[]): void {
    this.invalidate(); this.source.set('explicit'); this.category.set(category); this.observations.set(observations.map(row => ({ ...row })));
  }
  useHistorical(): void { this.invalidate(); this.source.set('historical'); this.consult(); }
  setCategory(category: SalesTargetCategory): void { this.invalidate(); this.category.set(category); }
  private acceptHistory(report: import('../../shared/models/dtos/sales-statistics.dto').HistoricalStatisticsReport): SalesStatisticsResponse | null {
    this.historyReason.set(report.reason);
    this.coverage.set(report.coverage);
    this.historicalObservations.set(report.observations);
    this.historicalSellers.set(report.sellers ?? []);
    this.totalBasket.set(report.totalBasket ?? null);
    this.historicalPartial.set(report.availability === 'PARTIAL');
    return report.analysis;
  }
  consult(): void {
    if (this.rangeError()) return;
    const request = this.request();
    this.averages$.next(request);
    if (this.source() === 'historical') this.trends$.next(request);
  }
  compare(first: SalesScenario, second: SalesScenario): void {
    if (!this.rangeError()) this.comparisons$.next({ sales: this.request(),
      first: this.source() === 'explicit' ? { dayOfWeek: first.dayOfWeek, journey: first.journey } : first,
      second: this.source() === 'explicit' ? { dayOfWeek: second.dayOfWeek, journey: second.journey } : second });
  }
  invalidateComparison(): void {
    // A changed selector cannot keep a result calculated for a previous scenario.
    this.comparisonChanged$.next(); this.comparison.set(null); this.loadingComparison.set(false); this.error.set('');
  }
  private request(): ExplicitStatisticsRequest {
    return { from: this.from(), to: this.to(), category: this.category(), outputScale: 2, observations: this.selected() };
  }
  private invalidate(): void {
    this.cancel$.next(); this.averages.set(null); this.comparison.set(null);
    this.trends.set(null); this.trendsError.set(''); this.loadingTrends.set(false);
    this.clearHistory();
    this.loadingAverages.set(false); this.loadingComparison.set(false); this.error.set('');
  }
  private clearHistory(): void {
    this.historyReason.set(null);
    this.coverage.set([]);
    this.historicalObservations.set([]);
    this.historicalSellers.set([]);
    this.totalBasket.set(null);
    this.historicalPartial.set(false);
  }
  private message(error: unknown): string {
    if (isApiError(error) && (error.status === 401 || error.status === 403)) return 'No tienes autorización para consultar estadísticas. Se requiere una sesión de administrador.';
    return isApiError(error) ? getErrorMessage(error) : error instanceof Error ? error.message : 'No se pudo completar el análisis. Intenta nuevamente.';
  }
}
