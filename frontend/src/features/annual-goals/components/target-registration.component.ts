import { ActionButtonDirective } from '../../../atomic-design/atoms/action-button/action-button.directive';
import { Component, DestroyRef, computed, effect, inject, input, output, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { SalesTargetsService } from '../../../core/services/sales-targets.service';
import { SalesTargetCategory, SalesTargetResponse } from '../../../shared/models/dtos/sales-target.dto';
import { decimalText, formatDecimal } from '../../../shared/helpers/sales-target.helpers';
import { goalError as getErrorMessage } from '../goal-errors';

@Component({ selector: 'app-target-registration', standalone: true, imports: [ActionButtonDirective, FormsModule],
  styleUrl: '../pages/annual-goals-page.component.css',
  template: `
    <details class="jr-plegable"><summary>Registrar y revisar metas anuales y mensuales</summary>
      <form class="ps-card" #targetForm="ngForm" (ngSubmit)="save()">
        <p>Período seleccionado: {{ year() }}{{ period() === 'monthly' ? '-' + month().toString().padStart(2, '0') : ' · anual' }}.
          Cada categoría se registra por separado. No se prorratea el presupuesto anual.</p>
        <div class="goals-period-toolbar">
          <label class="ps-campo">Período<select class="flat-select" name="targetPeriod" [ngModel]="period()" (ngModelChange)="period.set($event); reset()" [disabled]="saving()">
            <option value="monthly">Mes seleccionado</option><option value="annual">Año seleccionado</option></select></label>
          <label class="ps-campo">Categoría<select class="flat-select" name="targetCategory" [ngModel]="category()" (ngModelChange)="category.set($event); reset()" [disabled]="saving()">
            <option value="FUEL_AGGREGATE">Combustibles · galones</option><option value="BASKET">Canastilla · COP</option></select></label>
        </div>
        @if (existing(); as target) {
          <p role="status">Meta registrada: {{ format(target.value) }} {{ target.unit }}. Revisión {{ target.revision ?? 'no disponible' }}. Las metas individuales aprobadas se conservan.</p>
          <button appButton variant="ghost" size="sm" type="button" (click)="history()">CONSULTAR REVISIONES</button>
        }
        @if (!existing() || existing()?.revision !== undefined) {
          <label class="ps-campo">Meta ({{ effectiveCategory() === 'BASKET' ? 'COP' : 'galones' }})<input class="flat-input" name="targetValue" [(ngModel)]="value" (ngModelChange)="approved = false" inputmode="decimal" required [disabled]="saving()"></label>
          <label class="ps-campo">Venta máxima {{ period() === 'monthly' ? '(opcional)' : '(obligatoria)' }}<input class="flat-input" name="targetMaximum" [(ngModel)]="maximum" (ngModelChange)="approved = false" inputmode="decimal" [disabled]="saving()"></label>
          @if (existing()) { <label class="ps-campo">Motivo<input class="flat-input" name="reason" [(ngModel)]="reason" (ngModelChange)="approved = false" maxlength="500" [disabled]="saving()"></label> }
          <label><input type="checkbox" name="targetApproval" [(ngModel)]="approved" [disabled]="saving()"> Confirmo los valores para este período y categoría.</label>
          <button appButton variant="secondary" size="sm" type="submit" [disabled]="saving() || blocked() || !approved || !valid() || (!!existing() && !reason.trim())">{{ saving() ? 'GUARDANDO…' : existing() ? 'GUARDAR REVISIÓN' : 'REGISTRAR META' }}</button>
        }
        @if (historyLoaded()) { <div class="rs-tabla-wrap"><table class="ps-tabla"><thead><tr><th>Revisión</th><th>Anterior / nueva</th><th>Máximo anterior / nuevo</th><th>Motivo</th><th>Autor / fecha</th></tr></thead><tbody>
          @for (row of revisions(); track row.revision) { <tr><td>{{ row.revision }}</td><td>{{ format(row.previousValue) }} / {{ format(row.value) }}</td><td>{{ format(row.previousMaximum) }} / {{ format(row.maximum) }}</td><td>{{ row.reason }}</td><td>{{ row.actor }} · {{ row.changedAt }}</td></tr> } @empty { <tr><td colspan="5">Sin revisiones de valores.</td></tr> }
        </tbody></table></div> }
        @if (error()) { <p class="goals-error" role="alert">{{ error() }}</p> }
        @if (success()) { <p role="status">{{ success() }}</p> }
      </form>
    </details>` })
export class TargetRegistrationComponent {
  readonly year = input.required<number>();
  readonly month = input.required<number>();
  readonly targets = input.required<SalesTargetResponse[]>();
  readonly saved = output<void>();
  readonly failed = output<string>();
  readonly blocked = input(false); readonly busyChange = output<boolean>();
  private readonly api = inject(SalesTargetsService);
  private readonly destroyRef = inject(DestroyRef);
  readonly period = signal<'monthly' | 'annual'>('monthly');
  readonly category = signal<SalesTargetCategory>('FUEL_AGGREGATE');
  readonly effectiveCategory = computed(() => this.category());
  readonly existing = computed(() => this.targets().find(t => t.year === this.year() && t.month === (this.period() === 'monthly' ? this.month() : null) && t.category === this.effectiveCategory()) ?? null);
  readonly saving = signal(false);
  readonly error = signal('');
  readonly success = signal('');
  readonly format = formatDecimal;
  readonly revisions = signal<{ revision: string; previousValue: string; value: string; previousMaximum: string | null; maximum: string | null; actor: string; reason: string; changedAt: string }[]>([]);
  readonly historyLoaded = signal(false);
  value = ''; maximum = ''; reason = ''; approved = false;
  constructor() { effect(() => { const target = this.existing(); this.reset(); if (target) { this.value = target.value; this.maximum = target.maximumSale ?? ''; } }, { allowSignalWrites: true }); }
  history(): void {
    const target = this.existing(); if (!target) return;
    this.error.set(''); this.historyLoaded.set(false);
    this.api.revisions(target.id).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({ next: rows => { if (this.existing()?.id === target.id) { this.revisions.set(rows); this.historyLoaded.set(true); } }, error: error => this.error.set(getErrorMessage(error)) });
  }
  reset(): void { this.historyLoaded.set(false); this.revisions.set([]); this.reason = ''; this.value = ''; this.maximum = ''; this.approved = false; this.error.set(''); this.success.set(''); }
  valid(): boolean { return decimalText(this.value) !== null && (this.maximum.trim() === '' ? this.period() === 'monthly' : decimalText(this.maximum) !== null); }
  save(): void {
    if (!this.valid() || !this.approved || this.saving() || this.blocked()) return;
    const target = this.existing(); if (target && (target.revision === undefined || !this.reason.trim() || this.reason.trim().length > 500)) return;
    this.saving.set(true); this.busyChange.emit(true); this.error.set(''); this.success.set('');
    const request = target ? this.api.update(target, this.value, this.maximum, this.reason) : this.api.create({ year: this.year(), month: this.period() === 'monthly' ? this.month() : null,
      category: this.effectiveCategory(), unit: this.effectiveCategory() === 'BASKET' ? 'COP' : 'GALLONS', value: this.value, maximumSale: this.maximum });
    request.pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
        next: () => { this.reset(); this.saving.set(false); this.busyChange.emit(false); this.success.set('Meta persistida.'); this.saved.emit(); },
        error: error => { this.saving.set(false); this.busyChange.emit(false); this.approved = false; this.error.set(getErrorMessage(error)); this.failed.emit(getErrorMessage(error) + ' Consulta la revisión vigente antes de volver a guardar.'); }
      });
  }
}
