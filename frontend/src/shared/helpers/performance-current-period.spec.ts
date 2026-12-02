import { parsePerformanceReport } from './seller-performance-reports.helpers';
import { fullPerformanceFixture } from './performance-report.test-data';
import { PerformanceQuery } from '../models/dtos/seller-performance.dto';

describe('Performance current period coverage',()=>{
  const query:PerformanceQuery={from:'2026-08-01',to:'2026-08-31',measure:'FUEL_GALLONS',outputScale:2};
  function fixture(){const data={...fullPerformanceFixture(query),asOf:'2026-08-28'};data.compliance.coverage.filter(day=>day.date>'2026-08-28').forEach(day=>day.status='FUTURE');return data;}
  it('accepts full-period targets with elapsed sales and certified future dates',()=>{
    const data=parsePerformanceReport(JSON.stringify(fixture()),query);expect(data.compliance.availability).toBe('AVAILABLE');expect(data.compliance.sellers[0].target).toBe('100');expect(data.asOf).toBe('2026-08-28');expect(data.compliance.coverage.filter(day=>day.status==='FUTURE')).toHaveLength(3);
  });
  it('does not allow a missing elapsed day to be hidden as future',()=>{
    const data=fixture();data.compliance.coverage[0].status='FUTURE';expect(()=>parsePerformanceReport(JSON.stringify(data),query)).toThrow();
  });
  it('requires unobservable dates to be marked future when asOf is provided',()=>{
    const data=fixture();data.compliance.coverage[30].status='ABSENT';expect(()=>parsePerformanceReport(JSON.stringify(data),query)).toThrow();
  });
});
