import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable, BehaviorSubject, map, tap } from 'rxjs';
import { getApiBaseUrl } from '../config/api-base';

import {
  JournalClosingSummaryResponse,
  JournalHistoryDayDetailResponse,
  JournalHistoryDayDetailApi,
  JournalHistoryCalendarApi,
  HistoryDayMarker,
  JournalHistoryMonthResponse,
  JournalResponse,
  JournalStepResponse
} from '../../shared/models/journal.model';

@Injectable({
  providedIn: 'root'
})
export class JournalService {
  private readonly http = inject(HttpClient);
  private apiUrl = `${getApiBaseUrl()}/api/v1/journals`;

  // Jornada que journal-page.component.ts acaba de abrir, para que un paso hijo (p. ej. personal del día)
  // lea su fecha operativa sin recalcularla en el cliente.
  private readonly currentJournalSubject = new BehaviorSubject<JournalResponse | null>(null);
  readonly currentJournal$ = this.currentJournalSubject.asObservable();

  private selectedDate: string | null = null;

  openJournal(date: string): Observable<JournalResponse> {
    return this.http.post<JournalResponse>(`${this.apiUrl}/open?date=${date}`, {});
  }

  completeStep(journalId: number, stepNumber: number): Observable<JournalStepResponse> {
    return this.http.post<JournalStepResponse>(`${this.apiUrl}/${journalId}/steps/${stepNumber}/complete`, {});
  }

  getClosingSummary(journalId: number): Observable<JournalClosingSummaryResponse> {
    return this.http.get<JournalClosingSummaryResponse>(`${this.apiUrl}/${journalId}/closing-summary`);
  }

  closeJournal(journalId: number): Observable<JournalResponse> {
    return this.http.post<JournalResponse>(`${this.apiUrl}/${journalId}/close`, {}).pipe(
      tap(closed => this.setCurrentJournal(closed))
    );
  }

  getJournalHistory(yearMonth: string): Observable<JournalHistoryMonthResponse> {
    return this.http.get<JournalHistoryCalendarApi>(`${this.apiUrl}/history`, {
      params: { yearMonth }
    }).pipe(map(response => ({
      yearMonth: response.yearMonth,
      closedSystemCount: response.closedInSystemCount,
      migratedCount: response.migratedDaysCount,
      withMarkersCount: response.daysWithIssuesCount,
      days: response.days.map(day => ({ date: day.date, dayOfMonth: day.dayOfMonth,
        source: day.type, state: day.status, journalId: day.journalId, consecutive: day.consecutive,
        markers: this.historyMarkers(day.markers) }))
    })));
  }

  getJournalHistoryDayDetail(date: string): Observable<JournalHistoryDayDetailResponse> {
    return this.http.get<JournalHistoryDayDetailApi>(`${this.apiUrl}/history/${date}`).pipe(map(day => ({
      date: day.date, source: day.type, state: day.status, journalId: day.journalId,
      consecutive: day.consecutive, closedAt: day.closedAt, markers: this.historyMarkers(day.markers),
      vendorSales: day.vendorSales.map(sale => ({ vendorName: sale.vendorName, shift: sale.shiftName,
        gallons: sale.totalGallons, basketsAmount: sale.basketAmount, totalSalesAmount: sale.totalSales,
        discrepancyAmount: sale.discrepancy })),
      credibancoSummary: day.electronicSummary === null ? null : {
        mastercardAmount: day.electronicSummary.mastercard, visaAmount: day.electronicSummary.visa,
        qrAmount: day.electronicSummary.qr, totalEdsAmount: day.electronicSummary.totalEds },
      fuelVariations: day.variations.map(fuel => ({ fuelName: fuel.fuelType, soldGallons: fuel.soldGallons,
        theoreticalGallons: fuel.theoreticalGallons, physicalGallons: fuel.measuredGallons,
        variationGallons: fuel.varianceGallons })),
      cashBalanceSummary: day.cashBalance === null ? null : { sheetNumber: day.cashBalance.planilla,
        previousCashAmount: day.cashBalance.previousCash, accumulatedSavingsAmount: day.cashBalance.accumulatedSavings,
        dominusBalanceAmount: day.cashBalance.dominusBalance }
    })));
  }

  private historyMarkers(markers: ('descuadre' | 'alerta')[]): HistoryDayMarker[] {
    return markers.map(marker => marker === 'descuadre' ? 'DISCREPANCY' : 'ALERT');
  }

  setCurrentJournal(journal: JournalResponse): void {
    this.selectedDate = journal.date;
    this.currentJournalSubject.next(journal);
  }

  getCurrentJournalSnapshot(): JournalResponse | null {
    return this.currentJournalSubject.value;
  }

  setSelectedDate(date: string): void {
    this.selectedDate = date;
  }

  getSelectedDate(): string | null {
    return this.selectedDate;
  }

  /** Aplica localmente el resultado de completar un paso, sin volver a abrir la jornada. */
  updateCurrentStep(step: JournalStepResponse): void {
    const journal = this.currentJournalSubject.value;
    if (!journal) return;
    this.currentJournalSubject.next({
      ...journal,
      steps: journal.steps.map(s => (s.id === step.id ? step : s))
    });
  }
}
