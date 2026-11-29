import { ActionButtonDirective } from '../../../atomic-design/atoms/action-button/action-button.directive';
import { Component, DestroyRef, effect, inject, input, output, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { catchError, merge, of, Subject, switchMap } from 'rxjs';
import { PerformanceParametersService, PerformanceParameterRows } from '../../../core/services/performance-parameters.service';
import { WorkersService } from '../../../core/services/workers.service';
import { Worker } from '../../../shared/models/dtos/worker.dto';
import { PerformanceMeasure } from '../../../shared/models/dtos/seller-performance.dto';
import { dateRangeError, decimal, formatStatistics } from '../../../shared/helpers/sales-statistics.helpers';
import { getErrorMessage } from '../../../shared/helpers/problem-details.helpers';

@Component({ selector: 'app-performance-parameters', standalone: true, imports: [ActionButtonDirective, ReactiveFormsModule],
  template: `
    <section class="parameter-panel"><h2>Parámetros aprobados de rendimiento</h2>
      <p>Registra únicamente valores aprobados con su procedencia. Cada guardado crea una revisión; se conserva el historial. No se calculan metas individuales desde el presupuesto global.</p>
      <form [formGroup]="form" (ngSubmit)="save()">
        <label>Tipo<select formControlName="kind"><option value="targets">Meta individual</option><option value="multipliers">Multiplicador por turno</option><option value="classifications">Clasificación histórica de código</option></select></label>
        <label>Desde<input type="date" formControlName="from"></label><label>Hasta<input type="date" formControlName="to"></label>
        @if (form.controls.kind.value !== 'classifications') {
          <label>Medida<select formControlName="measure"><option value="FUEL_GALLONS">Combustible · galones</option><option value="BASKET_COP">Canastilla · COP</option></select></label>
          <label>Valor aprobado<input formControlName="value" inputmode="decimal" autocomplete="off"></label>
          <span>Unidad: {{ form.controls.kind.value === 'multipliers' ? 'Adimensional (MULTIPLICACIÓN)' : form.controls.measure.value === 'FUEL_GALLONS' ? 'GALLONS' : 'COP' }}</span>
        }
        @if (form.controls.kind.value === 'targets') {
          <label>Vendedor<select formControlName="workerId"><option value="">Selecciona</option>@for (worker of workers(); track worker.id) { <option [value]="worker.id">{{ worker.fullName }} · {{ worker.document }}</option> }</select></label>
          <label>Código exacto de turno (opcional)<input formControlName="workedCode" maxlength="100" placeholder="Vacío: todos los códigos"></label>
        } @else {
          <label>Jornada<select formControlName="period"><option value="DAY">Día</option><option value="NIGHT">Noche</option></select></label>
        }
        @if (form.controls.kind.value === 'classifications') { <label>Código exacto trabajado<input formControlName="workedCode" maxlength="100" placeholder="Código registrado en el histórico"></label> }
        <label class="parameter-source">Procedencia / aprobación<input formControlName="source" maxlength="500" required placeholder="Acta, documento o decisión del cliente"></label>
        <label><input type="checkbox" formControlName="approved"> Confirmo que el valor y su vigencia están aprobados para este uso</label>
        <button type="submit" appButton variant="secondary" size="sm" [disabled]="saving() || !form.controls.approved.value">Registrar revisión aprobada</button>
        <button type="button" appButton variant="ghost" size="sm" [disabled]="saving()" (click)="load()">Consultar parámetros</button>
      </form>
      <p>Metas y multiplicadores se aplican al intervalo exacto. La clasificación tiene vigencia; los festivos se consultan en el calendario público de Colombia. El factor multiplica las ventas por jornada: no hay recargo festivo ni factor 1 implícitos.</p>
      <p>Una meta aprobada abarca todos los roles del vendedor y código: no crea una aprobación independiente por rol.</p>
      @if (error()) { <p role="alert">{{ error() }}</p> } @if (success()) { <p role="status">{{ success() }}</p> }
      @if (loading()) { <p role="status">Consultando revisiones…</p> }
      <div class="parameter-scroll"><table aria-label="Revisiones de parámetros de rendimiento"><thead><tr><th>Tipo / revisión</th><th>Identidad</th><th>Vigencia</th><th>Valor / unidad</th><th>Procedencia</th><th>Registrado por</th></tr></thead>
        <tbody>@for (row of rows(); track row.type + row.id) { <tr><td>{{ row.type }} #{{ row.id }}</td><td>{{ row.identity }}</td><td>{{ row.from }} a {{ row.to }}</td><td>{{ row.value }} {{ row.unit }}</td><td>{{ row.source }}</td><td>{{ row.actor }}</td></tr> } @empty { <tr><td colspan="6">Sin revisiones para las fechas consultadas.</td></tr> }</tbody>
      </table></div>
    </section>`, styles: [`:host{display:block;min-width:0}.parameter-panel{background:white;padding:16px;border-radius:12px;margin:12px 0}.parameter-panel p{margin:10px 0;font-size:13px}form{display:flex;flex-wrap:wrap;gap:12px;align-items:end}label{display:flex;flex-direction:column;gap:6px;font-size:13px}.parameter-source{flex:1;min-width:200px}input,select{padding:9px;border:1px solid #ccd5df;border-radius:7px;max-width:100%}.parameter-scroll{overflow:auto}table{border-collapse:collapse;width:100%;min-width:680px}td,th{padding:8px;border-bottom:1px solid #ddd;text-align:left;font-size:12px}[role=alert]{color:#b91c1c}`]
})
export class PerformanceParametersComponent {
  readonly from = input.required<string>(); readonly to = input.required<string>();
  readonly measure = input<PerformanceMeasure>('FUEL_GALLONS'); readonly saved = output<void>();
  readonly proposedTarget = input<{ workerId: string; amount: string } | null>(null);
  private readonly api = inject(PerformanceParametersService); private readonly directory = inject(WorkersService);
  private readonly destroyRef = inject(DestroyRef); private readonly requests = new Subject<{from:string;to:string}>();
  readonly workers = signal<Worker[]>([]); readonly loading = signal(false); readonly saving = signal(false);
  readonly error = signal(''); readonly success = signal(''); readonly rows = signal<{type:string;id:string;identity:string;from:string;to:string;value:string;unit:string;source:string;actor:string}[]>([]);
  readonly form = new FormGroup({ kind: new FormControl<'targets'|'multipliers'|'classifications'>('targets',{nonNullable:true}),
    from:new FormControl('',{nonNullable:true}),to:new FormControl('',{nonNullable:true}),measure:new FormControl<PerformanceMeasure>('FUEL_GALLONS',{nonNullable:true}),
    value:new FormControl('',{nonNullable:true}),workerId:new FormControl('',{nonNullable:true}),period:new FormControl('DAY',{nonNullable:true}),
    workedCode:new FormControl('',{nonNullable:true}),source:new FormControl('',{nonNullable:true,validators:Validators.required}),approved:new FormControl(false,{nonNullable:true}) });
  constructor() {
    this.requests.pipe(switchMap(query => this.api.list(query.from,query.to).pipe(catchError(error => { this.error.set(getErrorMessage(error)); return of(null); }))),takeUntilDestroyed()).subscribe(data=>{this.loading.set(false);if(data)this.display(data);});
    this.directory.list().pipe(takeUntilDestroyed()).subscribe({next: workers=>this.workers.set(workers),error:error=>this.error.set(getErrorMessage(error))});
    merge(...Object.entries(this.form.controls).filter(([name])=>name!=='approved').map(([,control])=>control.valueChanges)).pipe(takeUntilDestroyed()).subscribe(()=>this.form.controls.approved.setValue(false,{emitEvent:false}));
    effect(()=>{const proposal=this.proposedTarget();this.form.patchValue({from:this.from(),to:this.to(),measure:this.measure(),approved:false,...(proposal?{kind:'targets' as const,workerId:proposal.workerId,value:proposal.amount,source:''}:{})},{emitEvent:false});this.success.set('');this.load();},{allowSignalWrites:true});
  }
  load():void {const {from,to}=this.form.getRawValue();const error=dateRangeError(from,to);if(error){this.error.set(error);return;}this.error.set('');this.rows.set([]);this.loading.set(true);this.requests.next({from,to});}
  save():void {
    if(this.saving()||!this.form.controls.approved.value)return;
    const values=this.form.getRawValue(); if(dateRangeError(values.from,values.to)||!values.source.trim()){this.error.set('Revisa fechas y procedencia.');return;}
    const metadata:Record<string,string>={from:values.from,to:values.to,source:values.source.trim()};
    if(values.kind==='classifications'){metadata['workedCode']=values.workedCode.trim();metadata['period']=values.period;}
    else {metadata['measure']=values.measure;metadata['unit']=values.kind==='multipliers'?'DIMENSIONLESS':values.measure==='FUEL_GALLONS'?'GALLONS':'COP';metadata[values.kind==='targets'?'workerId':'period']=values.kind==='targets'?values.workerId:values.period;if(values.kind==='targets'&&values.workedCode.trim())metadata['workedCode']=values.workedCode.trim();}
    this.error.set('');this.success.set('');this.saving.set(true);this.form.disable({emitEvent:false});
    const finish=()=>{this.saving.set(false);this.form.enable({emitEvent:false});this.form.controls.approved.setValue(false,{emitEvent:false});};
    try {this.api.register(values.kind,metadata,values.value).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({next:()=>{finish();this.success.set('Revisión aprobada registrada. Consulta recalculada con los parámetros aplicables.');this.load();this.saved.emit();},error:error=>{finish();this.error.set(getErrorMessage(error));}});}
    catch(error){finish();this.error.set(error instanceof Error?error.message:getErrorMessage(error));}
  }
  private display(data:PerformanceParameterRows):void {
    this.rows.set((['targets','multipliers','classifications'] as const).flatMap(type=>data[type].map(row=>({type,id:row['id'],identity:type==='targets'?`${row['worker_id']} · ${row['worked_code']??'Todos los códigos'} · Todos los roles`:row['worked_code']??row['period'],from:row['date_from'],to:row['date_to'],value:type==='classifications'?row['period']:formatStatistics(decimal(row['amount']??row['multiplier'])),unit:row['unit']??'',source:row['source'],actor:row['created_by']}))));
  }
}
