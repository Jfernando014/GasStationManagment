import { Component, computed, effect, inject, input, output, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { catchError, merge, of, Subject, switchMap } from 'rxjs';
import { ActionButtonDirective } from '../../../atomic-design/atoms/action-button/action-button.directive';
import { PerformanceParametersService, PerformanceParameterRows } from '../../../core/services/performance-parameters.service';
import { PerformanceMeasure } from '../../../shared/models/dtos/seller-performance.dto';
import { ShiftCode } from '../../../shared/models/dtos/shift-catalog.dto';
import { dateRangeError } from '../../../shared/helpers/sales-statistics.helpers';
import { performanceDate, performanceFactor } from '../helpers/performance-display';

@Component({
  selector: 'app-performance-parameters',
  standalone: true,
  imports: [ActionButtonDirective, ReactiveFormsModule],
  styleUrl: '../pages/performance-page.component.css',
  templateUrl: './performance-parameters.component.html'
})
export class PerformanceParametersComponent {
  readonly from = input.required<string>();
  readonly to = input.required<string>();
  readonly measure = input<PerformanceMeasure>('FUEL_GALLONS');
  readonly catalog = input<Record<string, ShiftCode>>({});
  readonly historicalCodes = input<string[]>([]);
  readonly saved = output<void>();

  private readonly api = inject(PerformanceParametersService);
  private readonly requests = new Subject<{ from: string; to: string }>();
  readonly loading = signal(false);
  readonly saving = signal(false);
  readonly error = signal('');
  readonly success = signal('');
  readonly rows = signal<{ key: string; type: string; shift: string; category: string; from: string; to: string; value: string; source: string; actor: string }[]>([]);
  readonly codes = computed(() => [...new Set([...Object.keys(this.catalog()), ...this.historicalCodes()])].sort());
  readonly form = new FormGroup({
    kind: new FormControl<'multipliers' | 'classifications'>('multipliers', { nonNullable: true }),
    from: new FormControl('', { nonNullable: true }),
    to: new FormControl('', { nonNullable: true }),
    measure: new FormControl<PerformanceMeasure>('FUEL_GALLONS', { nonNullable: true }),
    value: new FormControl('', { nonNullable: true }),
    period: new FormControl('DAY', { nonNullable: true }),
    workedCode: new FormControl('', { nonNullable: true }),
    source: new FormControl('', { nonNullable: true, validators: Validators.required }),
    approved: new FormControl(false, { nonNullable: true })
  });

  constructor() {
    this.requests.pipe(
      switchMap(query => this.api.list(query.from, query.to).pipe(catchError(() => {
        this.error.set('No se pudieron consultar los parámetros.');
        return of(null);
      }))), takeUntilDestroyed()
    ).subscribe(data => { this.loading.set(false); if (data) this.display(data); });
    const fields = Object.entries(this.form.controls).filter(([name]) => name !== 'approved');
    merge(...fields.map(([, field]) => field.valueChanges)).pipe(takeUntilDestroyed())
      .subscribe(() => this.form.controls.approved.setValue(false, { emitEvent: false }));
    effect(() => {
      this.form.patchValue({ from: this.from(), to: this.to(), measure: this.measure(), approved: false }, { emitEvent: false });
      this.success.set('');
      this.load();
    });
  }

  shiftName(code: string): string { return this.catalog()[code]?.name || code; }

  load(): void {
    const { from, to } = this.form.getRawValue();
    const issue = dateRangeError(from, to);
    if (issue) { this.error.set(issue); return; }
    this.error.set('');
    this.rows.set([]);
    this.loading.set(true);
    this.requests.next({ from, to });
  }

  save(): void {
    const values = this.form.getRawValue();
    if (this.saving() || !values.approved) return;
    if (dateRangeError(values.from, values.to) || !values.source.trim()) {
      this.error.set('Revisa la vigencia y la procedencia.');
      return;
    }
    if (values.kind === 'classifications' && !values.workedCode) {
      this.error.set('Selecciona un turno para clasificar.');
      return;
    }
    const metadata: Record<string, string> = {
      from: values.from, to: values.to, source: values.source.trim(), period: values.period
    };
    if (values.kind === 'classifications') metadata['workedCode'] = values.workedCode;
    else { metadata['measure'] = values.measure; metadata['unit'] = 'DIMENSIONLESS'; }
    this.error.set('');
    this.success.set('');
    this.saving.set(true);
    this.form.disable({ emitEvent: false });
    const finish = () => {
      this.saving.set(false);
      this.form.enable({ emitEvent: false });
      this.form.controls.approved.setValue(false, { emitEvent: false });
    };
    try {
      this.api.register(values.kind, metadata, values.value).pipe(takeUntilDestroyed()).subscribe({
        next: () => { finish(); this.success.set('Revisión registrada.'); this.load(); this.saved.emit(); },
        error: () => { finish(); this.error.set('No se pudo registrar la revisión. Revisa el valor y su vigencia.'); }
      });
    } catch {
      finish();
      this.error.set('Revisa el valor y la vigencia del parámetro.');
    }
  }

  private display(data: PerformanceParameterRows): void {
    const period = (value: string) => value === 'DAY' ? 'Diurna' : 'Nocturna';
    this.rows.set((['multipliers', 'classifications'] as const).flatMap(type => data[type].map(row => ({
      key: type + row['id'],
      type: type === 'multipliers' ? 'Factor' : 'Clasificación',
      shift: row['worked_code'] ? this.shiftName(row['worked_code']) : period(row['period']),
      category: type === 'multipliers' ? row['measure'] === 'BASKET_COP' ? 'Canastilla' : 'Combustibles' : '—',
      from: performanceDate(row['date_from']), to: performanceDate(row['date_to']),
      value: type === 'classifications' ? period(row['period']) : performanceFactor(row['multiplier']),
      source: row['source'], actor: row['created_by']
    }))));
  }
}
