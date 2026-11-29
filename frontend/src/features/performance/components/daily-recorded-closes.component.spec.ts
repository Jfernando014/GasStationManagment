import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting, HttpTestingController } from '@angular/common/http/testing';
import { DailyRecordedClosesComponent } from './daily-recorded-closes.component';

describe('HU-47 recorded daily closes', () => {
  let http: HttpTestingController;
  function setup() {
    TestBed.configureTestingModule({ imports: [DailyRecordedClosesComponent], providers: [provideHttpClient(), provideHttpClientTesting()] });
    http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(DailyRecordedClosesComponent); fixture.componentRef.setInput('date', '2026-10-24'); fixture.detectChanges(); return fixture;
  }
  afterEach(() => http?.verify());
  it('keeps stored amounts exactly and shows missing prices without consulting the catalog', () => {
    const fixture = setup();
    http.expectOne('http://localhost:8080/api/v1/sales/vendor-closes?date=2026-10-24').flush('[{"date":"2026-10-24","vendorDocument":"TEST","vendorName":"TEST ONLY","shiftName":"DIA","realDiscrepancy":-12.30,"resultStatus":"FALTA","products":[{"sku":"TEST","productName":"TEST ONLY","category":"ADITIVO","unitsSold":2,"unitPrice":999999999999999999.123456789012,"totalAmount":null}]}]'); fixture.detectChanges();
    expect(fixture.componentInstance.rows()[0].realDiscrepancy).toBe('-12.30');
    expect(fixture.componentInstance.rows()[0].products![0].unitPrice).toBe('999999999999999999.123456789012');
    expect(fixture.nativeElement.textContent).toContain('FALTA'); expect(fixture.nativeElement.textContent).toContain('Importe: — COP');
  });
  it('rejects data from a different day instead of displaying it', () => {
    const fixture = setup();
    http.expectOne('http://localhost:8080/api/v1/sales/vendor-closes?date=2026-10-24').flush('[{"date":"2026-10-23"}]'); fixture.detectChanges();
    expect(fixture.componentInstance.rows()).toEqual([]); expect(fixture.componentInstance.error()).not.toBe('');
  });
  it.each([401,403,500])('shows source HTTP %s as unavailable and clears the previous day during a new query', status => {
    const fixture = setup(); http.expectOne('http://localhost:8080/api/v1/sales/vendor-closes?date=2026-10-24').flush('', { status, statusText: 'Rejected' }); fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Fuente no disponible'); expect(fixture.componentInstance.rows()).toEqual([]);
    fixture.componentRef.setInput('date', '2026-10-25'); fixture.detectChanges(); http.expectOne('http://localhost:8080/api/v1/sales/vendor-closes?date=2026-10-25').flush('[]'); fixture.detectChanges();
    expect(fixture.componentInstance.error()).toBe(''); expect(fixture.nativeElement.textContent).toContain('Sin cierres registrados');
  });
});
