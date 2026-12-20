import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, TestRequest, provideHttpClientTesting } from '@angular/common/http/testing';
import { Router, provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { provideTranslateService, TranslateService } from '@ngx-translate/core';
import { By } from '@angular/platform-browser';
import { ReportListComponent } from './report-list.component';
import { AuthService } from '../../../../core/services/auth.service';
import { DateService } from '../../../../core/services/date.service';
import { NotificationService } from '../../../../core/services/notification.service';
import { Report, ReportFilter, ReportResult } from '../../../../core/models/report.model';
import { TpDataTableComponent } from '../../../../shared/components/data-table/data-table.component';
import { environment } from '../../../../../environments/environment';
import enJson from '../../../../../assets/i18n/en.json';

const base = `${environment.apiUrl}/reports`;
const report: Report = { id: 7, name: 'Sales', description: 'Sales report' };

const regionFilter: ReportFilter = { name: 'region', label: 'Region', type: 'TEXT', required: true };
const yearFilter: ReportFilter = { name: 'year', label: 'Year', type: 'NUMBER', required: false, defaultValue: '2026' };

function buildResult(overrides: Partial<ReportResult> = {}): ReportResult {
  return {
    columns: [
      { field: 'code', label: 'Code', type: 'STRING', sortable: true, hidden: false, width: '120px' },
      { field: 'total', label: 'Total', type: 'NUMBER', sortable: true, hidden: false },
      { field: 'internal', label: 'Internal', type: 'STRING', sortable: false, hidden: true },
    ],
    rows: [{ code: 'A1', total: 1234.5, internal: 'x' }],
    totalElements: 25,
    totalPages: 3,
    size: 10,
    number: 0,
    withoutDefinition: false,
    ...overrides,
  };
}

describe('ReportListComponent', () => {
  let http: HttpTestingController;
  let harness: RouterTestingHarness;
  let component: ReportListComponent;
  let canEdit: boolean;

  /** Opens the report page and answers the metadata and filter requests. */
  async function open(filters: ReportFilter[] = [regionFilter], url = '/reports/7'): Promise<void> {
    harness = await RouterTestingHarness.create();
    component = await harness.navigateByUrl(url, ReportListComponent);
    http.expectOne((r) => r.method === 'GET' && r.url === base).flush([report]);
    http.expectOne((r) => r.method === 'GET' && r.url === `${base}/7/filters`).flush(filters);
    harness.detectChanges();
  }

  const executeRequest = (): TestRequest => http.expectOne((r) => r.method === 'POST' && r.url === `${base}/7/execute`);
  const el = (): HTMLElement => harness.routeNativeElement as HTMLElement;
  const q = <T extends HTMLElement>(testId: string): T | null => el().querySelector<T>(`[data-testid="${testId}"]`);

  /** Runs the report through the "Ejecutar" button and answers with the given result. */
  async function execute(result: ReportResult = buildResult()): Promise<void> {
    q<HTMLButtonElement>('report-execute-btn')!.click();
    executeRequest().flush(result);
    harness.detectChanges();
    await harness.fixture.whenStable();
    harness.detectChanges();
  }

  const table = (): TpDataTableComponent<Record<string, string>> =>
    harness.fixture.debugElement.query(By.directive(TpDataTableComponent)).componentInstance as TpDataTableComponent<Record<string, string>>;

  beforeEach(async () => {
    canEdit = false;
    await TestBed.configureTestingModule({
      imports: [ReportListComponent],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([{ path: 'reports/:id', component: ReportListComponent }]),
        provideTranslateService({ lang: 'en', fallbackLang: 'en' }),
        { provide: AuthService, useValue: { hasAction: () => canEdit } },
      ],
    }).compileComponents();
    TestBed.inject(TranslateService).setTranslation('en', enJson);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    vi.restoreAllMocks();
    http.verify();
  });

  describe('execution', () => {
    it('does not load data until the user runs the report', async () => {
      await open([yearFilter]);
      http.expectNone((r) => r.url.endsWith('/execute'));
      expect(q('report-results-table')).toBeNull();
    });

    it('sends the filters, page 0, default size and no sort on "Ejecutar"', async () => {
      await open([yearFilter]);
      q<HTMLButtonElement>('report-execute-btn')!.click();
      const req = executeRequest();
      expect(req.request.body).toEqual({ year: '2026' });
      expect(req.request.params.get('page')).toBe('0');
      expect(req.request.params.get('size')).toBe('10');
      expect(req.request.params.has('sort')).toBe(false);
      req.flush(buildResult());
    });

    it('shows an alert when the execution fails', async () => {
      await open([yearFilter]);
      q<HTMLButtonElement>('report-execute-btn')!.click();
      executeRequest().flush({}, { status: 500, statusText: 'Server Error' });
      harness.detectChanges();
      expect(q('report-error')?.getAttribute('role')).toBe('alert');
    });
  });

  describe('result table', () => {
    it('maps the report columns to tp-data-table column definitions', async () => {
      await open([yearFilter]);
      await execute();
      expect(component.tableColumns()).toEqual([
        { key: 'code', header: 'Code', sortable: true, hidden: false, width: '120px' },
        { key: 'total', header: 'Total', sortable: true, hidden: false, width: undefined },
        { key: 'internal', header: 'Internal', sortable: false, hidden: true, width: undefined },
      ]);
      expect(table().totalElements).toBe(25);
    });

    it('formats DATE, DATETIME, NUMBER and BOOLEAN cells by column type', async () => {
      await open([yearFilter]);
      const dates = TestBed.inject(DateService);
      const result = buildResult({
        columns: [
          { field: 'd', label: 'D', type: 'DATE', sortable: false, hidden: false },
          { field: 'dt', label: 'DT', type: 'DATETIME', sortable: false, hidden: false },
          { field: 'n', label: 'N', type: 'NUMBER', sortable: false, hidden: false },
          { field: 't', label: 'T', type: 'BOOLEAN', sortable: false, hidden: false },
          { field: 'f', label: 'F', type: 'BOOLEAN', sortable: false, hidden: false },
          { field: 's', label: 'S', type: 'STRING', sortable: false, hidden: false },
        ],
        rows: [{ d: '2026-03-05', dt: '2026-03-05T10:30:00Z', n: 1234567.5, t: true, f: false, s: null }],
      });
      await execute(result);
      const [row] = component.tableRows();
      expect(row['d']).toBe(dates.formatDate('2026-03-05T12:00:00Z'));
      expect(row['dt']).toBe(dates.formatDateTime('2026-03-05T10:30:00Z'));
      expect(row['n']).toBe(new Intl.NumberFormat('en').format(1234567.5));
      expect(row['t']).toBe('Yes');
      expect(row['f']).toBe('No');
      expect(row['s']).toBe('');
    });

    it('re-runs execute on pageChange, pageSizeChange and sortChange', async () => {
      await open([yearFilter]);
      await execute();
      const dt = harness.fixture.debugElement.query(By.directive(TpDataTableComponent));

      dt.triggerEventHandler('pageChange', 1);
      let req = executeRequest();
      expect(req.request.params.get('page')).toBe('1');
      req.flush(buildResult({ number: 1 }));

      dt.triggerEventHandler('sortChange', { column: 'total', direction: 'desc' });
      req = executeRequest();
      expect(req.request.params.get('sort')).toBe('total,desc');
      req.flush(buildResult());

      dt.triggerEventHandler('pageSizeChange', 20);
      req = executeRequest();
      expect(req.request.params.get('size')).toBe('20');
      expect(req.request.params.get('sort')).toBe('total,desc');
      req.flush(buildResult({ size: 20 }));
    });

    it('goes back to page 0 when the sort or the page size changes', async () => {
      await open([yearFilter]);
      await execute();

      component.onPageChange(2);
      let req = executeRequest();
      expect(req.request.params.get('page')).toBe('2');
      req.flush(buildResult({ number: 2 }));

      component.onSortChange({ column: 'code', direction: 'asc' });
      req = executeRequest();
      expect(req.request.params.get('page')).toBe('0');
      expect(req.request.params.get('sort')).toBe('code,asc');
      req.flush(buildResult());
      expect(component.resultPage()).toBe(0);

      component.onPageChange(1);
      executeRequest().flush(buildResult({ number: 1 }));
      component.onPageSizeChange(50);
      req = executeRequest();
      expect(req.request.params.get('page')).toBe('0');
      expect(req.request.params.get('size')).toBe('50');
      req.flush(buildResult({ size: 50 }));
      expect(component.resultPage()).toBe(0);
    });
  });

  describe('URL state', () => {
    it('restores filters, page, size and sort from the URL and runs the report', async () => {
      harness = await RouterTestingHarness.create();
      component = await harness.navigateByUrl('/reports/7?f_region=EU&page=2&size=20&sort=total,desc', ReportListComponent);
      http.expectOne((r) => r.url === base).flush([report]);
      http.expectOne((r) => r.url === `${base}/7/filters`).flush([regionFilter]);

      const req = executeRequest();
      expect(req.request.body).toEqual({ region: 'EU' });
      expect(req.request.params.get('page')).toBe('1');
      expect(req.request.params.get('size')).toBe('20');
      expect(req.request.params.get('sort')).toBe('total,desc');
      req.flush(buildResult());
      expect(component.filterValues()['region']).toBe('EU');
    });

    it('mirrors the executed state in the URL', async () => {
      await open([regionFilter]);
      component.updateFilterValue('region', 'EU');
      await execute();
      await harness.fixture.whenStable();
      const router = TestBed.inject(Router);
      expect(router.url).toContain('f_region=EU');
    });
  });

  describe('required filters', () => {
    it('does not call execute and shows an accessible error when a required filter is empty', async () => {
      await open([regionFilter]);
      q<HTMLButtonElement>('report-execute-btn')!.click();
      harness.detectChanges();
      await harness.fixture.whenStable();
      http.expectNone((r) => r.url.endsWith('/execute'));

      const input = q<HTMLInputElement>('report-filter-region')!;
      const alert = el().querySelector('#filter-region-error');
      expect(alert?.getAttribute('role')).toBe('alert');
      expect(input.getAttribute('aria-invalid')).toBe('true');
      expect(input.getAttribute('aria-describedby')).toBe('filter-region-error');
      expect(el().querySelector(`label[for="${input.id}"]`)).not.toBeNull();
      expect(document.activeElement).toBe(input);
    });

    it('does not call export when a required filter is empty', async () => {
      await open([regionFilter]);
      component.updateFilterValue('region', 'EU');
      await execute();
      component.updateFilterValue('region', '');
      q<HTMLButtonElement>('report-export-csv')!.click();
      harness.detectChanges();
      http.expectNone((r) => r.url.includes('/export/'));
      expect(el().querySelector('#filter-region-error')).not.toBeNull();
    });

    it('links the date picker error to its input', async () => {
      await open([{ name: 'since', label: 'Since', type: 'DATE', required: true }]);
      q<HTMLButtonElement>('report-execute-btn')!.click();
      harness.detectChanges();
      const input = q<HTMLInputElement>('report-filter-since')!;
      expect(input.getAttribute('aria-invalid')).toBe('true');
      expect(input.getAttribute('aria-describedby')).toBe('filter-since-error');
      expect(input.id).toBe('filter-since');
    });
  });

  describe('default values', () => {
    it('pre-fills the filters with their default value and restores it on clear', async () => {
      await open([yearFilter]);
      expect(component.filterValues()['year']).toBe('2026');
      component.updateFilterValue('year', '1999');
      expect(component.filterValues()['year']).toBe('1999');

      q<HTMLButtonElement>('report-clear-btn')!.click();
      expect(component.filterValues()['year']).toBe('2026');
      expect(component.result()).toBeNull();
    });
  });

  describe('CSV export', () => {
    function stubDownload(): void {
      vi.spyOn(URL, 'createObjectURL').mockReturnValue('blob:report');
      vi.spyOn(URL, 'revokeObjectURL').mockImplementation(() => undefined);
      vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => undefined);
    }

    it('posts the filters to the CSV endpoint and notifies success', async () => {
      stubDownload();
      await open([yearFilter]);
      await execute();
      const notifications = TestBed.inject(NotificationService);
      const success = vi.spyOn(notifications, 'updateToSuccess');

      q<HTMLButtonElement>('report-export-csv')!.click();
      const req = http.expectOne((r) => r.method === 'POST' && r.url === `${base}/7/export/CSV`);
      expect(req.request.body).toEqual({ year: '2026' });
      req.flush(new Blob(['a;b'], { type: 'text/csv' }));
      expect(success).toHaveBeenCalledWith(expect.any(String), 'notification.export.success');
      expect(component.isExporting()).toBe(false);
    });

    it('reports the row limit message on a 400 response', async () => {
      stubDownload();
      await open([yearFilter]);
      await execute();
      const error = vi.spyOn(TestBed.inject(NotificationService), 'updateToError');

      q<HTMLButtonElement>('report-export-csv')!.click();
      http.expectOne((r) => r.url === `${base}/7/export/CSV`).flush(new Blob(['{}']), { status: 400, statusText: 'Bad Request' });
      expect(error).toHaveBeenCalledWith(expect.any(String), 'notification.export.limit');
      expect(component.isExporting()).toBe(false);
    });

    it('reports a generic error on other failures', async () => {
      stubDownload();
      await open([yearFilter]);
      await execute();
      const error = vi.spyOn(TestBed.inject(NotificationService), 'updateToError');

      q<HTMLButtonElement>('report-export-csv')!.click();
      http.expectOne((r) => r.url === `${base}/7/export/CSV`).flush(new Blob(['{}']), { status: 500, statusText: 'Server Error' });
      expect(error).toHaveBeenCalledWith(expect.any(String), 'notification.export.error');
    });
  });

  describe('edit definition button', () => {
    it('is hidden without REPORT_DEFINITION_WRITE', async () => {
      canEdit = false;
      await open();
      expect(q('report-edit-definition')).toBeNull();
    });

    it('links to the definition editor with REPORT_DEFINITION_WRITE', async () => {
      canEdit = true;
      await open();
      const link = q<HTMLAnchorElement>('report-edit-definition');
      expect(link).not.toBeNull();
      expect(link!.getAttribute('href')).toBe('/reports/7/definition');
    });
  });
});
