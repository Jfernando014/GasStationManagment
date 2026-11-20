import { TestBed } from '@angular/core/testing';
import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { firstValueFrom } from 'rxjs';
import { DailyDownloadService } from './daily-download.service';
import { AuthService } from './auth.service';
import { authInterceptor } from '../interceptors/auth.interceptor';
import { errorInterceptor } from '../interceptors/error.interceptor';
import { createDominusDraft, DOMINUS_SECTIONS } from '../../shared/helpers/dominus-complement.helpers';

describe('DailyDownloadService Dominus multipart',()=>{
  const endpoint='http://localhost:8080/api/v1/sales/dominus/cash-complement';
  function setup(){TestBed.configureTestingModule({providers:[provideHttpClient(withInterceptors([authInterceptor,errorInterceptor])),provideHttpClientTesting(),{provide:AuthService,useValue:{getToken:()=> 'admin-test'}}]});const draft=createDominusDraft('2026-10-24');draft.header.stationCode='TEST';draft.header.stationName='TEST ONLY';for(const section of DOMINUS_SECTIONS)for(const[key]of section.amounts)draft.sections[section.key].amounts[key]='0';return{draft,http:TestBed.inject(HttpTestingController),api:TestBed.inject(DailyDownloadService),file:new File(['%PDF-1.7'],'original.pdf',{type:'application/pdf'})};}
  it('sends actual multipart parts with JWT and downloads the returned PDF',async()=>{
    const{draft,http,api,file}=setup(),result=firstValueFrom(api.downloadDominusComplement(file,draft)),request=http.expectOne(endpoint);
    expect(request.request.method).toBe('POST');expect(request.request.headers.get('Authorization')).toBe('Bearer admin-test');expect(request.request.headers.has('Content-Type')).toBe(false);
    const body=request.request.body as FormData;expect((body.get('file')as File).name).toBe('original.pdf');expect((body.get('data')as Blob).type).toBe('application/json');
    const pdf=new Blob(['%PDF-1.7 generated'],{type:'application/pdf'});request.flush(pdf);expect(await result).toEqual({content:pdf,fileName:'dominus-2026-10-24-complemento.pdf'});http.verify();
  });
  it.each([400,401,403,413,415,422,500])('preserves HTTP %s without saving an error blob',async status=>{
    const{draft,http,api,file}=setup(),result=firstValueFrom(api.downloadDominusComplement(file,draft));const rejected=expect(result).rejects.toMatchObject({status});http.expectOne(endpoint).flush(new Blob(['{"detail":"Rejected test document"}'],{type:'application/problem+json'}),{status,statusText:'Rejected'});await rejected;http.verify();
  });
  it('rejects an HTML response instead of downloading it as a PDF',async()=>{
    const{draft,http,api,file}=setup(),result=firstValueFrom(api.downloadDominusComplement(file,draft));const rejected=expect(result).rejects.toThrow('PDF');http.expectOne(endpoint).flush(new Blob(['<html>Error</html>'],{type:'text/html'}));await rejected;http.verify();
  });
  it.each([['variation','downloadVariation','variacion'],['dominus-complement','downloadComplementSpreadsheet','complemento-dominus']] as const)('downloads the existing %s workbook without changing its format',async(route,method,name)=>{
    const{http,api}=setup(),result=firstValueFrom(api[method]('2026-10-24'));const request=http.expectOne('http://localhost:8080/api/v1/reports/'+route+'/2026-10-24');expect(request.request.headers.get('Authorization')).toBe('Bearer admin-test');const content=new Blob(['PK test workbook'],{type:'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet'});request.flush(content);expect(await result).toEqual({content,fileName:name+'-2026-10-24.xlsx'});http.verify();
  });
});
