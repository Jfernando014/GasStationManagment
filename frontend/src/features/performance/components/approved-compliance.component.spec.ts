import { TestBed } from '@angular/core/testing';
import { of, Subject, throwError } from 'rxjs';
import { vi } from 'vitest';
import { ApprovedComplianceComponent } from './approved-compliance.component';
import { PerformanceDetailsService } from '../../../core/services/performance-details.service';
import { ScopedComplianceResponse } from '../../../shared/models/dtos/performance-details.dto';
import { scopedComplianceFixture } from '../../../shared/helpers/performance-details.test-data';
import { performanceQuery, performanceFixture } from '../../../shared/helpers/seller-performance.test-data';
import { parseSellerPerformance } from '../../../shared/helpers/seller-performance.helpers';

describe('Approved performance compliance and ranking', () => {
  function setup() {
    const api = { compliance: vi.fn().mockReturnValue(of(scopedComplianceFixture())) };
    TestBed.configureTestingModule({ imports: [ApprovedComplianceComponent], providers: [{ provide: PerformanceDetailsService, useValue: api }] });
    const fixture = TestBed.createComponent(ApprovedComplianceComponent); fixture.componentRef.setInput('query', performanceQuery);
    return { fixture, page: fixture.componentInstance, api };
  }
  it('preserves the backend ranking and exact ratios while search only selects visible rows', () => {
    const { fixture, page, api } = setup(); const raw = performanceFixture(); const data = scopedComplianceFixture(); data.compliance = parseSellerPerformance(JSON.stringify(raw), performanceQuery).compliance;
    api.compliance.mockReturnValue(of(data)); fixture.detectChanges(); expect(page.sheets(data)[1].rows[0][0]).toBe(1); expect(page.sheets(data)[1].rows[0][5]).toBe('120');
    fixture.componentRef.setInput('search', 'no match'); fixture.detectChanges(); expect(page.visibleCount()).toBe(0); expect(page.sheets(data)[1].rows).toEqual([]); expect(api.compliance).toHaveBeenCalledTimes(1);
  });
  it('shows role scope mismatch without inventing coverage or a role-specific denominator', () => {
    const { fixture, page, api } = setup(); const query = { ...performanceQuery, effectiveRole: 'TITULAR' as const }; fixture.componentRef.setInput('query', query); api.compliance.mockReturnValue(of(scopedComplianceFixture(query))); fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Todos los roles'); expect(page.report()?.compliance.coverage).toEqual([]); expect(page.sheets(page.report()!)[2].rows).toEqual([]);
  });
  it('cancels obsolete scopes and clears results after errors or invalid periods', () => {
    const { fixture, page, api } = setup(); const old = new Subject<ScopedComplianceResponse>(); api.compliance.mockReturnValueOnce(old); fixture.detectChanges();
    fixture.componentRef.setInput('query', { ...performanceQuery, workedCode: 'CUSTOM' }); fixture.detectChanges(); old.next({ ...scopedComplianceFixture(), workedCode: 'obsolete' }); expect(page.report()?.workedCode).not.toBe('obsolete');
    api.compliance.mockReturnValueOnce(throwError(() => new Error('HTTP 502'))); page.load(); expect(page.report()).toBeNull(); expect(page.error()).toContain('502');
    fixture.componentRef.setInput('query', null); fixture.detectChanges(); expect(page.report()).toBeNull(); expect(page.loading()).toBe(false);
  });
});
