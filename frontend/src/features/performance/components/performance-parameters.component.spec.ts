import { TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { vi } from 'vitest';
import { PerformanceParametersComponent } from './performance-parameters.component';
import { PerformanceParametersService, PerformanceParameterRows } from '../../../core/services/performance-parameters.service';
import { WorkersService } from '../../../core/services/workers.service';
import { ApiError } from '../../../shared/models/api-error.model';

describe('Approved performance parameter administration',()=>{
  function setup(){
    const api={list:vi.fn().mockReturnValue(of<PerformanceParameterRows>({targets:[],multipliers:[],classifications:[]})),register:vi.fn().mockReturnValue(of({id:'1'}))};
    TestBed.configureTestingModule({imports:[PerformanceParametersComponent],providers:[{provide:PerformanceParametersService,useValue:api},{provide:WorkersService,useValue:{list:()=>of([])}}]});
    const fixture=TestBed.createComponent(PerformanceParametersComponent);fixture.componentRef.setInput('from','2026-08-01');fixture.componentRef.setInput('to','2026-08-31');fixture.detectChanges();return{api,fixture,page:fixture.componentInstance};
  }
  it('has no default approved value and requires explicit confirmation for the values submitted',()=>{
    const {page,api}=setup();expect(page.form.controls.value.value).toBe('');page.save();expect(api.register).not.toHaveBeenCalled();
    page.form.patchValue({workerId:'10000000-0000-0000-0000-000000000001',value:'123.123456789012',source:'Approved client decision test'});page.form.controls.approved.setValue(true);page.save();
    expect(api.register).toHaveBeenCalledWith('targets',expect.objectContaining({from:'2026-08-01',to:'2026-08-31',measure:'FUEL_GALLONS',unit:'GALLONS'}),'123.123456789012');expect(page.form.controls.approved.value).toBe(false);
  });
  it('invalidates confirmation when a parameter value changes',()=>{
    const{page}=setup();page.form.controls.approved.setValue(true);expect(page.form.controls.approved.value).toBe(true);page.form.controls.value.setValue('1.5');expect(page.form.controls.approved.value).toBe(false);
  });
  it('registers an exact custom code for all roles and resets approval after failure',()=>{
    const {page,api}=setup();
    page.form.patchValue({workerId:'10000000-0000-0000-0000-000000000001',workedCode:'CUSTOM-12H',value:'0',source:'Approved exact code'});page.form.controls.approved.setValue(true);
    api.register.mockReturnValueOnce(throwError(()=>new ApiError(409,{detail:'Revision conflict'})));page.save();
    expect(api.register).toHaveBeenCalledWith('targets',expect.objectContaining({workedCode:'CUSTOM-12H',workerId:'10000000-0000-0000-0000-000000000001'}),'0');
    expect(page.form.controls.approved.value).toBe(false);expect(page.form.enabled).toBe(true);expect(page.error()).toContain('Revision conflict');
  });
  it('prefills an explicit distribution proposal with its monthly window but requires a new source and approval before persistence',()=>{
    const{page,api,fixture}=setup(); page.form.controls.approved.setValue(true); page.form.controls.source.setValue('Old source');
    fixture.componentRef.setInput('proposedTarget',{workerId:'10000000-0000-0000-0000-000000000001',amount:'300.123456789012'}); fixture.detectChanges();
    expect(page.form.controls.value.value).toBe('300.123456789012'); expect(page.form.controls.source.value).toBe(''); expect(page.form.controls.approved.value).toBe(false);
    page.save(); expect(api.register).not.toHaveBeenCalled();
    page.form.controls.source.setValue('TEST explicit approval of monthly projection'); page.form.controls.approved.setValue(true); page.save();
    expect(api.register).toHaveBeenCalledWith('targets',expect.objectContaining({from:'2026-08-01',to:'2026-08-31',workerId:'10000000-0000-0000-0000-000000000001'}),'300.123456789012');
  });
  it('keeps source and validation errors visible instead of reporting a successful registration',()=>{
    const{page,api}=setup();api.register.mockReturnValue(throwError(()=>new ApiError(400,{detail:'Target unit must match measure'})));
    page.form.patchValue({value:'10',source:'Approved test'});page.form.controls.approved.setValue(true);page.save();expect(page.error()).toContain('Target unit');expect(page.success()).toBe('');expect(page.saving()).toBe(false);
  });
  it('displays PostgreSQL zero and small scientific decimals exactly in the revision history',()=>{
    const {page,api,fixture}=setup();
    const revision={id:'9007199254740993',worker_id:'10000000-0000-0000-0000-000000000001',date_from:'2026-08-01',date_to:'2026-08-31',unit:'GALLONS',source:'Approved test',created_by:'admin'};
    api.list.mockReturnValue(of({targets:[{...revision,amount:'0E-12'},{...revision,id:'9007199254740994',amount:'999999999999999999.123456789012'}],multipliers:[{...revision,period:'NIGHT',unit:'DIMENSIONLESS',multiplier:'1E-12'}],classifications:[]}));
    page.load();fixture.detectChanges();
    const history=fixture.nativeElement.querySelector('table').textContent;
    expect(history).toContain('0 GALLONS');expect(history).toContain('0,000000000001 DIMENSIONLESS');
    expect(history).toContain('999.999.999.999.999.999,123456789012');expect(history).toContain('9007199254740993');expect(history).not.toContain('0E-12');
  });
});
