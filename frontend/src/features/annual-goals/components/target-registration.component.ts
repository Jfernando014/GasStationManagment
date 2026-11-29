import { ActionButtonDirective } from '../../../atomic-design/atoms/action-button/action-button.directive';
import { Component, DestroyRef, computed, inject, input, output, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { SalesTargetsService } from '../../../core/services/sales-targets.service';
import { SalesTargetCategory, SalesTargetResponse } from '../../../shared/models/dtos/sales-target.dto';
import { decimalText, formatDecimal } from '../../../shared/helpers/sales-target.helpers';
import { getErrorMessage } from '../../../shared/helpers/problem-details.helpers';

@Component({ selector: 'app-target-registration', standalone: true, imports: [ActionButtonDirective, FormsModule],
  styleUrl: '../pages/annual-goals-page.component.css',
  template: `
    <details class="jr-plegable"><summary>Registrar metas mensuales y presupuesto anual de canastilla</summary>
      <form class="ps-card" #targetForm="ngForm" (ngSubmit)="save()">
        <p>Período seleccionado: {{ year() }}{{ period() === 'monthly' ? '-' + month().toString().padStart(2, '0') : ' · anual' }}.
          Cada categoría se registra por separado. No se prorratea el presupuesto anual.</p>
        <div class="goals-period-toolbar">
          <label class="ps-campo">Período<select name="targetPeriod" [ngModel]="period()" (ngModelChange)="period.set($event); reset()" [disabled]="saving()">
            <option value="monthly">Mes seleccionado</option><option value="annual">Año · canastilla</option></select></label>
          <label class="ps-campo">Categoría<select name="targetCategory" [ngModel]="category()" (ngModelChange)="category.set($event); reset()" [disabled]="saving() || period() === 'annual'">
            <option value="FUEL_AGGREGATE">Combustibles · galones</option><option value="BASKET">Canastilla · COP</option></select></label>
        </div>
        @if (existing(); as target) {
          <p role="status">Meta registrada: {{ format(target.value) }} {{ target.unit }}. Venta máxima: {{ format(target.maximumSale) }}. El contrato no permite editar ni eliminar.</p>
        } @else {
          <label class="ps-campo">Meta ({{ effectiveCategory() === 'BASKET' ? 'COP' : 'galones' }})<input class="flat-input" name="targetValue" [(ngModel)]="value" inputmode="decimal" required [disabled]="saving()"></label>
          <label class="ps-campo">Venta máxima {{ period() === 'monthly' ? '(opcional)' : '(obligatoria)' }}<input class="flat-input" name="targetMaximum" [(ngModel)]="maximum" inputmode="decimal" [disabled]="saving()"></label>
          <label><input type="checkbox" name="targetApproval" [(ngModel)]="approved" [disabled]="saving()"> Confirmo los valores aprobados. El registro quedará bloqueado para este período y categoría.</label>
          <button appButton variant="secondary" size="sm" type="submit" [disabled]="saving() || !approved || !valid()">{{ saving() ? 'GUARDANDO…' : 'REGISTRAR META' }}</button>
        }
        @if (error()) { <p class="goals-error" role="alert">{{ error() }}</p> }
        @if (success()) { <p role="status">{{ success() }}</p> }
      </form>
    </details>` })
export class TargetRegistrationComponent {
  readonly year = input.required<number>();
  readonly month = input.required<number>();
  readonly targets = input.required<SalesTargetResponse[]>();
  readonly saved = output<void>();
  private readonly api = inject(SalesTargetsService);
  private readonly destroyRef = inject(DestroyRef);
  readonly period = signal<'monthly' | 'annual'>('monthly');
  readonly category = signal<SalesTargetCategory>('FUEL_AGGREGATE');
  readonly effectiveCategory = computed(() => this.period() === 'annual' ? 'BASKET' : this.category());
  readonly existing = computed(() => this.targets().find(t => t.year === this.year() && t.month === (this.period() === 'monthly' ? this.month() : null) && t.category === this.effectiveCategory()) ?? null);
  readonly saving = signal(false);
  readonly error = signal('');
  readonly success = signal('');
  readonly format = formatDecimal;
  value = ''; maximum = ''; approved = false;
  reset(): void { this.value = ''; this.maximum = ''; this.approved = false; this.error.set(''); this.success.set(''); }
  valid(): boolean { return decimalText(this.value) !== null && (this.maximum.trim() === '' ? this.period() === 'monthly' : decimalText(this.maximum) !== null); }
  save(): void {
    if (!this.valid() || !this.approved || this.saving() || this.existing()) return;
    this.saving.set(true); this.error.set(''); this.success.set('');
    this.api.create({ year: this.year(), month: this.period() === 'monthly' ? this.month() : null,
      category: this.effectiveCategory(), unit: this.effectiveCategory() === 'BASKET' ? 'COP' : 'GALLONS', value: this.value, maximumSale: this.maximum })
      .pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
        next: () => { this.reset(); this.saving.set(false); this.success.set('Meta persistida.'); this.saved.emit(); },
        error: error => { this.saving.set(false); this.approved = false; this.error.set(getErrorMessage(error)); this.saved.emit(); }
      });
  }
}
