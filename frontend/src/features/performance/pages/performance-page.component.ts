import { ChangeDetectionStrategy, Component, computed, effect, inject, signal, untracked } from '@angular/core';
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
import { FormControl, FormsModule, ReactiveFormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { Subject, catchError, defer, firstValueFrom, forkJoin, map, of, switchMap, timer } from 'rxjs';

import { ActionButtonDirective } from '../../../atomic-design/atoms/action-button/action-button.directive';
import { EmptyStateComponent } from '../../../atomic-design/molecules/empty-state/empty-state.component';
import { TabsComponent, TabItem } from '../../../atomic-design/molecules/tabs/tabs.component';
import { WarningPanelComponent } from '../../../atomic-design/molecules/warning-panel/warning-panel.component';
import { DailyDownloadsComponent } from '../../../atomic-design/organisms/daily-downloads/daily-downloads.component';
import { DayStaffService } from '../../../core/services/day-staff.service';
import { SellerPerformanceService } from '../../../core/services/seller-performance.service';
import { WorkersService } from '../../../core/services/workers.service';
import { Worker } from '../../../shared/models/dtos/worker.dto';
import { ApprovedComplianceComponent } from '../components/approved-compliance.component';
import { PerformanceDetailsService } from '../../../core/services/performance-details.service';
import { isApiError } from '../../../shared/helpers/problem-details.helpers';
import { localDate, monthRange, validDate, WEEKDAYS } from '../../../shared/helpers/sales-statistics.helpers';
import { monthOptions } from '../../../shared/helpers/month-options.helpers';
import { performanceRangeError } from '../../../shared/helpers/seller-performance.helpers';
import {
  FullSellerPerformanceResponse, PerformanceCoverage, PerformanceMeasure, PerformanceQuery
} from '../../../shared/models/dtos/seller-performance.dto';
import { StatisticsDialogComponent } from '../../statistics/components/statistics-dialog.component';
import { PerformanceParametersComponent } from '../components/performance-parameters.component';
import { WorkerProfilePerformanceTabComponent } from '../../workers/components/worker-profile-performance-tab/worker-profile-performance-tab.component';
import { MonthlyEarnedIncentivesComponent } from '../components/monthly-earned-incentives.component';
import { dataWorkbook, DataSheet, scenarioSheets } from '../../../shared/helpers/data-workbook.helpers';
import { saveBlob } from '../../../shared/helpers/file-download.helpers';
import { getErrorMessage } from '../../../shared/helpers/problem-details.helpers';
import { DailyRecordedClosesComponent } from '../components/daily-recorded-closes.component';
import { DaySalesCardComponent } from '../components/day-sales-card/day-sales-card.component';
import { DivergentIndexChartComponent } from '../components/divergent-index-chart/divergent-index-chart.component';
import { NormalizedSalesTableComponent } from '../components/normalized-sales-table/normalized-sales-table.component';
import { PerformanceFiltersComponent } from '../components/performance-filters/performance-filters.component';
import { SellerComparisonTableComponent } from '../components/seller-comparison-table/seller-comparison-table.component';
import {
  buildDaySales, buildIndexChart, buildSellerViews, dataRangeLabel, longDayLabel, plainReason, unitText
} from '../helpers/performance-view.helpers';
import { HISTORY_START, PerformanceMode, PerformanceTab } from '../models/performance-view.model';
import { PerformanceCoverageComponent } from '../components/performance-coverage.component';
import { coverageLabel, performanceDate, vendorName } from '../helpers/performance-display';
import { ShiftsScheduleService } from '../../../core/services/shifts-schedule.service';
import { ShiftCode } from '../../../shared/models/dtos/shift-catalog.dto';

/** Wait this long after the last change of a filter before asking the server again. */
const FILTER_DELAY_MS = 250;

interface PerformanceRequest {
  query: PerformanceQuery;
  mode: PerformanceMode;
  date: string;
  /** Changes with every "Reintentar", so the same query can be asked again. */
  attempt: number;
}

/** What the page is showing: the answer and the filters it was asked with, so a dimmed old answer stays coherent. */
interface PerformanceView {
  data: FullSellerPerformanceResponse;
  mode: PerformanceMode;
  measure: PerformanceMeasure;
  date: string;
  resting: { workerId: string; name: string }[];
}

interface PerformanceNotice {
  title: string;
  text: string;
  pending: PerformanceCoverage[];
}

const normalize = (value: string) => value.normalize('NFD').replace(/[̀-ͯ]/g, '').toLocaleLowerCase('es-CO').trim();

/**
 * Rendimiento: how much each seller sells compared with the station on the same days, shifts and role. The filters
 * apply by themselves; while a new answer arrives the previous one stays on screen, dimmed.
 */
@Component({
  selector: 'app-performance-page',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    FormsModule, ReactiveFormsModule, RouterLink, ActionButtonDirective, EmptyStateComponent, TabsComponent, WarningPanelComponent, DailyDownloadsComponent, ApprovedComplianceComponent,
    StatisticsDialogComponent, PerformanceFiltersComponent, DivergentIndexChartComponent, SellerComparisonTableComponent,
    DaySalesCardComponent, NormalizedSalesTableComponent, PerformanceParametersComponent, WorkerProfilePerformanceTabComponent, MonthlyEarnedIncentivesComponent, DailyRecordedClosesComponent, PerformanceCoverageComponent
  ],
  templateUrl: './performance-page.component.html',
  styleUrl: './performance-page.component.css'
})
export class PerformancePageComponent {
  readonly displayDate = performanceDate;
  private readonly api = inject(SellerPerformanceService);
  private readonly dayStaff = inject(DayStaffService);
  private readonly directory = inject(WorkersService);
  private readonly details = inject(PerformanceDetailsService);
  private readonly route = inject(ActivatedRoute);
  private readonly requests$ = new Subject<PerformanceRequest | null>();

