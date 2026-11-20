import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting,HttpTestingController } from '@angular/common/http/testing';
import { PerformanceParametersService } from './performance-parameters.service';
describe('Performance parameter numeric HTTP contract',()=>{
  it('sends approved amounts as exact JSON tokens and retains large revision IDs as text',()=>{
    TestBed.configureTestingModule({providers:[provideHttpClient(),provideHttpClientTesting()]});const http=TestBed.inject(HttpTestingController),api=TestBed.inject(PerformanceParametersService);
    api.register('targets',{from:'2026-08-01',to:'2026-08-31',measure:'FUEL_GALLONS',unit:'GALLONS',source:'Approved test'},'999999999999999999.123456789012').subscribe(data=>expect((data as {id:string}).id).toBe('9007199254740993'));
    const call=http.expectOne('http://localhost:8080/api/v1/statistics/seller-performance/parameters/targets');expect(call.request.body).toContain('"amount":999999999999999999.123456789012');call.flush('{"id":9007199254740993}');http.verify();
  });
});
