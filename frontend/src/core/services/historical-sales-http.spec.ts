import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { SalesStatisticsService } from './sales-statistics.service';
import { SalesDistributionService } from './sales-distribution.service';
import { averagesFixture, observationRequest } from '../../features/statistics/statistics-test-data';

describe('Production sales history and stored distribution HTTP contracts', () => {
  let http: HttpTestingController;
  beforeEach(() => { TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] }); http = TestBed.inject(HttpTestingController); });
  afterEach(() => http.verify());
  const request = { ...observationRequest, from: '2026-08-03', to: '2026-08-03', observations: [] };
  const url = 'http://localhost:8080/api/v1/sales/averages?from=2026-08-03&to=2026-08-03&category=FUEL_AGGREGATE&outputScale=2';
  function report() {
    return { availability: 'AVAILABLE', reason: null, coverage: [{ date: request.from, status: 'PROCESSED' }],
      analysis: { ...averagesFixture(), from: request.from, to: request.to, source: 'REAL_HISTORICAL_SALES' }, observations: [{ date: request.from, journey: 'DAY', value: 10 }] };
  }
  it('queries history without sending manual observations and preserves exact numeric tokens', () => {
    TestBed.inject(SalesStatisticsService).historical(request).subscribe(result => {
      expect(result.analysis?.source).toBe('REAL_HISTORICAL_SALES'); expect(result.observations[0].value).toBe('999999999999999999.123456789012');
      expect(result.totalBasket).toBeNull();
    });
    const call = http.expectOne(url); expect(call.request.method).toBe('GET'); expect(call.request.body).toBeNull();
    call.flush(JSON.stringify(report()).replace('"value":10', '"value":999999999999999999.123456789012'));
  });
  it('preserves missing coverage and never replaces it with zero sales', () => {
    TestBed.inject(SalesStatisticsService).historical(request).subscribe(result => { expect(result.analysis).toBeNull(); expect(result.reason).toBe('NO_CONFIRMED_HISTORY'); expect(result.observations).toEqual([]); });
    http.expectOne(url).flush(JSON.stringify({ availability: 'UNAVAILABLE', reason: 'NO_CONFIRMED_HISTORY', coverage: [{ date: request.from, status: 'ABSENT' }], analysis: null, observations: [] }));
  });
  it('rejects a source that supplies averages despite an absent date', () => {
    let error: Error | undefined;
    TestBed.inject(SalesStatisticsService).historical(request).subscribe({ error: failure => { error = failure; } });
    const data = report(); data.coverage[0].status = 'ABSENT'; http.expectOne(url).flush(JSON.stringify(data)); expect(error?.message).toContain('inconsistente');
  });
  it('rejects duplicate calendar coverage', () => {
    let error: Error | undefined;
    TestBed.inject(SalesStatisticsService).historical(request).subscribe({ error: failure => { error = failure; } });
    const data = report(); data.coverage.push(data.coverage[0]); http.expectOne(url).flush(JSON.stringify(data)); expect(error?.message).toContain('duplicada');
  });
  it('compares persisted-history scenarios using the historical endpoint', () => {
    const first = { dayOfWeek: 'MONDAY' as const, journey: 'DAY' as const }, second = { dayOfWeek: 'MONDAY' as const, journey: 'NIGHT' as const };
    TestBed.inject(SalesStatisticsService).historical(request, { first, second }).subscribe();
    const call = http.expectOne('http://localhost:8080/api/v1/sales/scenarios/compare'); expect(call.request.body.first).toEqual(first); expect(call.request.body.observations).toBeUndefined(); call.flush(JSON.stringify(report()));
  });
  it('uses explicitly selected stored profile and persisted assignments with lossless target IDs and amounts', () => {
    const api = TestBed.inject(SalesDistributionService);
    api.profiles().subscribe(profiles => expect(profiles[0].id).toBe('9007199254740993'));
    http.expectOne('http://localhost:8080/api/v1/sales/distribution-profiles').flush('[{"id":9007199254740993,"profile":{"name":"Registered","source":"Approved"}}]');
    api.scheduled('9007199254740994', '9007199254740993').subscribe(result => expect(result.monthlyTotal.official).toBe('123456789012345678.01'));
    http.expectOne('http://localhost:8080/api/v1/sales/targets/9007199254740994/distribution/scheduled?profileId=9007199254740993&outputScale=2').flush(
      '{"targetId":9007199254740994,"profileId":9007199254740993,"parameterSource":"Approved","assignmentSource":"PERSISTED_SCHEDULE_WORKSHEET_DATES","monthlyTotal":{"official":123456789012345678.010000,"reference":123456789012345678.01},"byWorker":{},"uncoveredHours":[]}');
  });
});
