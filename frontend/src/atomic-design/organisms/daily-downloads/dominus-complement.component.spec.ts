import { TestBed } from '@angular/core/testing';
import { of, Subject, throwError } from 'rxjs';
import { vi } from 'vitest';
import { DominusComplementComponent } from './dominus-complement.component';
import { DailyDownloadService } from '../../../core/services/daily-download.service';
import { ApiError } from '../../../shared/models/api-error.model';
import { DownloadedFile } from '../../../shared/models/daily-download.model';

describe('Dominus complement form',()=>{
  function setup(){const api={downloadDominusComplement:vi.fn().mockReturnValue(of({fileName:'dominus-2026-10-24-complemento.pdf',content:new Blob(['%PDF-'],{type:'application/pdf'})}))};TestBed.configureTestingModule({imports:[DominusComplementComponent],providers:[{provide:DailyDownloadService,useValue:api}]});const fixture=TestBed.createComponent(DominusComplementComponent);fixture.componentRef.setInput('date','2026-10-24');fixture.detectChanges();return{fixture,page:fixture.componentInstance,api};}
  afterEach(()=>vi.restoreAllMocks());
  it('requires an original PDF and leaves money blank for explicit entry',()=>{const{page,api}=setup();page.generate();expect(page.error()).toContain('PDF original');expect(api.downloadDominusComplement).not.toHaveBeenCalled();expect(page.draft.sections['dailyBalance'].amounts['dailyCash']).toBe('');});
  it('saves the returned PDF and disables duplicate requests until completion',()=>{
    const{page,api}=setup(),pending=new Subject<DownloadedFile>();api.downloadDominusComplement.mockReturnValue(pending);page.file=new File(['%PDF-'],'original.pdf',{type:'application/pdf'});URL.createObjectURL=vi.fn(()=> 'blob:test');URL.revokeObjectURL=vi.fn();const click=vi.spyOn(HTMLAnchorElement.prototype,'click').mockImplementation(()=>undefined);
    page.generate();page.generate();expect(api.downloadDominusComplement).toHaveBeenCalledTimes(1);expect(page.busy()).toBe(true);pending.next({content:new Blob(['%PDF-']),fileName:'result.pdf'});pending.complete();expect(click).toHaveBeenCalledOnce();expect(page.success()).toContain('descargado');expect(page.busy()).toBe(false);
  });
  it('shows server rejection and permits retry without claiming a successful download',()=>{
    const{page,api}=setup();page.file=new File(['%PDF-'],'original.pdf',{type:'application/pdf'});api.downloadDominusComplement.mockReturnValue(throwError(()=>new ApiError(422,{})));page.generate();expect(page.error()).toContain('no cabe');expect(page.success()).toBe('');expect(page.busy()).toBe(false);
  });
  it('cancels the HTTP request when its editor is closed',()=>{const{fixture,page,api}=setup(),pending=new Subject<DownloadedFile>();api.downloadDominusComplement.mockReturnValue(pending);page.file=new File(['%PDF-'],'original.pdf',{type:'application/pdf'});page.generate();expect(pending.observed).toBe(true);fixture.destroy();expect(pending.observed).toBe(false);});
});
