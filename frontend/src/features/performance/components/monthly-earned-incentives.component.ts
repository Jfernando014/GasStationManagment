import { Component, DestroyRef, effect, inject, input, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { defer, Subject, takeUntil } from 'rxjs';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { PerformanceDetailsService } from '../../../core/services/performance-details.service';
import { CertifiedIncentives } from '../../../shared/models/dtos/performance-details.dto';
import { ActionButtonDirective } from '../../../atomic-design/atoms/action-button/action-button.directive';
import { coverageLabel, performanceAmount } from '../helpers/performance-display';
import { PerformanceCoverageComponent } from './performance-coverage.component';
import { getErrorMessage, isApiError } from '../../../shared/helpers/problem-details.helpers';
import { dataWorkbook, DataSheet } from '../../../shared/helpers/data-workbook.helpers';
import { customerDate } from '../../customer-display';
import { saveBlob } from '../../../shared/helpers/file-download.helpers';

/** Certified amounts for the exact vendor document; independent month/accumulated availability. */
@Component({
  selector: 'app-monthly-earned-incentives',
  standalone: true,
  imports: [FormsModule, ActionButtonDirective, PerformanceCoverageComponent],
  styleUrl: '../pages/performance-page.component.css',
  templateUrl: './monthly-earned-incentives.component.html'
})
export class MonthlyEarnedIncentivesComponent {
  readonly month = input.required<string>(); readonly vendorDocument = input(''); readonly date = input<string>();
  private readonly api = inject(PerformanceDetailsService); private readonly destroyRef = inject(DestroyRef); private readonly cancel$ = new Subject<void>();
  readonly result = signal<CertifiedIncentives | null>(null); readonly loading = signal(false); readonly error = signal(''); readonly exporting = signal(false);
  readonly dateLabel = customerDate;
  readonly amount = (value: string | null) => performanceAmount(value, 'COP'); selectedMonth = ''; document = '';
  constructor() { effect(() => { this.selectedMonth = this.month(); this.document = this.vendorDocument(); this.date(); this.invalidate(); if (this.document.trim()) this.load(); }, { allowSignalWrites: true }); }
  invalidate(): void { this.cancel$.next(); this.result.set(null); this.error.set(''); this.loading.set(false); }
  reason(reason: string | null): string {
    if (!reason) return 'Confirmado';
    if (reason === 'INCOMPLETE_SYNC') return 'Faltan jornadas cerradas o sincronizadas.';
    if (reason === 'UNRESOLVED_RULES') return 'Hay ventas pendientes de una regla vigente.';
    return 'Importe pendiente de verificar.';
  }
  coverage(data: CertifiedIncentives) {
    return data.coverage.map(day => ({ date: day.date, status: day.state }));
  }

  load(): void {
    this.invalidate(); if (!this.document.trim()) return; this.loading.set(true);
    const date = this.date();
    defer(() => date?.startsWith(this.selectedMonth + '-') ? this.api.incentives(this.selectedMonth, this.document.trim(), date)
      : this.api.incentives(this.selectedMonth, this.document.trim())).pipe(takeUntil(this.cancel$), takeUntilDestroyed(this.destroyRef)).subscribe({ next: data => { this.result.set(data); this.loading.set(false); }, error: error => { this.loading.set(false); this.error.set(isApiError(error) ? getErrorMessage(error) : error instanceof Error ? error.message : getErrorMessage(error)); } });
  }
  state(value: string): string { return value === 'COMPLETE' || value === 'AVAILABLE' ? 'Confirmado' : value === 'PARTIAL' ? 'Parcial' : 'Pendiente'; }
  sheets(data: CertifiedIncentives): DataSheet[] {
    return [
      { name: 'Consulta', columns: ['Campo', 'Valor'], rows: Object.entries({ mes: data.month, documento: data.vendorDocument, observableHasta: data.asOf, unidad: 'COP', fuente: 'Registro de incentivos', acumuladoDesde: data.accumulatedFrom }) },
      { name: 'Incentivos', columns: ['Alcance', 'Estado', 'Motivo', 'Importe COP'], rows: [
        ...(data.daily ? [[data.daily.date, this.state(data.daily.state), this.reason(data.daily.reason), data.daily.total]] : []),
        ['Mes', this.state(data.state), this.reason(data.reason), data.monthTotal], ['Acumulado', this.state(data.accumulatedState), this.reason(data.accumulatedReason), data.accumulatedTotal]] },
      { name: 'Cobertura', columns: ['Fecha', 'Estado'], rows: data.coverage.map(day => [day.date, coverageLabel(day.state)]) }
    ];
  }
  async export(): Promise<void> { const data = this.result(); if (!data || this.exporting()) return; this.exporting.set(true); try { saveBlob(await dataWorkbook(this.sheets(data)), `incentivos-${data.vendorDocument}-${data.month}.xlsx`); } catch (error) { this.error.set(error instanceof Error ? error.message : getErrorMessage(error)); } finally { this.exporting.set(false); } }
}
