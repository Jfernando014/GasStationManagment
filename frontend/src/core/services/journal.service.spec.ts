import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { JournalService } from './journal.service';
import {
  JournalClosingSummaryResponse,
  JournalHistoryDayDetailResponse,
  JournalHistoryMonthResponse,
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
    if (typeof localStorage !== 'undefined' && typeof localStorage.clear === 'function') {
      localStorage.clear();
    }
    TestBed.configureTestingModule({
      providers: [JournalService, provideHttpClient(), provideHttpClientTesting()]
    });
    service = TestBed.inject(JournalService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    if (typeof localStorage !== 'undefined' && typeof localStorage.clear === 'function') {
      localStorage.clear();
    }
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
    const mockMonth: JournalHistoryMonthResponse = {
      yearMonth: '2026-08',
      closedSystemCount: 1,
      migratedCount: 25,
      withMarkersCount: 4,
      days: [
        {
          date: '2026-08-01',
          dayOfMonth: 1,
          source: 'JOURNAL',
          state: 'CLOSED',
          journalId: null,
          consecutive: 285,
          markers: ['DISCREPANCY', 'ALERT']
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
    const mockDetail: JournalHistoryDayDetailResponse = {
      date: '2026-08-01',
      source: 'MIGRATED',
      state: 'MIGRATED',
      journalId: null,
      consecutive: 285,
      closedAt: null,
      markers: ['DISCREPANCY'],
      vendorSales: [],
      credibancoSummary: null,
      fuelVariations: [],
      cashBalanceSummary: null
    };

    service.getJournalHistoryDayDetail('2026-08-01').subscribe(res => {
      expect(res.date).toBe('2026-08-01');
      expect(res.source).toBe('MIGRATED');
      expect(res.state).toBe('MIGRATED');
      expect(res.credibancoSummary).toBeNull();
      expect(res.cashBalanceSummary).toBeNull();
    });

    const req = httpMock.expectOne('http://localhost:8080/api/v1/journals/history/2026-08-01');
    expect(req.request.method).toBe('GET');
    req.flush(mockDetail);
  });

  it('reads the public historical amounts, electronic, inventory and cash fields without replacing missing data by zero', () => {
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
      date: '2026-08-10', source: 'JOURNAL', state: 'CLOSED', journalId: 10, consecutive: 298,
      closedAt: '2026-08-10T20:00:00', markers: ['DISCREPANCY'],
      vendorSales: [{ vendorName: 'Real seller', shift: 'DIA', gallons: 12.345,
        basketsAmount: 25, totalSalesAmount: 100, discrepancyAmount: -2 }],
      credibancoSummary: { mastercardAmount: 10, visaAmount: 20, qrAmount: 5, totalEdsAmount: 30 },
      fuelVariations: [{ fuelName: 'MOTOR', soldGallons: 12.345, theoreticalGallons: 100, physicalGallons: 99, variationGallons: -1 }],
      cashBalanceSummary: { sheetNumber: null, previousCashAmount: 1000, accumulatedSavingsAmount: 250, dominusBalanceAmount: 1250 }
    } satisfies JournalHistoryDayDetailResponse);
  });

  it('should resolve landing step to personal when a journal has no completed or remembered steps', () => {
    const freshJournal: JournalResponse = {
      ...mockJournal,
      date: '2026-11-19',
      steps: [
        { id: 1, stepNumber: 1, name: 'Personal', status: StepStatus.PENDING, completedAt: null },
        { id: 2, stepNumber: 2, name: 'Vendedores', status: StepStatus.PENDING, completedAt: null }
      ]
    };

    expect(service.resolveLandingStep(freshJournal)).toBe('personal');
  });

  it('should persist and restore the last visited step per date', () => {
    service.rememberStep('2026-08-05', 'inventario');

    expect(service.getRememberedStep('2026-08-05')).toBe('inventario');
    expect(service.resolveLandingStep(mockJournal)).toBe('inventario');
  });

  it('should download the full journal workbook and parse Content-Disposition filename', () => {
    const blob = new Blob(['xlsx-data'], {
      type: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet'
    });
    let downloadedName = '';
    let downloadedBlob: Blob | null = null;

    service.downloadFullWorkbook(10, '2026-08-05', 289).subscribe(file => {
      downloadedName = file.fileName;
      downloadedBlob = file.content;
    });

    const req = httpMock.expectOne('http://localhost:8080/api/v1/journals/10/workbook.xlsx');
    expect(req.request.method).toBe('GET');
    expect(req.request.responseType).toBe('blob');
    req.flush(blob, {
      headers: { 'Content-Disposition': 'attachment; filename="jornada-289-2026-08-05.xlsx"' }
    });

    expect(downloadedName).toBe('jornada-289-2026-08-05.xlsx');
    expect(downloadedBlob).toBe(blob);
  });

  it('should fall back to generated filename when Content-Disposition header is missing', () => {
    const blob = new Blob(['xlsx-data']);
    let downloadedName = '';

    service.downloadFullWorkbook(10, '2026-08-05', 289).subscribe(file => {
      downloadedName = file.fileName;
    });

    const req = httpMock.expectOne('http://localhost:8080/api/v1/journals/10/workbook.xlsx');
    req.flush(blob);

    expect(downloadedName).toBe('jornada-289-2026-08-05.xlsx');
  });

  it('should update journal observations and broadcast updated journal to currentJournal$', () => {
    const updatedJournal: JournalResponse = {
      ...mockJournal,
      observations: 'Se ajustó surtidor 2 antes del cierre.'
    };

    service.updateObservations(10, 'Se ajustó surtidor 2 antes del cierre.').subscribe(res => {
      expect(res.observations).toBe('Se ajustó surtidor 2 antes del cierre.');
      expect(service.getCurrentJournalSnapshot()).toEqual(updatedJournal);
    });

    const req = httpMock.expectOne('http://localhost:8080/api/v1/journals/10/observations');
    expect(req.request.method).toBe('PUT');
    expect(req.request.body).toEqual({ observations: 'Se ajustó surtidor 2 antes del cierre.' });
    req.flush(updatedJournal);
  });

  it('should update observations for a specific step and broadcast updated journal', () => {
    const updatedJournal: JournalResponse = {
      ...mockJournal,
      steps: [
        {
          id: 1,
          stepNumber: 1,
          name: 'Personal',
          status: StepStatus.COMPLETED,
          completedAt: '2026-08-05T08:00:00Z',
          observations: 'Apoyo ingresó a las 10:00.'
        },
        { id: 6, stepNumber: 6, name: 'Cierre', status: StepStatus.PENDING, completedAt: null }
      ]
    };

    service.updateStepObservations(10, 1, 'Apoyo ingresó a las 10:00.').subscribe(res => {
      expect(res.steps[0].observations).toBe('Apoyo ingresó a las 10:00.');
      expect(service.getCurrentJournalSnapshot()).toEqual(updatedJournal);
    });

    const req = httpMock.expectOne('http://localhost:8080/api/v1/journals/10/steps/1/observations');
    expect(req.request.method).toBe('PUT');
    expect(req.request.body).toEqual({ observations: 'Apoyo ingresó a las 10:00.' });
    req.flush(updatedJournal);
  });

  it('should fetch cell notes filtered by stepNumber and save/delete cell notes', () => {
    service.getCellNotes(10, 2).subscribe(notes => {
      expect(notes).toHaveLength(1);
      expect(notes[0].fieldKey).toBe('parciales');
    });

    const getReq = httpMock.expectOne(
      r => r.url === 'http://localhost:8080/api/v1/journals/10/notes' && r.params.get('stepNumber') === '2'
    );
    expect(getReq.request.method).toBe('GET');
    getReq.flush([
      {
        id: 1,
        journalId: 10,
        stepNumber: 2,
        columnKey: '1001',
        fieldKey: 'parciales',
        note: 'Sobre #2 verificado',
        updatedAt: '2026-08-05T14:00:00'
      }
    ]);

    service
      .saveCellNote(10, {
        stepNumber: 2,
        columnKey: '1001',
        fieldKey: 'parciales',
        note: 'Sobre #2 verificado'
      })
      .subscribe(saved => {
        expect(saved?.note).toBe('Sobre #2 verificado');
      });

    const putReq = httpMock.expectOne('http://localhost:8080/api/v1/journals/10/notes');
    expect(putReq.request.method).toBe('PUT');
    putReq.flush({
      id: 1,
      journalId: 10,
      stepNumber: 2,
      columnKey: '1001',
      fieldKey: 'parciales',
      note: 'Sobre #2 verificado',
      updatedAt: '2026-08-05T14:00:00'
    });

    service
      .saveCellNote(10, {
        stepNumber: 2,
        columnKey: '1001',
        fieldKey: 'parciales',
        note: null
      })
      .subscribe(deleted => {
        expect(deleted).toBeNull();
      });

    const deleteReq = httpMock.expectOne('http://localhost:8080/api/v1/journals/10/notes');
    expect(deleteReq.request.method).toBe('PUT');
    deleteReq.flush(null, { status: 204, statusText: 'No Content' });
  });
});
