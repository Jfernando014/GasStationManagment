import { ActionButtonDirective } from '../../../atomic-design/atoms/action-button/action-button.directive';
import { Component, DestroyRef, effect, inject, input, output, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { SalesVendorCloseService } from '../../../core/services/sales-vendor-close.service';
import { exactJson, formatStatistics, signedDecimal, validDate } from '../../../shared/helpers/sales-statistics.helpers';
import { getErrorMessage } from '../../../shared/helpers/problem-details.helpers';
import { dataWorkbook } from '../../../shared/helpers/data-workbook.helpers';
import { saveBlob } from '../../../shared/helpers/file-download.helpers';
import { performanceAmount, vendorName } from '../helpers/performance-display';

interface RecordedProduct { sku: string; productName: string; category?: string; unitsSold: string; unitPrice?: string | null; totalAmount?: string | null }
interface RecordedClose { date: string; vendorDocument: string; vendorName: string; shiftName: string; pumpNumber?: string; realDiscrepancy: string; resultStatus: string; products?: RecordedProduct[] }

/** HU-47: read existing recorded close amounts as decimal text, never use catalog prices or name joins. */
@Component({ selector: 'app-daily-recorded-closes', standalone: true, imports: [ActionButtonDirective], template: `
  <section class="performance-card">
    @if (loading()) { <p role="status">Consultando cierres…</p> }
    @if (error()) { <p role="alert">{{ error() }}</p> }
    <div class="performance-table-scroll"><table class="ps-tabla table-cards" aria-label="Cierres y productos registrados"><thead><tr><th>Vendedor</th><th>Turno</th><th>Descuadre</th><th>Estado</th><th>Productos registrados</th></tr></thead>
      <tbody>@for (close of rows(); track close.vendorDocument + ':' + close.shiftName + ':' + close.pumpNumber) {
        <tr><td class="tc-title">{{ name(close.vendorName) }}
          <button appButton type="button" variant="ghost" size="sm" (click)="incentiveRequested.emit(close.vendorDocument)">Ver incentivos</button>
        </td><td data-label="Turno">{{ close.shiftName }}</td><td data-label="Descuadre">{{ money(close.realDiscrepancy) }}</td><td data-label="Estado">{{ status(close.resultStatus) }}</td>
          <td data-label="Productos">@for (product of close.products ?? []; track product.sku) { <p>{{ product.productName }} · {{ format(product.unitsSold) }} unidades · Precio {{ money(product.unitPrice ?? null) }} · Importe {{ money(product.totalAmount ?? null) }}</p> } @empty { <span>Sin detalle registrado.</span> }</td></tr>
      } @empty { <tr><td colspan="5">{{ loading() ? 'Consulta en curso' : error() ? 'Fuente no disponible' : 'Sin cierres registrados para esta fecha' }}</td></tr> }</tbody></table></div>
    <div class="performance-actions"><button appButton variant="secondary" size="sm" type="button" [disabled]="!rows().length || exporting()" (click)="export()">Exportar cierres (.xlsx)</button></div>
  </section>`, styleUrl: '../pages/performance-page.component.css' })
export class DailyRecordedClosesComponent {
  readonly date = input.required<string>();
  readonly incentiveRequested = output<string>();
  private readonly api = inject(SalesVendorCloseService); private readonly destroyRef = inject(DestroyRef);
  readonly rows = signal<RecordedClose[]>([]); readonly loading = signal(false); readonly error = signal(''); readonly exporting = signal(false);
  readonly format = formatStatistics;
  readonly name = vendorName;
  readonly money = (value: string | null) => performanceAmount(value, 'COP');
  status(value: string): string {
    return ({ OK: 'Cuadra', CUADRA: 'Cuadra', SOBRA: 'Sobrante', FALTA: 'Faltante' } as Record<string, string>)[value] ?? 'Por revisar';
  }
  constructor() {
    effect(onCleanup => {
      const date = this.date(); this.rows.set([]); this.error.set('');
      if (!validDate(date)) { this.error.set('Selecciona una fecha válida.'); return; }
      this.loading.set(true);
      const subscription = this.api.getVendorClosesDocument(date)
        .pipe(takeUntilDestroyed(this.destroyRef)).subscribe({ next: text => {
          try {
            const rows = exactJson(text) as RecordedClose[];
            if (!Array.isArray(rows) || rows.some(row => row.date !== date || !row.vendorDocument || !row.vendorName || !row.shiftName || !row.resultStatus || signedDecimal(row.realDiscrepancy) === null ||
              (row.products ?? []).some(product => !product.sku || !product.productName || signedDecimal(product.unitsSold) === null || (product.unitPrice != null && signedDecimal(product.unitPrice) === null) || (product.totalAmount != null && signedDecimal(product.totalAmount) === null)))) throw new Error('El contrato de cierres no contiene los valores esperados.');
            this.rows.set(rows);
          } catch (error) { this.error.set(getErrorMessage(error)); }
          this.loading.set(false);
        }, error: error => { this.error.set(getErrorMessage(error)); this.loading.set(false); } });
      onCleanup(() => subscription.unsubscribe());
    });
  }
  async export(): Promise<void> {
    const rows = this.rows(), date = this.date(); if (!rows.length || this.exporting()) return;
    this.exporting.set(true); this.error.set('');
    try { saveBlob(await dataWorkbook([
      { name: 'Consulta', columns: ['Campo', 'Valor'], rows: [['Fecha', date], ['Fuente', '/api/v1/sales/vendor-closes'], ['Precisión', 'Decimales como texto exacto. Vacío significa dato no registrado. Precios e importes del cierre.']] },
      { name: 'Cierres', columns: ['Documento', 'Nombre registrado', 'Turno', 'Surtidor', 'Descuadre COP', 'Estado'], rows: rows.map(row => [row.vendorDocument, row.vendorName, row.shiftName, row.pumpNumber ?? null, row.realDiscrepancy, row.resultStatus]) },
      { name: 'Productos', columns: ['Documento', 'Turno', 'Surtidor', 'SKU', 'Nombre registrado', 'Categoría registrada', 'Unidades', 'Precio registrado COP', 'Importe registrado COP'], rows: rows.flatMap(row => (row.products ?? []).map(product => [row.vendorDocument, row.shiftName, row.pumpNumber ?? null, product.sku, product.productName, product.category ?? null, product.unitsSold, product.unitPrice ?? null, product.totalAmount ?? null])) }
    ]), `cierres-registrados-${date}.xlsx`); }
    catch (error) { this.error.set(getErrorMessage(error)); } finally { this.exporting.set(false); }
  }
}
