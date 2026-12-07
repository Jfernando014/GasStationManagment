import { HttpResponse } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { vi } from 'vitest';

import { HistoricalMigrationService } from '../../../../core/services/historical-migration.service';
import { ApiError } from '../../../../shared/models/api-error.model';
import { HistoricalMigrationResponse } from '../../../../shared/models/dtos/historical-migration.dto';
import { HistoricalMigrationPageComponent } from './historical-migration-page.component';

const REJECTED_REPORT: HistoricalMigrationResponse = {
  status: 'REJECTED',
  totalRows: 2,
  importedRows: 0,
  skippedRows: 0,
  rejectedRows: 2,
  errors: [
    { lineNumber: 3, field: 'consecutivo', message: 'El consecutivo ya existe' },
    { lineNumber: 4, field: 'fecha', message: 'La fecha no es válida' }
  ]
};

const IMPORTED_REPORT: HistoricalMigrationResponse = {
  status: 'IMPORTED',
  totalRows: 2,
  importedRows: 2,
  skippedRows: 0,
  rejectedRows: 0,
  errors: []
};

describe('HistoricalMigrationPageComponent', () => {
  let migrationService: {
    importFile: ReturnType<typeof vi.fn>;
    downloadTemplate: ReturnType<typeof vi.fn>;
  };

  function create() {
    const fixture = TestBed.createComponent(HistoricalMigrationPageComponent);
    fixture.detectChanges();
    return fixture;
  }

  function fileEvent(prmFile: File): Event {
    const objInput = document.createElement('input');
    Object.defineProperty(objInput, 'files', { value: [prmFile] });
    return { target: objInput } as unknown as Event;
  }

  beforeEach(async () => {
    migrationService = {
      importFile: vi.fn(),
      downloadTemplate: vi.fn()
    };

    await TestBed.configureTestingModule({
      imports: [HistoricalMigrationPageComponent],
      providers: [{ provide: HistoricalMigrationService, useValue: migrationService }]
    }).compileComponents();
  });

  it('shows the report of a rejected file with each row error', () => {
    migrationService.importFile.mockReturnValue(throwError(() => new ApiError(422, {}, REJECTED_REPORT)));
    const fixture = create();
    const component = fixture.componentInstance;

    component.onFileSelected(fileEvent(new File(['data'], 'historico.csv')));
    component.importFile();
    fixture.detectChanges();

    expect(component.report()).toEqual(REJECTED_REPORT);
    expect(component.importError()).toBeNull();
    expect(fixture.nativeElement.textContent).toContain('Archivo rechazado');
    expect(fixture.nativeElement.textContent).toContain('El consecutivo ya existe');
    expect(fixture.nativeElement.textContent).toContain('La fecha no es válida');
  });

  it('shows the imported summary after a successful upload', () => {
    migrationService.importFile.mockReturnValue(of(new HttpResponse({ body: IMPORTED_REPORT, status: 200 })));
    const fixture = create();
    const component = fixture.componentInstance;

    component.onFileSelected(fileEvent(new File(['data'], 'historico.xlsx')));
    component.importFile();
    fixture.detectChanges();

    expect(component.report()).toEqual(IMPORTED_REPORT);
    expect(component.importing()).toBe(false);
    expect(fixture.nativeElement.textContent).toContain('Archivo importado correctamente');
  });

  it('rejects a file with an extension other than csv or xlsx', () => {
    const fixture = create();
    const component = fixture.componentInstance;

    component.onFileSelected(fileEvent(new File(['data'], 'historico.txt')));
    fixture.detectChanges();

    expect(component.selectedFile()).toBeNull();
    expect(component.importError()).toBe('Selecciona un archivo .csv o .xlsx.');
  });
});