  readonly today = localDate();
  readonly monthOptions = monthOptions(HISTORY_START.slice(0, 7), this.today.slice(0, 7));
  protected readonly tabs: TabItem[] = [
    { id: 'cumplimiento', label: 'Cumplimiento' },
    { id: 'estacion', label: 'Frente a la estación' }, { id: 'ajustado', label: 'Ajustado por turno' }
  ];

  readonly mode = signal<PerformanceMode>('mes');
  readonly date = signal(this.today);
  readonly month = signal(this.today.slice(0, 7));
  readonly measure = signal<PerformanceMeasure>('FUEL_GALLONS');
  readonly tab = signal<PerformanceTab>('cumplimiento');
  readonly workers = signal<Worker[]>([]); readonly directoryError = signal('');
  readonly catalog = signal<Record<string, ShiftCode>>({});
  readonly names = computed(() => new Map([
    ...this.people().map(person => [person.workerId, vendorName(person.recordedName)] as const),
    ...this.workers().map(person => [person.id, vendorName(person.fullName)] as const)
  ]));
  readonly sellerOptions = computed(() => Array.from(this.names(), ([id, name]) => ({ id, name }))
    .sort((a, b) => a.name.localeCompare(b.name, 'es-CO')));
  readonly weekdays = WEEKDAYS;
  readonly scopeWorker = signal(''); readonly workedCode = signal(''); readonly effectiveRole = signal<'' | 'TITULAR' | 'APOYO'>('');
  readonly scenarioWeekday = signal(''); readonly scenarioPeriod = signal(''); readonly scenarioDayType = signal('');
  readonly explicitFrom = signal(HISTORY_START); readonly explicitTo = signal(this.today);
  readonly incentiveClose = signal<{ date: string; document: string } | null>(null);
  readonly incentiveDocument = computed(() => {
    const close = this.incentiveClose();
    if (this.mode() === 'dia' && close?.date === this.date()) return close.document;
    return this.workers().find(worker => worker.id === this.scopeWorker())?.document ?? '';
  });
  readonly incentiveMonth = computed(() => this.range()?.to.slice(0, 7) ?? this.month());
  readonly dayHasScope = computed(() => !!(this.workedCode().trim() || this.effectiveRole() || this.scenarioWeekday() || this.scenarioPeriod() || this.scenarioDayType()));
  readonly search = signal('');
  readonly excludedWorkers = signal<string[]>([]);
  readonly dialog = signal<'downloads' | null>(null);

