import { Component, computed, effect, inject, input, signal } from '@angular/core';
import { ActionButtonDirective } from '../../../atomic-design/atoms/action-button/action-button.directive';
import { AvatarComponent } from '../../../atomic-design/atoms/avatar/avatar.component';
import { PercentBarComponent } from '../../../atomic-design/atoms/percent-bar/percent-bar.component';
import { EmptyStateComponent } from '../../../atomic-design/molecules/empty-state/empty-state.component';
import { GoalCompliance, TargetPlanningService } from '../../../core/services/target-planning.service';
import { PerformanceQuery } from '../../../shared/models/dtos/seller-performance.dto';
import { dataWorkbook, DataSheet } from '../../../shared/helpers/data-workbook.helpers';
import { saveBlob } from '../../../shared/helpers/file-download.helpers';
import { complianceBarValue } from '../../../shared/helpers/seller-performance.helpers';
import { goalReason } from '../../annual-goals/components/goal-compliance.component';
import { coverageLabel, performanceAmount, performanceDate, performancePercent, vendorName } from '../helpers/performance-display';
import { PerformanceCoverageComponent } from './performance-coverage.component';

@Component({
  selector: 'app-approved-compliance',
  standalone: true,
  imports: [ActionButtonDirective, AvatarComponent, PercentBarComponent, EmptyStateComponent, PerformanceCoverageComponent],
  styleUrl: '../pages/performance-page.component.css',
  templateUrl: './approved-compliance.component.html'
})
export class ApprovedComplianceComponent {
  readonly query = input<Pick<PerformanceQuery, 'from' | 'to' | 'measure'> | null>(null);
  readonly seller = input('');
  readonly names = input<ReadonlyMap<string, string>>(new Map());
  private readonly api = inject(TargetPlanningService);
  private readonly retryCount = signal(0);
  readonly report = signal<GoalCompliance | null>(null);
  readonly loading = signal(false);
  readonly error = signal('');
  readonly exporting = signal(false);
  protected readonly amount = performanceAmount;
  protected readonly percent = performancePercent;
  protected readonly date = performanceDate;
  protected readonly reason = goalReason;
  protected readonly reportMessage = computed(() => {
    const report = this.report();
    const pending = report?.workers.filter(row => row.reason !== null) ?? [];
    return report?.reason === 'INCOMPLETE_OR_MISSING_TARGETS' && pending.length > 0
      && pending.every(row => row.approvedTarget !== null && row.reason === 'NO_RECORDED_SELLER_CLOSES')
      ? 'Las metas están registradas. Faltan cierres confirmados de algunos vendedores.' : goalReason(report?.reason ?? null);
  });
  protected readonly bar = complianceBarValue;
  protected readonly partial = computed(() => this.report()?.reason === 'INCOMPLETE_HISTORY');
  protected readonly rows = computed(() => {
    let rank = 0;
    return (this.report()?.workers ?? []).map(row => ({
      ...row, name: vendorName(undefined, this.names().get(row.workerId)), position: row.percent === null ? null : ++rank
    })).filter(row => !this.seller() || row.workerId === this.seller());
  });

  constructor() {
    effect(onCleanup => {
      const query = this.query();
      this.retryCount();
      this.report.set(null);
      this.error.set('');
      this.loading.set(!!query);
      if (!query) return;
      const category = query.measure === 'FUEL_GALLONS' ? 'FUEL_AGGREGATE' : 'BASKET';
      const request = this.api.compliance(query.from, query.to, category).subscribe({
        next: data => { this.report.set(data); this.loading.set(false); },
        error: () => { this.error.set('No se pudo consultar el cumplimiento.'); this.loading.set(false); }
      });
      onCleanup(() => request.unsubscribe());
    });
  }

  load(): void { this.retryCount.update(value => value + 1); }

  sheets(result: GoalCompliance): DataSheet[] {
    return [
      { name: 'Estación', columns: ['Desde', 'Hasta', 'Unidad', 'Ventas', 'Meta', 'Avance', 'Estado'], rows: [
        [result.from, result.to, result.unit === 'COP' ? 'COP' : 'Galones', result.global.sales, result.global.target, result.global.percent, goalReason(result.global.reason)]
      ] },
      { name: 'Ranking', columns: ['Posición', 'Vendedor', 'Ventas', 'Meta', 'Cumplimiento (%)', 'Estado'], rows:
        this.rows().map(row => [row.position, row.name, row.sales, row.approvedTarget, row.percent, goalReason(row.reason)]) },
      { name: 'Cobertura', columns: ['Fecha', 'Estado'], rows: result.coverage.map(day => [day.date, coverageLabel(day.status)]) }
    ];
  }

  async export(): Promise<void> {
    const data = this.report();
    if (!data || this.loading() || this.exporting()) return;
    this.exporting.set(true);
    try {
      saveBlob(await dataWorkbook(this.sheets(data)), 'ranking-' + data.from + '-' + data.to + '.xlsx');
    } catch {
      this.error.set('No se pudo generar la exportación del ranking.');
    } finally { this.exporting.set(false); }
  }
}
