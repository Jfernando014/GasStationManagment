import { Component, computed, inject, signal } from '@angular/core';
import { ActionButtonDirective } from '../../../atomic-design/atoms/action-button/action-button.directive';
import { TabsComponent } from '../../../atomic-design/molecules/tabs/tabs.component';
import { ColorThemeService } from '../../../core/services/color-theme.service';
import { formatStatistics, weekday } from '../../../shared/helpers/sales-statistics.helpers';
import { StatisticsChartSeries, StatisticsTab } from '../../../shared/models/dtos/sales-statistics.dto';
import { StatisticsWorkspace } from '../statistics-workspace';
import { ShiftAveragesComponent } from '../components/shift-averages.component';
import { ScenariosComponent } from '../components/scenarios.component';
import { BasketStatisticsComponent } from '../components/basket-statistics.component';
import { CompetitionStatisticsComponent } from '../components/competition-statistics.component';
import { StatisticsDialogComponent } from '../components/statistics-dialog.component';
import { StatisticsChartComponent } from '../components/statistics-chart.component';
import { ObservationsEditorComponent } from '../components/observations-editor.component';
import { StatisticsBalanceComponent } from '../components/statistics-balance.component';
import { customerDate } from '../../customer-display';

@Component({ selector: 'app-statistics-page', standalone: true,
  imports: [ActionButtonDirective, TabsComponent, ShiftAveragesComponent, ScenariosComponent, BasketStatisticsComponent, CompetitionStatisticsComponent,
    StatisticsDialogComponent, StatisticsChartComponent, ObservationsEditorComponent, StatisticsBalanceComponent],
  providers: [StatisticsWorkspace], templateUrl: './statistics-page.component.html', styleUrls: ['../statistics.css', '../statistics-visuals.css']
})
export class StatisticsPageComponent {
  readonly workspace = inject(StatisticsWorkspace);
  private readonly colorTheme = inject(ColorThemeService, { optional: true });
  readonly format = formatStatistics;
  readonly dateLabel = customerDate;
  readonly tab = signal<StatisticsTab>('promedios');
  readonly basketIndicator = computed(() => this.tab() === 'canastas'
    ? this.workspace.basket()?.confirmedAmounts?.amount ?? this.workspace.basket()?.summary?.amount ?? null
    : this.workspace.totalBasket());
  readonly basketPeriod = computed(() => this.tab() === 'canastas'
    ? this.workspace.basket() : { from: this.workspace.from(), to: this.workspace.to() });
  readonly tabs: { id: StatisticsTab; label: string }[] = [
    { id: 'promedios', label: 'Promedios por turno' }, { id: 'escenarios', label: 'Escenarios' },
    { id: 'canastas', label: 'Lubricantes y otros' }, { id: 'competencia', label: 'Competencia' }
  ];
  readonly dialog = signal<'charts' | 'balance' | 'observations' | null>(null);
  readonly chartKind = signal<'bars' | 'lines'>('bars');
  readonly competitionPercent = signal(false);
  readonly chartUnit = computed(() => this.tab() === 'competencia' ? this.chartKind() === 'bars' && this.competitionPercent() ? '%' : 'COP / galón'
    : this.tab() === 'canastas' ? 'COP' : this.workspace.unit());
  readonly chartSource = computed(() => this.tab() === 'competencia' ? 'Sondeos registrados y precio vigente Bellavista' : this.tab() === 'canastas' ? 'Ventas históricas reales' : this.workspace.sourceLabel());
  readonly day = computed(() => this.workspace.averages()?.series.find(s => s.journey === 'DAY')?.average ?? null);
  readonly night = computed(() => this.workspace.averages()?.series.find(s => s.journey === 'NIGHT')?.average ?? null);
  readonly analysis = computed(() => this.tab() === 'promedios' ? this.workspace.averages() : this.tab() === 'escenarios' ? this.workspace.comparison() : null);
  readonly chartTitle = computed(() => `Visor Analítico · ${this.tabs.find(tab => tab.id === this.tab())?.label ?? 'Estadísticas'}`);
  private trendColor(id: string, index: number): string {
    const parts = id.split('/');
    const key = parts[0] === 'journey' ? (parts[1] === 'DAY' ? 'DIA' : 'NOCHE')
      : parts[0] === 'worked-code' ? parts[1] : null;
    return this.colorTheme?.theme().shifts.find(entry => entry.key === key && entry.customized)?.colorHex
      ?? (index % 2 ? '#0B192C' : '#0284C7');
  }
  readonly chartSeries = computed<StatisticsChartSeries[]>(() => {
    if (this.tab() === 'competencia') return this.chartKind() === 'bars'
      ? this.competitionPercent() ? this.workspace.competitionPercentBars() : this.workspace.competitionBars() : this.workspace.competitionLines();
    if (this.tab() === 'canastas') {
      const data = this.workspace.basket(); if (!data) return [];
      const series = [...(data.confirmedAmounts?.series ?? []), ...data.charts.series];
      return series.filter(s => s.chartType === (this.chartKind() === 'bars' ? 'BAR' : 'LINE') && s.metric === 'RECORDED_AMOUNT')
        .map((s, index) => ({
          label: s.label,
          color: this.colorTheme?.resolveWorkerColor({ workerId: s.workerId, name: s.label })?.background ?? (index % 2 ? '#0B192C' : '#0284C7'),
          points: s.points.map(p => ({ label: p.periodStart ?? p.key, value: p.value }))
        }));
    }
    if (this.tab() === 'promedios' && this.workspace.source() === 'historical') {
      const data = this.workspace.trends();
      if (data?.availability !== 'AVAILABLE') return [];
      return data.series.filter(s => s.chartType === (this.chartKind() === 'bars' ? 'BAR' : 'LINE'))
        .map((s, index) => ({ label: s.label,
          color: this.trendColor(s.id, index),
          points: s.points.map(p => ({ label: p.periodStart ?? p.key, value: p.value })) }));
    }
    const analysis = this.analysis();
    if (!analysis) return [];
    const shiftEntries = this.colorTheme?.theme().shifts ?? [];
    const customDay = shiftEntries.find(e => e.key === 'DIA' && e.customized)?.colorHex;
    const customNight = shiftEntries.find(e => e.key === 'NOCHE' && e.customized)?.colorHex;
    return analysis.series.filter(row => row.available && row.average !== null).map((row, index) => {
      const fallback = index === 0 ? '#0284C7' : '#0B192C';
      const color = row.journey === 'DAY' ? (customDay ?? fallback) : row.journey === 'NIGHT' ? (customNight ?? fallback) : fallback;
      return {
        label: row.label,
        color,
        points: this.chartKind() === 'bars' || this.workspace.source() === 'historical' ? [{ label: row.label, value: row.average! }]
          : this.workspace.selected().filter(point => point.journey === row.journey && (row.dayOfWeek === null || weekday(point.date) === row.dayOfWeek))
            .sort((a, b) => a.date.localeCompare(b.date)).map(point => ({ label: point.date, value: point.value }))
      };
    });
  });
}
