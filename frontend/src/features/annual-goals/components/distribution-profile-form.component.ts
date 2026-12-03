import { ActionButtonDirective } from '../../../atomic-design/atoms/action-button/action-button.directive';
import { Component, DestroyRef, inject, input, output, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { SalesDistributionService, serializeDistributionProfile, DistributionProfileDraft, StoredDistributionProfile } from '../../../core/services/sales-distribution.service';
import { divideExact, WEEKDAYS } from '../../../shared/helpers/sales-statistics.helpers';
import { decimalText } from '../../../shared/helpers/sales-target.helpers';
import { ShiftsScheduleService } from '../../../core/services/shifts-schedule.service';
import { getErrorMessage } from '../../../shared/helpers/problem-details.helpers';
import { customerSource } from '../../customer-display';

@Component({ selector: 'app-distribution-profile-form', standalone: true, imports: [ActionButtonDirective, FormsModule],
  styleUrl: '../pages/annual-goals-page.component.css', template: `
    <section class="goals-profile-editor">
      @if (!editing()) {
        <div class="goals-actions"><button type="button" appButton variant="secondary" size="sm" (click)="begin()">{{ current() ? 'Preparar revisión del perfil' : 'Crear perfil de ponderación' }}</button></div>
      }
      @if (editing()) {
      <form class="goals-settings" (ngSubmit)="save()">
        <p class="goals-notice" role="status">La revisión se aplica desde el mes indicado hasta la siguiente publicación. Solo se admiten meses futuros posteriores a la última vigencia. Se conservan los perfiles históricos.</p>
        @if (current(); as profile) {
          <div class="goals-actions"><button type="button" appButton variant="secondary" size="sm" (click)="copy(profile)" [disabled]="saving()">Copiar parámetros vigentes</button></div>
        }
        <div class="goals-period-toolbar">
        <label class="ps-campo">Nombre<input class="flat-input" name="profileName" [(ngModel)]="name" maxlength="100" required [disabled]="saving()"></label>
        <label class="ps-campo">Procedencia<input class="flat-input" name="profileSource" [(ngModel)]="source" maxlength="500" required [disabled]="saving()"></label>
        <label class="ps-campo">Vigente desde<input class="flat-input" type="month" name="profileEffectiveFrom" [(ngModel)]="effectiveFromMonth" required [disabled]="saving()"></label>
        </div>
        <p class="ps-nota">Los pesos horarios distribuyen la referencia diaria entre las horas cubiertas. No son porcentajes y no necesitan sumar 100.</p>
        <fieldset [disabled]="saving()"><legend>Pesos por hora</legend><div class="goals-hours">
          @for (hour of hours; track hour) {
            <label class="ps-campo">{{ hour }}<input class="flat-input tnum" [name]="'profileHour' + $index" [(ngModel)]="hourly[$index]" inputmode="decimal" required></label>
          }
        </div></fieldset>
        <fieldset [disabled]="saving()"><legend>Galones de referencia por día</legend><div class="goals-values">
          @for (day of days; track day.value) { <label class="ps-campo">{{ day.label }}<input class="flat-input" [name]="'profileDay' + day.value" [attr.name]="'profileDay' + day.value" [(ngModel)]="daily[day.value]" inputmode="decimal" required></label> }
        </div></fieldset>
        <p class="ps-nota">Las referencias diarias modifican la proporción del presupuesto asignada a cada día de la semana; no cambian el total mensual.</p>
        <fieldset [disabled]="saving()"><legend>Participaciones · cada pareja suma 100 %</legend><div class="goals-values">
          <label class="ps-campo">Titular oficial (%)<input class="flat-input" name="profileTitular" [(ngModel)]="titular" required inputmode="decimal"></label>
          <label class="ps-campo">Apoyo oficial (%)<input class="flat-input" name="profileSupport" [(ngModel)]="support" required inputmode="decimal"></label>
          <label class="ps-campo">Titular de referencia (%)<input class="flat-input" name="profileReferenceTitular" [(ngModel)]="referenceTitular" required inputmode="decimal"></label>
          <label class="ps-campo">Apoyo de referencia (%)<input class="flat-input" name="profileReferenceSupport" [(ngModel)]="referenceSupport" required inputmode="decimal"></label>
        </div></fieldset>
        <fieldset [disabled]="saving()"><legend>Turnos de apoyo</legend><div class="goals-values">
          @for (shift of shifts(); track shift.code) {
            <label><input type="checkbox" [name]="'support-' + shift.code" [ngModel]="codes.has(shift.code)" (ngModelChange)="toggleCode(shift.code, $event)"> {{ shift.name }}</label>
          }
        </div></fieldset>
        <p class="ps-nota">Los turnos proceden de Personal. El reparto oficial y la referencia se normalizan entre quienes cubren cada hora.</p>
        <label><input type="checkbox" name="profileApproval" [(ngModel)]="approved" [disabled]="saving()"> Confirmo que este perfil debe quedar vigente.</label>
        <div class="goals-actions"><button type="submit" appButton variant="primary" size="sm" [disabled]="saving() || !approved || !effectiveFromMonth">{{ saving() ? 'Guardando…' : 'Publicar perfil' }}</button><button type="button" appButton variant="ghost" size="sm" [disabled]="saving()" (click)="editing.set(false)">Cerrar borrador</button></div>
        @if (error()) { <p class="goals-error" role="alert">{{ error() }}</p> }
        @if (success()) { <p role="status">{{ success() }}</p> }
      </form>
      }
    </section>` })
export class DistributionProfileFormComponent {
  private readonly api = inject(SalesDistributionService);
  private readonly destroyRef = inject(DestroyRef);
  readonly current = input<StoredDistributionProfile | null>(null);
  readonly saved = output<void>();
  readonly days = WEEKDAYS;
  readonly hours = Array.from({ length: 24 }, (_, hour) => String(hour).padStart(2, '0') + ':00');
  readonly shifts = signal<{ code: string; name: string }[]>([]);
  readonly saving = signal(false); readonly error = signal(''); readonly success = signal('');
  readonly editing = signal(false);
  name = ''; source = ''; hourly = this.hours.map(() => ''); daily: Record<string, string> = {};
  effectiveFromMonth = '';
  private copiedSource = '';
  private copiedName = '';
  titular = ''; support = ''; referenceTitular = ''; referenceSupport = ''; codes = new Set<string>(); approved = false;
  constructor() {
    inject(ShiftsScheduleService, { optional: true })?.getCatalog().pipe(takeUntilDestroyed()).subscribe({
      next: shifts => this.shifts.set(shifts.filter(shift => shift.role?.name === 'APOYO')),
      error: () => this.error.set('No se pudo consultar el catálogo de turnos.')
    });
  }
  toggleCode(code: string, selected: boolean): void {
    if (selected) this.codes.add(code); else this.codes.delete(code);
  }
  begin(): void {
    const current = this.current();
    if (current) this.copy(current);
    this.editing.set(true);
  }
  copy(row: StoredDistributionProfile): void {
    const profile = row.profile;
    this.copiedName = profile.name;
    this.copiedSource = profile.source;
    this.name = customerSource(profile.name);
    this.source = customerSource(profile.source);
    const percent = (value: string | undefined) => {
      if (!value) return '';
      const [whole, fraction = ''] = value.split('.');
      return decimalText((BigInt(whole) * 100n + BigInt(fraction.padEnd(2, '0').slice(0, 2))).toString()
        + (fraction.length > 2 ? '.' + fraction.slice(2) : '')) ?? '';
    };
    this.hourly = this.hours.map((_, index) => decimalText(profile.hourlyWeights?.[index] ?? '') ?? '');
    this.daily = Object.fromEntries(this.days.map(({ value }) =>
      [value, decimalText(profile.historicalDailyGallons?.[value] ?? '') ?? '']));
    this.titular = percent(profile.titularShare);
    this.support = percent(profile.supportShare);
    this.referenceTitular = percent(profile.referenceTitularShare);
    this.referenceSupport = percent(profile.referenceSupportShare);
    this.codes = new Set(profile.supportShiftCodes);
    this.approved = false;
  }
  draft(): DistributionProfileDraft {
    const fraction = (value: string) => {
      const normalized = decimalText(value);
      return normalized === null ? '' : (divideExact(normalized, '100', 14) ?? '').replace(/0+$/, '').replace(/\.$/, '');
    };
    return { name: this.name === customerSource(this.copiedName) ? this.copiedName : this.name,
      source: this.source === customerSource(this.copiedSource) ? this.copiedSource : this.source,
      effectiveFromMonth: this.effectiveFromMonth, hourlyWeights: this.hourly, historicalDailyGallons: this.daily,
      supportShiftCodes: [...this.codes], titularShare: fraction(this.titular), supportShare: fraction(this.support),
      referenceTitularShare: fraction(this.referenceTitular), referenceSupportShare: fraction(this.referenceSupport) };
  }
  save(): void {
    if (!this.approved || this.saving()) return;
    if (!this.effectiveFromMonth) { this.error.set('Selecciona un mes futuro de vigencia.'); return; }
    this.error.set(''); this.success.set('');
    const draft = this.draft();
    try { serializeDistributionProfile(draft); } catch { this.error.set('Revisa los pesos, los galones de referencia y que cada pareja de participaciones sume 100 %.'); return; }
    this.saving.set(true);
    this.api.create(draft).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => { this.saving.set(false); this.approved = false; this.success.set('Perfil persistido. Selecciónalo para calcular el reparto.'); this.saved.emit(); },
      error: error => { this.saving.set(false); this.approved = false; this.error.set(getErrorMessage(error)); }
    });
  }
}
