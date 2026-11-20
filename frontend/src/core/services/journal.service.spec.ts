import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { JournalService } from './journal.service';
import {
  JournalClosingSummaryResponse,
  JournalHistoryDayDetailApi,
  JournalHistoryCalendarApi,
  JournalResponse,
  JournalStatus,
  StepStatus
} from '../../shared/models/journal.model';

describe('JournalService (S3-07)', () => {
  let service: JournalService;
  let httpMock: HttpTestingController;

  const mockJournal: JournalResponse = {
    id: 10,
    date: '2026-08-05',
    consecutive: 289,
    status: JournalStatus.OPEN,
    steps: [
      { id: 1, stepNumber: 1, name: 'Personal', status: StepStatus.COMPLETED, completedAt: '2026-08-05T08:00:00Z' },
      { id: 6, stepNumber: 6, name: 'Cierre', status: StepStatus.PENDING, completedAt: null }
    ],
    closedAt: null
  };

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [JournalService, provideHttpClient(), provideHttpClientTesting()]
    });
    service = TestBed.inject(JournalService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('should fetch Step 6 closing summary by journalId', () => {
    const mockSummary: JournalClosingSummaryResponse = {
      journalId: 10,
      journalDate: '2026-08-05',
      consecutive: 289,
      status: JournalStatus.OPEN,
      closedAt: null,
      completedStepsCount: 4,
      vendorsWithShortageCount: 1,
      vendorsWithSurplusCount: 0,
      newAlertsCount: 1,
      steps: [
        { stepNumber: 1, stepName: 'Personal del día', status: 'COMPLETED', hasDiscrepancy: false, summaryDetail: 'Paso completado' }
      ],
      fuelVariations: [],
      newAutonomyAlerts: []
    };

    service.getClosingSummary(10).subscribe(res => {
      expect(res).toEqual(mockSummary);
    });

    const req = httpMock.expectOne('http://localhost:8080/api/v1/journals/10/closing-summary');
    expect(req.request.method).toBe('GET');
    req.flush(mockSummary);
  });

  it('should close journal and update currentJournal$ subject', () => {
    const closedJournal: JournalResponse = {
      ...mockJournal,
      status: JournalStatus.CLOSED,
      closedAt: '2026-08-05T18:30:00'
    };

    service.closeJournal(10).subscribe(res => {
      expect(res.status).toBe(JournalStatus.CLOSED);
      expect(service.getCurrentJournalSnapshot()).toEqual(closedJournal);
    });

    const req = httpMock.expectOne('http://localhost:8080/api/v1/journals/10/close');
    expect(req.request.method).toBe('POST');
    req.flush(closedJournal);
  });

  it('should fetch monthly journal history calendar', () => {
    const mockMonth: JournalHistoryCalendarApi = {
      yearMonth: '2026-08',
      closedInSystemCount: 1,
      migratedDaysCount: 25,
      daysWithIssuesCount: 4,
      days: [
        {
          date: '2026-08-01',
          dayOfMonth: 1,
          type: 'JOURNAL',
          status: 'CLOSED',
          journalId: null,
          consecutive: 285,
          markers: ['descuadre', 'alerta']
        }
      ]
    };

    service.getJournalHistory('2026-08').subscribe(res => {
      expect(res.yearMonth).toBe('2026-08');
      expect(res.migratedCount).toBe(25);
      expect(res.closedSystemCount).toBe(1);
      expect(res.withMarkersCount).toBe(4);
      expect(res.days[0].source).toBe('JOURNAL');
      expect(res.days[0].state).toBe('CLOSED');
      expect(res.days[0].markers).toEqual(['DISCREPANCY', 'ALERT']);
    });

    const req = httpMock.expectOne(r => r.url === 'http://localhost:8080/api/v1/journals/history' && r.params.get('yearMonth') === '2026-08');
    expect(req.request.method).toBe('GET');
    req.flush(mockMonth);
  });

  it('should fetch journal history day detail', () => {
    const mockDetail: JournalHistoryDayDetailApi = {
      date: '2026-08-01',
      type: 'MIGRATED',
      status: 'CLOSED',
      journalId: null,
      consecutive: 285,
      closedAt: null,
      markers: ['descuadre'],
      vendorSales: [],
      electronicSummary: null,
      variations: [],
      cashBalance: null
    };

    service.getJournalHistoryDayDetail('2026-08-01').subscribe(res => {
      expect(res.date).toBe('2026-08-01');
      expect(res.source).toBe('MIGRATED');
      expect(res.state).toBe('CLOSED');
      expect(res.credibancoSummary).toBeNull();
      expect(res.cashBalanceSummary).toBeNull();
    });

    const req = httpMock.expectOne('http://localhost:8080/api/v1/journals/history/2026-08-01');
    expect(req.request.method).toBe('GET');
    req.flush(mockDetail);
  });

  it('adapts the real historical amounts, electronic, inventory and cash fields without replacing missing data by zero', () => {
    service.getJournalHistoryDayDetail('2026-08-10').subscribe(detail => {
      expect(detail.vendorSales).toEqual([{ vendorName: 'Real seller', shift: 'DIA', gallons: 12.345,
        basketsAmount: 25, totalSalesAmount: 100, discrepancyAmount: -2 }]);
      expect(detail.credibancoSummary).toEqual({ mastercardAmount: 10, visaAmount: 20, qrAmount: 5, totalEdsAmount: 30 });
      expect(detail.fuelVariations).toEqual([{ fuelName: 'MOTOR', soldGallons: 12.345, theoreticalGallons: 100,
        physicalGallons: 99, variationGallons: -1 }]);
      expect(detail.cashBalanceSummary).toEqual({ sheetNumber: null, previousCashAmount: 1000,
        accumulatedSavingsAmount: 250, dominusBalanceAmount: 1250 });
    });
    httpMock.expectOne('http://localhost:8080/api/v1/journals/history/2026-08-10').flush({
      date: '2026-08-10', type: 'JOURNAL', status: 'CLOSED', journalId: 10, consecutive: 298,
      closedAt: '2026-08-10T20:00:00', markers: ['descuadre'],
      vendorSales: [{ vendorName: 'Real seller', shiftName: 'DIA', totalGallons: 12.345,
        basketAmount: 25, totalSales: 100, discrepancy: -2 }],
      electronicSummary: { mastercard: 10, visa: 20, qr: 5, totalEds: 30 },
      variations: [{ fuelType: 'MOTOR', soldGallons: 12.345, theoreticalGallons: 100, measuredGallons: 99, varianceGallons: -1 }],
      cashBalance: { planilla: null, previousCash: 1000, accumulatedSavings: 250, dominusBalance: 1250 }
    } satisfies JournalHistoryDayDetailApi);
  });
});
