import { CommonModule } from '@angular/common';
import { HttpEventType } from '@angular/common/http';
import { Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';

import { ActionButtonDirective } from '../../../../atomic-design/atoms/action-button/action-button.directive';
import { HistoricalMigrationService } from '../../../../core/services/historical-migration.service';
import { saveBlob } from '../../../../shared/helpers/file-download.helpers';
import {
  HistoricalMigrationError,
  HistoricalMigrationResponse
} from '../../../../shared/models/dtos/historical-migration.dto';
import { migrationErrorMessage, reportFromError } from './historical-migration-error.helpers';

/** Configuración › Migración histórica: upload of the consolidated sales file by an administrator. */
@Component({
  selector: 'app-historical-migration-page',
  standalone: true,
  imports: [CommonModule, ActionButtonDirective],
  templateUrl: './historical-migration-page.component.html',
  styleUrl: './historical-migration-page.component.css'
})
export class HistoricalMigrationPageComponent {
  private readonly atrMigrationService = inject(HistoricalMigrationService);
  private readonly atrDestroyRef = inject(DestroyRef);

  readonly selectedFile = signal<File | null>(null);
  readonly importing = signal(false);
  readonly uploadProgress = signal(0);
  readonly importError = signal<string | null>(null);
  readonly report = signal<HistoricalMigrationResponse | null>(null);
  readonly templateLoading = signal(false);
  readonly templateError = signal<string | null>(null);
  readonly isReady = computed(() => this.selectedFile() !== null && !this.importing());

  onFileSelected(prmEvent: Event): void {
    const objInput = prmEvent.target as HTMLInputElement;
    const objFile = objInput.files?.[0] ?? null;
    this.report.set(null);
    this.importError.set(null);
    this.uploadProgress.set(0);

    if (objFile && !this.isAllowed(objFile)) {
      this.selectedFile.set(null);
      this.importError.set('Selecciona un archivo .csv o .xlsx.');
      objInput.value = '';
      return;
    }
    this.selectedFile.set(objFile);
  }

  importFile(): void {
    const objFile = this.selectedFile();
    if (!objFile || this.importing()) return;

    this.importing.set(true);
    this.importError.set(null);
    this.report.set(null);
    this.uploadProgress.set(0);

    this.atrMigrationService.importFile(objFile)
      .pipe(takeUntilDestroyed(this.atrDestroyRef))
      .subscribe({
        next: prmEvent => {
          if (prmEvent.type === HttpEventType.UploadProgress) {
            const total = prmEvent.total ?? objFile.size;
            this.uploadProgress.set(total > 0 ? Math.round((prmEvent.loaded * 100) / total) : 0);
            return;
          }
          if (prmEvent.type === HttpEventType.Response) {
            this.uploadProgress.set(100);
            this.importing.set(false);
            this.report.set(prmEvent.body);
          }
        },
        error: (prmError: unknown) => {
          this.importing.set(false);
          this.uploadProgress.set(0);
          const objReport = reportFromError(prmError);
          if (objReport) {
            this.report.set(objReport);
          } else {
            this.importError.set(migrationErrorMessage(prmError));
          }
        }
      });
  }

  downloadTemplate(): void {
    if (this.templateLoading()) return;
    this.templateLoading.set(true);
    this.templateError.set(null);
    this.atrMigrationService.downloadTemplate()
      .pipe(takeUntilDestroyed(this.atrDestroyRef))
      .subscribe({
        next: objFile => {
          this.templateLoading.set(false);
          saveBlob(objFile.blob, objFile.fileName);
        },
        error: (prmError: unknown) => {
          this.templateLoading.set(false);
          this.templateError.set(migrationErrorMessage(prmError));
        }
      });
  }

  clearFile(prmInput: HTMLInputElement): void {
    this.selectedFile.set(null);
    this.report.set(null);
    this.importError.set(null);
    this.uploadProgress.set(0);
    prmInput.value = '';
  }

  errorSummary(): HistoricalMigrationError[] {
    return this.report()?.errors ?? [];
  }

  statusLabel(): string {
    return this.report()?.status === 'IMPORTED'
      ? 'Archivo importado correctamente'
      : 'Archivo rechazado: no se importó ninguna fila';
  }

  private isAllowed(prmFile: File): boolean {
    return /\.(csv|xlsx)$/i.test(prmFile.name);
  }
}