  readonly shown = signal<PerformanceView | null>(null);
  readonly loading = signal(false);
  readonly error = signal('');
  readonly routeError = signal('');
  readonly fromJournal = signal(false);
  readonly journalDate = signal<string | null>(null);
  readonly selectedWorker = this.scopeWorker;
  readonly parametersOpen = signal(false);
  readonly historicalOpen = signal(false);
  readonly historyExporting = signal(false); readonly historyExportError = signal('');
  readonly closesOpen = signal(false);
  readonly incentivesOpen = signal(false);
  readonly exporting = signal(false);
  readonly exportError = signal('');
  /** Changes with every new answer, so the bars and rows come in again. */
  readonly version = signal(0);
  private readonly attempt = signal(0);

  readonly downloadDate = new FormControl('', { nonNullable: true });
  readonly downloadDateValue = toSignal(this.downloadDate.valueChanges, { initialValue: '' });
  readonly downloadError = computed(() => validDate(this.downloadDateValue())
    ? '' : 'Selecciona una fecha operativa para las descargas.');

  /** Request the full target month; the server marks future dates without prorating the target. */
  readonly range = computed<{ from: string; to: string } | null>(() => {
    switch (this.mode()) {
      case 'dia': return { from: this.date(), to: this.date() };
      case 'historial': return { from: this.explicitFrom(), to: this.today };
      case 'rango':
      case 'semana': return { from: this.explicitFrom(), to: this.explicitTo() };
      default:
        try {
          const range = monthRange(this.month());
          return range;
        } catch { return null; }
    }
  });
  readonly rangeError = computed(() => {
    const range = this.range();
    const issue = this.routeError() || (range ? performanceRangeError(range.from, range.to) : 'Selecciona un mes válido.');
    if (issue || !range) return issue;
    return this.mode() === 'semana' && Date.parse(range.to) - Date.parse(range.from) !== 6 * 86_400_000
      ? 'Selecciona siete días consecutivos para la semana.' : '';
  });
  readonly complianceQuery = computed(() => {
    const range = this.range(); if (!range || this.rangeError()) return null;
    return { ...range, measure: this.measure() };
  });
  readonly codeOptions = computed(() => [...new Set((this.shown()?.data.comparison.sellers ?? []).map(row => row.scenario.workedCode))].sort());
  readonly comparedRows = computed(() => (this.shown()?.data.comparison.sellers ?? []).filter(row => this.matchesScenario(row)));
  private readonly needsGeneralReport = computed(() => this.tab() !== 'cumplimiento');
  private readonly request = computed<PerformanceRequest | null>(() => {
    if (!this.needsGeneralReport()) return null;
    const range = this.range();
    if (this.rangeError() || !range) return null;
    return {
      query: { ...range, measure: this.measure(), outputScale: 3, ...(this.mode() === 'dia' ? { historicalReference: true } : {}) },
      mode: this.mode(), date: this.date(), attempt: this.attempt()
    };
  });

  readonly loadingFirst = computed(() => this.loading() && !this.shown());
  readonly busy = computed(() => this.loading() && !!this.shown());
  readonly unit = computed(() => unitText(this.shown()?.measure ?? this.measure()));
  readonly rangeLabel = computed(() => {
    const view = this.shown();
    return view ? dataRangeLabel(view.data.compliance.coverage) : null;
  });
  readonly dayLabel = computed(() => longDayLabel(this.shown()?.date ?? this.date()));
  readonly noCloses = computed(() => !this.shown()?.data.compliance.sellers.some(row => row.sales !== null));

