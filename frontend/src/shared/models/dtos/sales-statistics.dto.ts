import { SalesTargetCategory, SalesTargetUnit } from './sales-target.dto';

export type SalesJourney = 'DAY' | 'NIGHT';
export type StatisticsTab = 'promedios' | 'escenarios' | 'canastas' | 'competencia';
export type Weekday = 'MONDAY' | 'TUESDAY' | 'WEDNESDAY' | 'THURSDAY' | 'FRIDAY' | 'SATURDAY' | 'SUNDAY';
export interface SalesObservation { date: string; journey: SalesJourney; value: string; fuelGallons?: string | null; basketCop?: string | null }
export interface HistoricalSellerShift {
  date: string; workerId: string; vendorDocument: string; vendorName: string | null; workedCode: string; sourceShiftName: string;
  fuelGallons: string | null; basketCop: string | null;
}
export interface ExplicitStatisticsRequest {
  from: string; to: string; category: SalesTargetCategory; outputScale: number;
  observations: SalesObservation[];
}
export interface SalesScenario { dayOfWeek: Weekday; journey: SalesJourney; dayType?: 'ALL' | 'REGULAR' | 'HOLIDAY' }
export interface CompareStatisticsRequest { sales: ExplicitStatisticsRequest; first: SalesScenario; second: SalesScenario }
export interface StatisticsSummary {
  label: string; dayOfWeek: Weekday | null; journey: SalesJourney;
  /** An unavailable legacy total of zero is normalized to null. */
  total: string | null; observations: number; available: boolean; average: string | null;
  exactAverage: { numerator: string; denominator: string } | null;
}
export interface SalesStatisticsResponse {
  from: string; to: string; category: SalesTargetCategory; unit: SalesTargetUnit;
  source: 'CLIENT_SUPPLIED_OBSERVATIONS' | 'REAL_HISTORICAL_SALES'; outputScale: number; roundingMode: 'HALF_EVEN';
  series: StatisticsSummary[];
}
export interface HistoricalStatisticsReport {
  availability: 'AVAILABLE' | 'PARTIAL' | 'NO_DATA' | 'UNAVAILABLE'; reason: string | null;
  coverage: { date: string; status: string }[];
  analysis: SalesStatisticsResponse | null; observations: SalesObservation[];
  sellers?: HistoricalSellerShift[]; totalBasket?: string | null;
}
export interface StatisticsChartPoint { label: string; value: string }
export interface StatisticsChartSeries { label: string; color: string; points: StatisticsChartPoint[] }
