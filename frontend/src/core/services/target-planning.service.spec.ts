import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TargetPlanningService } from './target-planning.service';
import { completeProjection, emptyGoalCompliance } from '../../features/annual-goals/testing/goal-fixtures';

describe('SR-17 real target planning contracts', () => {
  let api: TargetPlanningService, http: HttpTestingController;
  const url = 'http://localhost:8080/api/v1/sales';
  beforeEach(() => { TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] }); api = TestBed.inject(TargetPlanningService); http = TestBed.inject(HttpTestingController); });
  afterEach(() => http.verify());
  it('registers and revises per-fuel budgets with exact numeric tokens', () => {
    api.saveFuel(2026, 8, 'MOTOR', '999999999999999999.123456789012', 'Acta').subscribe();
    const initial = http.expectOne(`${url}/fuel-targets/monthly/MOTOR?year=2026&month=8`);
    expect(initial.request.method).toBe('POST'); expect(initial.request.body).toContain('"amount":999999999999999999.123456789012'); expect(initial.request.body).not.toContain('expectedRevision'); initial.flush('{}');
    api.saveFuel(2026, 8, 'MOTOR', '0', 'Corrección', '9007199254740993').subscribe();
    const update = http.expectOne(`${url}/fuel-targets/monthly/MOTOR?year=2026&month=8`);
    expect(update.request.method).toBe('PUT'); expect(update.request.body).toContain('"expectedRevision":9007199254740993'); update.flush('{}');
  });
  it('sends exact projection scope and approves the returned revision for one seller', () => {
    const view = completeProjection();
    api.projection(view.targetId, { profileId: view.profileId, source: 'PLANNED', from: view.from, to: view.to, workedCode: 'T1' }).subscribe(result => expect(result.revision).toBe('2'));
    http.expectOne(`${url}/targets/${view.targetId}/distribution/view?profileId=${view.profileId}&source=PLANNED&from=${view.from}&to=${view.to}&workedCode=T1&outputScale=12`).flush(JSON.stringify({ ...view, workedCode: 'T1' }));
    api.approve(view, 'worker-id', 'Acta 17').subscribe();
    const request = http.expectOne(`${url}/targets/${view.targetId}/distribution/approvals`);
    expect(request.request.method).toBe('POST'); expect(request.request.body).toContain('"profileId":9007199254740994'); expect(request.request.body).toContain('"expectedRevision":2');
    expect(request.request.body).toContain('"workerId":"worker-id"'); expect(request.request.body).toContain('"approved":true'); request.flush('{}');
  });
  it('rejects partial approvals before HTTP and projections for another revision scope', () => {
    const view = completeProjection(); expect(() => api.approve({ ...view, state: 'PARTIAL_PROJECTION' }, 'worker-id', 'Acta')).toThrow();
    let failed = false;
    api.projection(view.targetId, { profileId: view.profileId, source: 'EFFECTIVE', from: view.from, to: view.to }).subscribe({ error: () => failed = true });
    http.expectOne(request => request.url.endsWith('/distribution/view')).flush(JSON.stringify(view)); expect(failed).toBe(true);
  });
  it('preserves null, scientific decimals and certified zero in confirmed compliance', () => {
    const report = emptyGoalCompliance(); report.global.sales = '0';
    report.workers = [{ workerId: 'w', sales: '0', approvedTarget: '1E-12', percent: null, state: 'UNAVAILABLE', reason: 'INCOMPLETE_HISTORY', source: 'Acta' }];
    api.compliance(report.from, report.to, 'FUEL_AGGREGATE', 'T1').subscribe(data => { expect(data.global.sales).toBe('0'); expect(data.global.percent).toBeNull(); expect(data.workers[0].approvedTarget).toBe('0.000000000001'); });
    const request = http.expectOne(`${url}/targets/compliance?from=${report.from}&to=${report.to}&category=FUEL_AGGREGATE&workedCode=T1&outputScale=3`);
    expect(request.request.params.has('effectiveRole')).toBe(false); request.flush(JSON.stringify(report));
  });
  it('rejects approved amounts for a different exact scope instead of displaying them', () => {
    let failed = false;
    api.approved('2026-08-01', '2026-08-31', 'BASKET').subscribe({ error: () => failed = true });
    http.expectOne(`${url}/targets/individual?from=2026-08-01&to=2026-08-31&measure=BASKET_COP`).flush(JSON.stringify({ state: 'APPROVED', targets: [{ workerId: 'w', from: '2026-08-01', to: '2026-08-30', measure: 'BASKET_COP', unit: 'COP', amount: '10', workedCode: null, source: 'Acta' }] }));
    expect(failed).toBe(true);
  });
  it('keeps incomplete fuel totals null and reports source errors without an empty fallback', () => {
    api.fuelStatus(2026, 8).subscribe(status => expect(status.completeFuelTotal).toBeNull());
    http.expectOne(`${url}/fuel-targets/monthly/status?year=2026&month=8`).flush('{"state":"INCOMPLETE_FUEL_TARGETS","targets":[],"completeFuelTotal":null,"configuredAggregate":null,"unit":"GALLONS"}');
    let failed = false; api.fuelStatus(2026, 8).subscribe({ error: () => failed = true });
    http.expectOne(`${url}/fuel-targets/monthly/status?year=2026&month=8`).flush('', { status: 403, statusText: 'Forbidden' }); expect(failed).toBe(true);
  });
});
