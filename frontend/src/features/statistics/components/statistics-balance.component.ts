import { Component, computed, DestroyRef, effect, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActionButtonDirective } from '../../../atomic-design/atoms/action-button/action-button.directive';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { catchError, firstValueFrom, forkJoin, map, of } from 'rxjs';
import { SalesStatisticsService, OperationalStatisticsBalance } from '../../../core/services/sales-statistics.service';
import { addExact, formatStatistics, localDate, monthRange } from '../../../shared/helpers/sales-statistics.helpers';
import { getErrorMessage } from '../../../shared/helpers/problem-details.helpers';
import { StatisticsWorkspace } from '../statistics-workspace';
import { buildStatisticsBalance } from '../statistics-balance';
import { BasketStatisticsResponse } from '../../../shared/models/dtos/basket-statistics.dto';
import { DailyDownloadService } from '../../../core/services/daily-download.service';
import { getDownloadErrorMessage, saveBlob } from '../../../shared/helpers/file-download.helpers';

@Component({ selector: 'app-statistics-balance', standalone: true, imports: [FormsModule, ActionButtonDirective],
  templateUrl: './statistics-balance.component.html', styleUrls: ['../statistics.css', '../statistics-visuals.css'] })
export class StatisticsBalanceComponent {
  readonly workspace = inject(StatisticsWorkspace);
  private readonly api = inject(SalesStatisticsService);
  private readonly downloads = inject(DailyDownloadService);
  private readonly destroyRef = inject(DestroyRef);
  readonly month = signal(localDate().slice(0, 7));
  readonly loading = signal(false);
  readonly operationalData = signal<OperationalStatisticsBalance | null>(null);
  readonly operationalError = signal('');
  readonly operationalChecking = signal(false);
  readonly operationalLoading = signal(false);
  readonly error = signal('');
  readonly success = signal('');
  readonly checking = signal(false);
  readonly basketWarning = signal('');
  private readonly periodBasket = signal<BasketStatisticsResponse | null>(null);
  readonly format = formatStatistics;
  readonly periods = computed(() => {
    const now = new Date();
    return [...new Set([this.month(), ...Array.from({ length: 12 }, (_, index) => localDate(new Date(now.getFullYear(), now.getMonth() - index, 1)).slice(0, 7)),
      ...this.workspace.selected().map(row => row.date.slice(0, 7)), ...(this.workspace.basket() ? [this.workspace.basket()!.from.slice(0, 7)] : [])])].sort().reverse();
  });
  readonly observations = computed(() => (this.workspace.source() === 'historical' ? this.workspace.selected() : this.workspace.observations()).filter(row => row.date.startsWith(this.month())));
  readonly dates = computed(() => {
    const month = monthRange(this.month());
    if (this.workspace.source() !== 'historical' || this.workspace.from() > month.to || this.workspace.to() < month.from) return month;
    return { from: this.workspace.from() > month.from ? this.workspace.from() : month.from,
      to: this.workspace.to() < month.to ? this.workspace.to() : month.to };
  });
  readonly realBasket = computed(() => { const data = this.periodBasket(); return data?.from.slice(0, 7) === this.month() ? data : null; });
  readonly basketAmount = computed(() => this.realBasket()?.confirmedAmounts?.amount ?? this.realBasket()?.summary?.amount ?? null);
  readonly available = computed(() => this.observations().length > 0 || this.basketAmount() !== null || this.realBasket()?.charts.availability === 'AVAILABLE');
  readonly total = computed(() => this.observations().length ? this.observations().reduce((sum, row) => addExact(sum, row.value), '0') : null);
  readonly slides = [
    { title: 'Resumen y procedencia', label: '1. Resumen', description: 'Totales de las observaciones disponibles y fuente de datos.' },
    { title: 'Escenarios equivalentes', label: '2. Análisis operativo', description: 'Promedios por escenario, sin mezclar turnos y categorías.' },
    { title: 'Ventas de canastilla', label: '3. Canastilla', description: 'Importes históricos registrados y cobertura disponible.' },
    { title: 'Disponibilidad de fuentes', label: '4. Fuentes y límites', description: 'Identifica parámetros o fuentes faltantes sin sustituirlos por datos simulados.' }
  ];
  async exportOperational(): Promise<void> {
    if (this.operationalLoading()) return;
    const dates = this.dates(); this.operationalLoading.set(true); this.error.set(''); this.success.set('');
    try {
      const file = await firstValueFrom(this.downloads.downloadOperationalBalance(dates.from, dates.to).pipe(takeUntilDestroyed(this.destroyRef)));
      saveBlob(file.content, file.fileName); this.success.set('Balance operativo descargado desde el servidor con los datos registrados del período.');
    } catch (error) { this.error.set(getDownloadErrorMessage(error)); } finally { this.operationalLoading.set(false); }
  }
  constructor() {
    effect(onCleanup => {
      const dates = this.dates();
      this.operationalData.set(null); this.operationalError.set(''); this.operationalChecking.set(true);
      const subscription = this.api.balance(dates.from, dates.to).subscribe({
        next: data => { this.operationalData.set(data); this.operationalChecking.set(false); },
        error: (error: unknown) => { this.operationalError.set(getErrorMessage(error)); this.operationalChecking.set(false); }
      });
      onCleanup(() => subscription.unsubscribe());
    });
    effect(onCleanup => {
      const dates = this.dates(), current = this.workspace.basket();
      this.basketWarning.set(''); this.periodBasket.set(null);
      if (current?.from === dates.from && current.to === dates.to) { this.periodBasket.set(current); this.checking.set(false); return; }
      this.checking.set(true);
      const subscription = this.api.basket(dates.from, dates.to).subscribe({
        next: result => { this.periodBasket.set(result); this.checking.set(false); },
        error: (error: unknown) => { this.basketWarning.set(getErrorMessage(error)); this.checking.set(false); }
      });
      onCleanup(() => subscription.unsubscribe());
    });
  }
  label(month: string): string { return new Intl.DateTimeFormat('es-CO', { month: 'long', year: 'numeric' }).format(new Date(Number(month.slice(0, 4)), Number(month.slice(5)) - 1, 1)); }
  async export(): Promise<void> {
    if (!this.available() || this.loading()) return;
    this.loading.set(true); this.error.set(''); this.success.set('');
    const month = this.month(), dates = this.dates();
    const sales = { ...dates, category: this.workspace.category(), outputScale: 2, observations: this.observations().map(row => ({ ...row })) };
    try {
      const result = await firstValueFrom(forkJoin({
        averages: sales.observations.length ? this.workspace.source() === 'historical' ? this.api.historical(sales).pipe(map(report => {
          if (!report.analysis || report.availability === 'UNAVAILABLE') throw new Error('El histórico del balance dejó de estar disponible. Consulta nuevamente.');
          return report.analysis;
        })) : this.api.averages(sales) : of(null),
        basket: this.realBasket() ? of(this.realBasket()) : this.api.basket(dates.from, dates.to).pipe(catchError(() => of(null)))
      }).pipe(takeUntilDestroyed(this.destroyRef)));
      const presentation = await buildStatisticsBalance({ month, sales, ...result });
      await presentation.writeFile({ fileName: 'Balance_Estadisticas_Bellavista_' + month + '.pptx', compression: true });
      this.success.set('Presentación generada con cuatro diapositivas y procedencia explícita de los datos.');
    } catch (error: unknown) { this.error.set(getErrorMessage(error)); }
    finally { this.loading.set(false); }
  }
}