  private readonly allViews = computed(() => {
    const view = this.shown();
    return view
      ? buildSellerViews(view.data.compliance.sellers.filter(row => (!this.scopeWorker() || row.workerId === this.scopeWorker()) && (!this.dayHasScope() || this.comparedRows().some(scenario => scenario.workerId === row.workerId))), this.comparedRows(), view.measure)
          .map(row => ({ ...row, name: this.name(row.workerId, row.name) })) : [];
  });
  readonly sellerViews = computed(() => this.allViews().filter(item => this.matches(item.name)));
  readonly chart = computed(() => {
    const shownIds = new Set(this.sellerViews().map(item => item.workerId));
    const chart = buildIndexChart(this.allViews());
    return { ...chart, bars: chart.bars.filter(bar => shownIds.has(bar.workerId)) };
  });
  private readonly day = computed(() => {
    const view = this.shown();
    return view && view.mode === 'dia'
      ? buildDaySales(view.data.compliance.sellers.filter(row => (!this.scopeWorker() || row.workerId === this.scopeWorker()) && (!this.workedCode() && !this.effectiveRole() || this.comparedRows().some(scenario => scenario.workerId === row.workerId))), this.comparedRows(), view.measure, view.resting.filter(row => !this.scopeWorker() || row.workerId === this.scopeWorker()))
      : { rows: [], total: '' };
  });
  readonly dayRows = computed(() => this.day().rows.filter(row => this.matches(row.name))
    .map(row => ({ ...row, name: this.name(row.workerId, row.name) })));
  readonly dayTotal = computed(() => this.day().total);
  readonly normalizedRows = computed(() => (this.shown()?.data.normalization.sellers ?? [])
    .filter(row => this.matchesScenario(row) && this.matches(row.recordedName) && !this.excludedWorkers().includes(row.workerId))
    .map(row => ({ ...row, recordedName: this.name(row.workerId, row.recordedName) })));
  readonly people = computed(() => this.shown()?.data.compliance.sellers ?? []);
  readonly noMatches = computed(() => this.search().trim() !== '' && !this.noCloses());

  /** Warning about data that is missing, written for the person who reads the page; pending dates fold inside it. */
  readonly notice = computed<PerformanceNotice | null>(() => {
    const view = this.shown();
    if (!view) return null;
    const dayStation = view.mode === 'dia' && this.tab() === 'estacion';
    const report = this.tab() === 'ajustado' ? view.data.normalization
      : dayStation ? view.data.compliance : view.data.comparison;
    const pending = report.coverage.filter(item => item.status === 'PENDING' || item.status === 'ABSENT');
    let title = '', text = '';
    if (dayStation && view.data.comparison.reason === 'NO_EQUIVALENT_HISTORICAL_BASELINE') {
      title = 'Sin referencia histórica equivalente.';
      text = 'Los cierres del día están disponibles, pero no hay cierres anteriores de un turno equivalente para compararlos con la estación.';
    } else if (!dayStation && report.availability === 'PARTIAL') {
      title = 'Resultado parcial.';
      text = plainReason(report.reason) || 'Faltan algunos datos, así que lo que ves puede cambiar.';
    } else if (!dayStation && report.availability === 'UNAVAILABLE') {
      title = 'Todavía no se puede calcular.';
      text = plainReason(report.reason) || 'Faltan datos para este período.';
    } else if (pending.length) {
      title = pending.length === 1 ? 'Hay 1 fecha sin confirmar.' : `Hay ${pending.length} fechas sin confirmar.`;
      text = 'Todavía no están procesadas o no tienen historial, así que no cuentan en lo que ves.';
    }
    return title ? { title, text, pending } : null;
  });

  constructor() {
    this.directory.list().pipe(takeUntilDestroyed()).subscribe({ next: rows => this.workers.set(rows), error: error => this.directoryError.set(this.message(error)) });
    inject(ShiftsScheduleService, { optional: true })?.getCatalog().pipe(takeUntilDestroyed()).subscribe({
      next: rows => this.catalog.set(Object.fromEntries(rows.map(row => [row.code, row]))),
      error: () => undefined
    });
    this.requests$.pipe(
      switchMap(request => request ? timer(FILTER_DELAY_MS).pipe(switchMap(() => this.load(request))) : of(null)),
      takeUntilDestroyed()
    ).subscribe(result => {
      this.loading.set(false);
      if (!result) { this.shown.set(null); return; }
      this.error.set(result.error);
      this.shown.set(result.data ? {
        data: result.data, mode: result.request.mode, measure: result.request.query.measure,
        date: result.request.date, resting: result.resting
      } : null);
      if (result.data) this.version.update(value => value + 1);
    });

    // Every change of a filter asks again; a new question cancels the one still on its way.
    effect(() => {
      const request = this.request();
      untracked(() => {
        this.error.set(''); this.exportError.set('');
        this.loading.set(request !== null);
        this.dialog.set(null);
        this.requests$.next(request);
      });
    });

    this.route.queryParamMap.pipe(takeUntilDestroyed()).subscribe(params => {
      const date = params.get('date');
      const valid = date !== null && validDate(date);
      this.mode.set(valid ? 'dia' : 'mes');
      if (valid) this.date.set(date);
      this.fromJournal.set(params.get('returnTo') === 'jornada' && valid);
      if (this.fromJournal()) {
        this.tab.set('estacion');
        this.closesOpen.set(true);
      }
      this.journalDate.set(this.fromJournal() ? date : null);
      this.routeError.set(date !== null && !valid ? 'La fecha de la jornada no es válida. Selecciona un período válido.' : '');
    });
  }

