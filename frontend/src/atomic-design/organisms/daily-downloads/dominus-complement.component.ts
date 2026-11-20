import { Component, DestroyRef, Input, OnChanges, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { finalize } from 'rxjs';
import { DailyDownloadService } from '../../../core/services/daily-download.service';
import { createDominusDraft, DOMINUS_SECTIONS, dominusError, emptyDominusValue, validateDominusFile } from '../../../shared/helpers/dominus-complement.helpers';
import { saveBlob, DOWNLOAD_ERROR_MESSAGES } from '../../../shared/helpers/file-download.helpers';

@Component({
  selector: 'app-dominus-complement', standalone: true, imports: [FormsModule],
  templateUrl: './dominus-complement.component.html', styleUrl: './dominus-complement.component.css'
})
export class DominusComplementComponent implements OnChanges {
  @Input({ required: true }) date = '';
  readonly sections = DOMINUS_SECTIONS;
  draft = createDominusDraft('');
  file: File | null = null;
  readonly busy = signal(false);
  readonly error = signal('');
  readonly success = signal('');
  private readonly api = inject(DailyDownloadService);
  private readonly destroyRef = inject(DestroyRef);

  ngOnChanges(): void { this.draft = createDominusDraft(this.date); this.file = null; this.error.set(''); this.success.set(''); }
  selectFile(event: Event): void {
    this.file = (event.target as HTMLInputElement).files?.[0] ?? null;
    this.error.set(''); this.success.set('');
    try { validateDominusFile(this.file); } catch (error) { this.error.set(dominusError(error)); }
  }
  addRow(key: string): void {
    if (this.draft.sections[key].rows.length < 20) this.draft.sections[key].rows.push({ concept: '', values: emptyDominusValue() });
  }
  generate(): void {
    if (this.busy()) return;
    this.error.set(''); this.success.set('');
    try {
      validateDominusFile(this.file);
      const request = this.api.downloadDominusComplement(this.file!, this.draft);
      this.busy.set(true);
      request.pipe(takeUntilDestroyed(this.destroyRef), finalize(() => this.busy.set(false))).subscribe({
        next: result => {
          try { saveBlob(result.content, result.fileName); this.success.set('PDF Dominus con complemento descargado. El original conserva sus páginas.'); }
          catch { this.error.set(DOWNLOAD_ERROR_MESSAGES.save); }
        }, error: error => this.error.set(dominusError(error))
      });
    } catch (error) { this.error.set(dominusError(error)); }
  }
}
