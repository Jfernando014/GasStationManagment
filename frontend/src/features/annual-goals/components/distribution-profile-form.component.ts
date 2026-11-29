import { ActionButtonDirective } from '../../../atomic-design/atoms/action-button/action-button.directive';
import { Component, DestroyRef, inject, output, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { SalesDistributionService, serializeDistributionProfile, DistributionProfileDraft } from '../../../core/services/sales-distribution.service';
import { WEEKDAYS } from '../../../shared/helpers/sales-statistics.helpers';
import { getErrorMessage } from '../../../shared/helpers/problem-details.helpers';

@Component({ selector: 'app-distribution-profile-form', standalone: true, imports: [ActionButtonDirective, FormsModule],
  styleUrl: '../pages/annual-goals-page.component.css', template: `
    <details class="jr-plegable"><summary>Registrar perfil de reparto aprobado</summary>
      <form class="ps-card" (ngSubmit)="save()">
        <p>Introduce todos los parámetros aprobados y su procedencia. No se crean porcentajes ni ventas históricas automáticamente. Cada perfil es un nuevo registro.</p>
        <label class="ps-campo">Nombre<input class="flat-input" name="profileName" [(ngModel)]="name" maxlength="100" required [disabled]="saving()"></label>
        <label class="ps-campo">Fuente y aprobación<input class="flat-input" name="profileSource" [(ngModel)]="source" maxlength="500" required [disabled]="saving()"></label>
        <label class="ps-campo">24 pesos horarios, de 00:00 a 23:00 (separados por punto y coma; decimales con punto o coma)
          <textarea class="flat-input" name="profileHourly" [(ngModel)]="hourly" required [disabled]="saving()"></textarea></label>
        <fieldset [disabled]="saving()"><legend>Galones históricos por día de semana aprobados como referencia del perfil</legend>
          @for (day of days; track day.value) { <label class="ps-campo">{{ day.label }}<input class="flat-input" [name]="'profileDay' + day.value" [attr.name]="'profileDay' + day.value" [(ngModel)]="daily[day.value]" inputmode="decimal" required></label> }
        </fieldset>
        <fieldset [disabled]="saving()"><legend>Participaciones entre 0 y 1; cada pareja debe sumar 1</legend>
          <label class="ps-campo">Titular oficial<input class="flat-input" name="profileTitular" [(ngModel)]="titular" required inputmode="decimal"></label>
          <label class="ps-campo">Apoyo oficial<input class="flat-input" name="profileSupport" [(ngModel)]="support" required inputmode="decimal"></label>
          <label class="ps-campo">Titular referencia<input class="flat-input" name="profileReferenceTitular" [(ngModel)]="referenceTitular" required inputmode="decimal"></label>
          <label class="ps-campo">Apoyo referencia<input class="flat-input" name="profileReferenceSupport" [(ngModel)]="referenceSupport" required inputmode="decimal"></label>
        </fieldset>
        <label class="ps-campo">Códigos de turnos de apoyo (separados por punto y coma; vacío si ninguno)<input class="flat-input" name="profileCodes" [(ngModel)]="codes" [disabled]="saving()"></label>
        <label><input type="checkbox" name="profileApproval" [(ngModel)]="approved" [disabled]="saving()"> Confirmo los parámetros y su aprobación.</label>
        <button type="submit" appButton variant="secondary" size="sm" [disabled]="saving() || !approved">{{ saving() ? 'GUARDANDO…' : 'REGISTRAR PERFIL' }}</button>
        @if (error()) { <p class="goals-error" role="alert">{{ error() }}</p> }
        @if (success()) { <p role="status">{{ success() }}</p> }
      </form>
    </details>` })
export class DistributionProfileFormComponent {
  private readonly api = inject(SalesDistributionService);
  private readonly destroyRef = inject(DestroyRef);
  readonly saved = output<void>();
  readonly days = WEEKDAYS;
  readonly saving = signal(false); readonly error = signal(''); readonly success = signal('');
  name = ''; source = ''; hourly = ''; daily: Record<string, string> = {};
  titular = ''; support = ''; referenceTitular = ''; referenceSupport = ''; codes = ''; approved = false;
  draft(): DistributionProfileDraft {
    return { name: this.name, source: this.source, hourlyWeights: this.hourly.split(';').map(value => value.trim()), historicalDailyGallons: this.daily,
      supportShiftCodes: this.codes.trim() ? this.codes.split(';').map(value => value.trim()) : [], titularShare: this.titular, supportShare: this.support,
      referenceTitularShare: this.referenceTitular, referenceSupportShare: this.referenceSupport };
  }
  save(): void {
    if (!this.approved || this.saving()) return;
    this.error.set(''); this.success.set('');
    const draft = this.draft();
    try { serializeDistributionProfile(draft); } catch (error) { this.error.set(error instanceof Error ? error.message : getErrorMessage(error)); return; }
    this.saving.set(true);
    this.api.create(draft).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => { this.saving.set(false); this.approved = false; this.success.set('Perfil persistido. Selecciónalo para calcular el reparto.'); this.saved.emit(); },
      error: error => { this.saving.set(false); this.approved = false; this.error.set(getErrorMessage(error)); }
    });
  }
}