  setMode(mode: PerformanceMode): void {
    this.routeError.set('');
    // From a day to "Mes" the month of that day stays selected, so the person does not lose their place.
    const month = this.date().slice(0, 7);
    if (mode === 'mes' && this.mode() === 'dia' && this.monthOptions.some(option => option.value === month)) this.month.set(month);
    if (mode === 'dia') {
      this.scenarioWeekday.set('');
      this.scenarioPeriod.set('');
      this.scenarioDayType.set('');
    }
    if (mode === 'semana') {
      const end = new Date(this.date() + 'T00:00:00Z');
      if (Number.isFinite(end.getTime())) {
        this.explicitTo.set(this.date());
        end.setUTCDate(end.getUTCDate() - 6);
        this.explicitFrom.set(end.toISOString().slice(0, 10));
      }
    }
    this.mode.set(mode);
  }
  setDate(date: string): void { this.routeError.set(''); this.date.set(date); }
  setMonth(month: string): void { this.routeError.set(''); this.month.set(month); }
  setMeasure(measure: PerformanceMeasure): void { this.measure.set(measure); }
  setSearch(value: string): void { this.search.set(value); }
  selectTab(id: string): void {
    if (id !== 'cumplimiento' && this.mode() === 'semana') this.mode.set('rango');
    this.tab.set(id === 'ajustado' ? 'ajustado' : id === 'cumplimiento' ? 'cumplimiento' : 'estacion');
  }
  openClosingIncentive(document: string): void {
    this.incentiveClose.set({ date: this.date(), document });
    this.incentivesOpen.set(true);
  }
  selectWorker(worker: string): void {
    this.incentiveClose.set(null);
    this.scopeWorker.set(worker);
  }
  name(id: string, recorded?: string): string { return vendorName(recorded, this.names().get(id)); }
  toggleWorker(id: string): void {
    this.excludedWorkers.update(excluded => excluded.includes(id) ? excluded.filter(value => value !== id) : [...excluded, id]);
  }
  retry(): void { this.attempt.update(value => value + 1); }

  openDownloads(): void {
    const range = this.range();
    if (!this.downloadDate.value && this.mode() === 'dia' && range && range.from === range.to && validDate(range.from)) {
      this.downloadDate.setValue(range.from);
    }
    this.dialog.set('downloads');
  }

  reportSheets(): DataSheet[] {
    const view = this.shown(); if (!view) return [];
    const report = view.data;
    const comparison = this.comparedRows().filter(row => this.matches(row.recordedName));
    return [
      { name: 'Consulta', columns: ['Campo', 'Valor'], rows: Object.entries({ fuente: report.source, desde: report.compliance.window.from, hasta: report.compliance.window.to, observableHasta: report.asOf ?? null, unidad: report.unit, redondeo: report.roundingMode, escala: String(report.outputScale), vista: this.tab(), modo: view.mode, búsqueda: this.search(), vendedor: this.scopeWorker(), turno: this.workedCode(), rol: this.effectiveRole(), díaSemana: this.scenarioWeekday(), jornada: this.scenarioPeriod(), tipoDía: this.scenarioDayType(), alcance: 'Escenarios filtrados; población de referencia de la estación intacta. Decimales exactos como texto; nulo no equivale a cero.', excluidosNormalizacion: this.excludedWorkers().join(';') }) },
      { name: 'Cobertura', columns: ['Fecha', 'Estado'], rows: report.comparison.coverage.map(day => [day.date, coverageLabel(day.status)]) },
      ...scenarioSheets(report, comparison, this.normalizedRows())];
  }
  async exportReport(): Promise<void> {
    const view = this.shown(); if (!view || this.exporting() || this.loading()) return;
    const report = view.data, sheets = this.reportSheets();
    this.exporting.set(true); this.exportError.set('');
    try { saveBlob(await dataWorkbook(sheets), `rendimiento-${report.compliance.window.from}-${report.compliance.window.to}-${report.unit}.xlsx`); }
    catch (error) { this.exportError.set(getErrorMessage(error)); } finally { this.exporting.set(false); }
  }

