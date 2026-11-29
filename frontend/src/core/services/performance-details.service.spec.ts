import { TestBed } from '@angular/core/testing';
import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { PerformanceDetailsService } from './performance-details.service';
import { authInterceptor } from '../interceptors/auth.interceptor';
import { AuthService } from './auth.service';
import { certifiedIncentivesFixture, scopedComplianceFixture } from '../../shared/helpers/performance-details.test-data';
import { performanceFixture, performanceQuery } from '../../shared/helpers/seller-performance.test-data';
import { parseCertifiedIncentives } from '../../shared/helpers/performance-details.helpers';

describe('SR-17 approved compliance and certified incentives HTTP', () => {
  let api: PerformanceDetailsService, http: HttpTestingController;
  const url = 'http://localhost:8080/api/v1/statistics/seller-performance';
  beforeEach(() => { TestBed.configureTestingModule({ providers: [provideHttpClient(withInterceptors([authInterceptor])), provideHttpClientTesting(), { provide: AuthService, useValue: { getToken: () => 'test-token' } }] }); api = TestBed.inject(PerformanceDetailsService); http = TestBed.inject(HttpTestingController); });
  afterEach(() => http.verify());
  it('omits role by default and queries the exact code and worker without using a distribution endpoint', () => {
    const query = { ...performanceQuery, workedCode: 'CUSTOM / 12h', workerId: '10000000-0000-0000-0000-000000000001' };
    api.compliance(query).subscribe(data => expect(data.approvedRoleScope).toBe('ALL_ROLES'));
    const call = http.expectOne(request => request.url === url + '/compliance'); expect(call.request.params.get('workedCode')).toBe('CUSTOM / 12h'); expect(call.request.params.get('workerId')).toBe(query.workerId);
    expect(call.request.params.has('effectiveRole')).toBe(false); expect(call.request.headers.get('Authorization')).toBe('Bearer test-token'); call.flush(JSON.stringify(scopedComplianceFixture(query)));
  });
  it('accepts role mismatch with no invented coverage and rejects another queried code', () => {
    const query = { ...performanceQuery, effectiveRole: 'APOYO' as const };
    api.compliance(query).subscribe(data => { expect(data.compliance.reason).toBe('APPROVAL_ROLE_SCOPE_MISMATCH'); expect(data.compliance.coverage).toEqual([]); });
    http.expectOne(request => request.url.endsWith('/compliance')).flush(JSON.stringify(scopedComplianceFixture(query)));
    let failed = false; api.compliance(performanceQuery).subscribe({ error: () => failed = true });
    http.expectOne(request => request.url.endsWith('/compliance')).flush(JSON.stringify({ ...scopedComplianceFixture(), workedCode: 'OTHER' })); expect(failed).toBe(true);
  });
  it('preserves a disconnected approval source without generating missing dates or targets', () => {
    const data = scopedComplianceFixture(); data.compliance.availability = 'UNAVAILABLE'; data.compliance.reason = 'APPROVAL_SOURCE_NOT_CONNECTED'; data.compliance.coverage = [];
    api.compliance(performanceQuery).subscribe(result => { expect(result.compliance.reason).toBe('APPROVAL_SOURCE_NOT_CONNECTED'); expect(result.compliance.coverage).toEqual([]); expect(result.compliance.sellers).toEqual([]); });
    http.expectOne(request => request.url.endsWith('/compliance')).flush(JSON.stringify(data));
  });
  it('keeps an approved seller without closes absent rather than zero, after ranked recorded sellers', () => {
    const data = scopedComplianceFixture(); data.compliance = performanceFixture().compliance as unknown as typeof data.compliance;
    data.compliance.availability = 'PARTIAL'; data.compliance.reason = 'INCOMPLETE_CALCULATIONS';
    data.compliance.sellers.push({ workerId: '20000000-0000-0000-0000-000000000002', recordedName: null as unknown as string, sales: null, target: '999999999999999999.123456789012', availability: 'UNAVAILABLE', reason: 'NO_CONFIRMED_SELLER_CLOSES', ratio: null, percent: null, targetSource: 'Approved revision' });
    api.compliance(performanceQuery).subscribe(result => { expect(result.compliance.sellers[1].sales).toBeNull(); expect(result.compliance.sellers[1].percent).toBeNull(); expect(result.compliance.sellers[1].target).toBe('999999999999999999.123456789012'); });
    http.expectOne(request => request.url.endsWith('/compliance')).flush(JSON.stringify(data));
  });
  it('uses the document unchanged and preserves certified zero and unavailable accumulated amounts independently', () => {
    const data = certifiedIncentivesFixture(); data.accumulatedState = 'UNAVAILABLE'; data.accumulatedReason = 'UNRESOLVED_RULES'; data.accumulatedTotal = null;
    api.incentives('2026-08', '001234').subscribe(result => { expect(result.monthTotal).toBe('0'); expect(result.accumulatedTotal).toBeNull(); });
    const call = http.expectOne(url + '/incentives?month=2026-08&vendorDocument=001234'); expect(call.request.method).toBe('GET'); call.flush(JSON.stringify(data));
  });
  it('rejects amounts without certification and holes in incentive coverage', () => {
    const data = certifiedIncentivesFixture(); data.state = 'UNAVAILABLE'; data.reason = 'INCOMPLETE_SYNC'; expect(() => parseCertifiedIncentives(JSON.stringify(data), data.month, data.vendorDocument)).toThrow();
    const complete = certifiedIncentivesFixture(); complete.coverage.pop(); expect(() => parseCertifiedIncentives(JSON.stringify(complete), complete.month, complete.vendorDocument)).toThrow();
    expect(() => api.incentives('bad', '001')).toThrow(); expect(() => api.compliance({ ...performanceQuery, workerId: '001' })).toThrow();
  });
  it('does not substitute HTTP failures for empty reports', () => {
    let failed = false; api.incentives('2026-08', '001234').subscribe({ error: () => failed = true }); http.expectOne(request => request.url.endsWith('/incentives')).flush('', { status: 502, statusText: 'Source failure' }); expect(failed).toBe(true);
  });
  it('exports full worker history with exact signed decimals, null percentages and custom shift codes', () => {
    const worker = '10000000-0000-0000-0000-000000000001';
    const day = { shifts: '1', averageGallons: '-1E-12', performancePercent: null };
    const data = { periodFrom: '2026-08-01', periodTo: '2026-08-03', closedShifts: { total: '1', asHolder: '1', asSupport: '0' }, byWeekday: ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY', 'HOLIDAY'].map(weekday => ({ weekday, asHolder: day, asSupport: { shifts: '0', averageGallons: null, performancePercent: null } })), maxSale: { gallons: '999999999999999999.123456789012', date: '2026-08-03', shiftCode: 'CUSTOM-12H' } };
    api.history(worker).subscribe(result => { expect(result.byWeekday[0].asHolder.averageGallons).toBe('-0.000000000001'); expect(result.byWeekday[0].asSupport.averageGallons).toBeNull(); expect(result.maxSale?.gallons).toBe('999999999999999999.123456789012'); expect(result.maxSale?.shiftCode).toBe('CUSTOM-12H'); });
    http.expectOne(`http://localhost:8080/api/v1/statistics/workers/${worker}/performance`).flush(JSON.stringify(data));
  });
});
