import { TestBed } from '@angular/core/testing';
import { of, Subject, throwError } from 'rxjs';
import { vi } from 'vitest';
import { MonthlyEarnedIncentivesComponent } from './monthly-earned-incentives.component';
import { PerformanceDetailsService } from '../../../core/services/performance-details.service';
import { CertifiedIncentives } from '../../../shared/models/dtos/performance-details.dto';
import { certifiedIncentivesFixture } from '../../../shared/helpers/performance-details.test-data';
import { ApiError } from '../../../shared/models/api-error.model';

describe('Certified monthly and accumulated performance incentives', () => {
  function setup(document = '001234') {
    const api = { incentives: vi.fn().mockImplementation((month: string, doc: string) => of(certifiedIncentivesFixture(month, doc))) };
    TestBed.configureTestingModule({ imports: [MonthlyEarnedIncentivesComponent], providers: [{ provide: PerformanceDetailsService, useValue: api }] });
    const fixture = TestBed.createComponent(MonthlyEarnedIncentivesComponent); fixture.componentRef.setInput('month', '2026-08'); fixture.componentRef.setInput('vendorDocument', document);
    return { fixture, page: fixture.componentInstance, api };
  }
  it('uses the exact document and never infers it when only the month is supplied', () => {
    const { fixture, page, api } = setup(''); fixture.detectChanges(); expect(api.incentives).not.toHaveBeenCalled(); expect(page.result()).toBeNull();
    page.document = '001234'; page.load(); expect(api.incentives).toHaveBeenCalledWith('2026-08', '001234'); expect(page.result()?.monthTotal).toBe('0');
  });
  it('keeps a certified month visible when accumulated coverage is incomplete, in both UI and export', () => {
    const { fixture, page, api } = setup(); const data = certifiedIncentivesFixture(); data.accumulatedState = 'UNAVAILABLE'; data.accumulatedReason = 'INCOMPLETE_SYNC'; data.accumulatedTotal = null;
    api.incentives.mockReturnValueOnce(of(data)); fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('0'); expect(fixture.nativeElement.textContent).toContain('Faltan jornadas cerradas');
    expect(page.sheets(data)[1].rows[0][3]).toBe('0'); expect(page.sheets(data)[1].rows[1][3]).toBeNull(); expect(page.sheets(data)[2].rows).toHaveLength(31);
  });
  it('cancels old requests and clears previous exports on month/document changes', () => {
    const { fixture, page, api } = setup(); const old = new Subject<CertifiedIncentives>(); api.incentives.mockReturnValueOnce(old); fixture.detectChanges();
    fixture.componentRef.setInput('vendorDocument', '0099'); fixture.detectChanges(); old.next(certifiedIncentivesFixture()); expect(page.result()?.vendorDocument).toBe('0099');
    page.document = 'new'; page.invalidate(); expect(page.result()).toBeNull();
  });
  it('reports actual source failures and does not claim a zero or retain previous results', () => {
    const { fixture, page, api } = setup(); fixture.detectChanges(); api.incentives.mockReturnValueOnce(throwError(() => new ApiError(502, { detail: 'Source unavailable' }))); page.load();
    expect(page.result()).toBeNull(); expect(page.error()).toContain('Source unavailable'); expect(page.loading()).toBe(false);
  });
});
