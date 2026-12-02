import { TestBed } from '@angular/core/testing';
import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { provideHttpClientTesting, HttpTestingController } from '@angular/common/http/testing';
import { SalesDistributionService, DistributionProfileDraft, serializeDistributionProfile } from './sales-distribution.service';
import { AuthService } from './auth.service';
import { authInterceptor } from '../interceptors/auth.interceptor';
import { errorInterceptor } from '../interceptors/error.interceptor';

function draft(): DistributionProfileDraft {
  return { name: 'Explicit TEST ONLY', source: 'Synthetic fixture; not a business default', hourlyWeights: Array(24).fill('0.123456789012'),
    historicalDailyGallons: Object.fromEntries(['MONDAY','TUESDAY','WEDNESDAY','THURSDAY','FRIDAY','SATURDAY','SUNDAY'].map(day => [day, '999999999999999999.123456789012'])), supportShiftCodes: ['6-9am'],
    titularShare: '0.7', supportShare: '0.3', referenceTitularShare: '0.6', referenceSupportShare: '0.4' };
}
describe('Explicit persisted distribution profiles', () => {
  let http: HttpTestingController; let service: SalesDistributionService;
  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(withInterceptors([authInterceptor, errorInterceptor])), provideHttpClientTesting(), { provide: AuthService, useValue: { getToken: () => 'test-token' } }] });
    service = TestBed.inject(SalesDistributionService); http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => http.verify());
  it('sends approved values as exact JSON numbers with the existing authentication', () => {
    service.create(draft()).subscribe(row => expect(row.id).toBe('9'));
    const request = http.expectOne('http://localhost:8080/api/v1/sales/distribution-profiles');
    expect(request.request.headers.get('Authorization')).toBe('Bearer test-token');
    expect(request.request.headers.get('Content-Type')).toBe('application/json');
    expect(request.request.body).toContain('"MONDAY":999999999999999999.123456789012');
    expect(JSON.parse(request.request.body).hourlyWeights).toHaveLength(24);
    request.flush('{"id":9,"profile":{"name":"Explicit TEST ONLY","source":"Synthetic fixture"}}');
  });
  it.each([401,403,409])('preserves HTTP %s and never claims a profile was stored', status => {
    let emitted = false; let failure: unknown;
    service.create(draft()).subscribe({ next: () => { emitted = true; }, error: error => { failure = error; } });
    http.expectOne('http://localhost:8080/api/v1/sales/distribution-profiles').flush('{"detail":"Rejected"}', { status, statusText: 'Rejected' });
    expect(emitted).toBe(false); expect(failure).toMatchObject({ status });
  });
  it('rejects missing parameters, zero totals and unapproved pair sums without sending HTTP', () => {
    const invalid = draft(); invalid.hourlyWeights = []; expect(() => service.create(invalid)).toThrow();
    const zeros = draft(); zeros.hourlyWeights.fill('0'); expect(() => serializeDistributionProfile(zeros)).toThrow();
    const shares = draft(); shares.supportShare = '0.4'; expect(() => service.create(shares)).toThrow();
    const days = draft(); delete days.historicalDailyGallons['MONDAY']; expect(() => service.create(days)).toThrow();
  });
});