  private matches(name: string): boolean {
    return normalize(name).includes(normalize(this.search()));
  }
  async exportHistory(): Promise<void> {
    const worker = this.selectedWorker(); if (!worker || this.historyExporting()) return;
    this.historyExporting.set(true); this.historyExportError.set('');
    try {
      const data = await firstValueFrom(this.details.history(worker));
      saveBlob(await dataWorkbook([
        { name: 'Consulta histórica', columns: ['Campo', 'Valor'], rows: [['Vendedor', this.name(worker)], ['Desde', data.periodFrom], ['Hasta', data.periodTo], ['Cierres', data.closedShifts.total], ['Titular', data.closedShifts.asHolder], ['Apoyo', data.closedShifts.asSupport]] },
        { name: 'Histórico por rol', columns: ['Día', 'Rol', 'Cierres', 'Promedio galones', 'Porcentaje equivalente'], rows: data.byWeekday.flatMap(day => [['Titular', day.asHolder] as const, ['Apoyo', day.asSupport] as const].map(([role, row]) => [this.weekdays.find(item => item.value === day.weekday)?.label ?? '', role, row.shifts, row.averageGallons, row.performancePercent])) },
        { name: 'Venta máxima', columns: ['Fecha', 'Código exacto', 'Galones'], rows: data.maxSale ? [[data.maxSale.date, data.maxSale.shiftCode, data.maxSale.gallons]] : [] }
      ]), `historico-${this.name(worker).replace(/[^\p{L}\p{N}]+/gu, '-').toLocaleLowerCase('es-CO')}.xlsx`);
    } catch (error) { this.historyExportError.set(this.message(error)); } finally { this.historyExporting.set(false); }
  }
  private matchesScenario(row: import('../../../shared/models/dtos/seller-performance.dto').ScenarioSale): boolean {
    return (!this.scopeWorker() || row.workerId === this.scopeWorker()) && (!this.workedCode().trim() || row.scenario.workedCode === this.workedCode().trim()) &&
      (!this.effectiveRole() || row.scenario.effectiveRole === this.effectiveRole()) && (!this.scenarioWeekday() || row.scenario.weekday === this.scenarioWeekday()) &&
      (!this.scenarioPeriod() || row.scenario.period === this.scenarioPeriod()) && (!this.scenarioDayType() || row.scenario.dayType === this.scenarioDayType());
  }

  /** Asks for the report and, for a single day, who rested that day. A failure to read the rest never hides the report. */
  private load(request: PerformanceRequest) {
    const resting$ = request.mode === 'dia'
      ? this.dayStaff.getStep(request.date).pipe(
        map(step => step.step1Status === 'CONFIRMED' ? step.resting.map(person => ({ workerId: person.workerId, name: person.fullName })) : []),
        catchError(() => of([] as { workerId: string; name: string }[])))
      : of([] as { workerId: string; name: string }[]);
    const report$ = defer(() => this.api.readReport(request.query)).pipe(
      map(data => ({ data: data as FullSellerPerformanceResponse | null, error: '' })),
      catchError((error: unknown) => of({ data: null as FullSellerPerformanceResponse | null, error: this.message(error) })));
    return forkJoin({ report: report$, resting: resting$ }).pipe(
      map(({ report, resting }) => ({ data: report.data, error: report.error, resting, request })));
  }

  private message(error: unknown): string {
    if (isApiError(error)) {
      if (error.status === 401) return 'La sesión ha caducado. Inicia sesión nuevamente.';
      if (error.status === 403) return 'Se requiere autorización de administrador para consultar el rendimiento.';
      if (error.status === 404) return 'La consulta de rendimiento no está disponible en este servidor.';
      if (error.status === 502) return 'No se pudieron leer las fuentes de rendimiento. Intenta de nuevo.';
    }
    return error instanceof Error ? error.message : 'No se pudo consultar el rendimiento.';
  }
}
