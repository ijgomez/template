import { TestBed } from '@angular/core/testing';
import { provideTranslateService, TranslateService } from '@ngx-translate/core';
import { vi } from 'vitest';
import { CsvExportService } from './csv-export.service';
import { DateService } from './date.service';

describe('CsvExportService', () => {
  let service: CsvExportService;
  let capturedBlob: Blob | undefined;
  let clickCount: number;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideTranslateService({ lang: 'en', fallbackLang: 'en' })],
    });
    service = TestBed.inject(CsvExportService);
    capturedBlob = undefined;
    clickCount = 0;

    vi.spyOn(URL, 'createObjectURL').mockImplementation((obj: Blob | MediaSource) => {
      capturedBlob = obj as Blob;
      return 'blob:mock-url';
    });
    vi.spyOn(URL, 'revokeObjectURL').mockImplementation(() => undefined);
    vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => {
      clickCount++;
    });
  });

  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('should be created', () => {
    expect(service).toBeTruthy();
  });

  it('should expose the selected language and the user time zone as export options', () => {
    const translate = TestBed.inject(TranslateService);
    vi.spyOn(translate, 'getCurrentLang').mockReturnValue('es');
    vi.spyOn(TestBed.inject(DateService), 'getUserTimezone').mockReturnValue('Europe/Madrid');

    expect(service.exportOptions()).toEqual({ lang: 'es', timeZone: 'Europe/Madrid' });
  });

  it('should fall back to the default language when none is selected', () => {
    const translate = TestBed.inject(TranslateService);
    vi.spyOn(translate, 'getCurrentLang').mockReturnValue('');

    expect(service.exportOptions().lang).toBe('en');
  });

  it('should download the received blob without altering it, and revoke the URL', () => {
    const blob = new Blob(['a;b'], { type: 'text/csv;charset=UTF-8' });

    service.download(blob, 'users');

    expect(capturedBlob).toBe(blob);
    expect(clickCount).toBe(1);
    expect(URL.revokeObjectURL).toHaveBeenCalledWith('blob:mock-url');
  });

  it('should set the download filename with a date-stamped .csv extension', () => {
    const appendSpy = vi.spyOn(document.body, 'appendChild');

    service.download(new Blob(['x']), 'my-report');

    const anchor = appendSpy.mock.calls[0][0] as HTMLAnchorElement;
    expect(anchor.download).toMatch(/^my-report_\d{4}-\d{2}-\d{2}\.csv$/);
    expect(anchor.href).toContain('blob:mock-url');
  });
});
