import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, TestRequest, provideHttpClientTesting } from '@angular/common/http/testing';
import { ActivatedRoute, Router, convertToParamMap, provideRouter } from '@angular/router';
import { provideTranslateService, TranslateService } from '@ngx-translate/core';
import { ReportDefinitionFormComponent } from './report-definition-form.component';
import { NotificationService } from '../../../../core/services/notification.service';
import { ReportDefinition, ReportResult } from '../../../../core/models/report.model';
import enJson from '../../../../../assets/i18n/en.json';

const DEFINITION_JSON = JSON.stringify({
  schemaVersion: 1,
  filters: [
    { name: 'year', label: 'Year', type: 'NUMBER', defaultValue: '2026' },
    { name: 'region', label: 'Region', type: 'TEXT' },
  ],
  query: { language: 'SQL', dataSource: 'default', text: 'select 1' },
  columns: [],
});

const stored: ReportDefinition = {
  reportId: 7,
  schemaVersion: 1,
  definition: DEFINITION_JSON,
  createdAt: '2026-01-01T00:00:00Z',
  lastModifiedAt: '2026-01-02T00:00:00Z',
};

const testResult: ReportResult = {
  columns: [{ field: 'n', label: 'Number', type: 'NUMBER', sortable: false, hidden: false }],
  rows: [{ n: 1 }],
  totalElements: 1,
  totalPages: 1,
  size: 10,
  number: 0,
  withoutDefinition: false,
};

describe('ReportDefinitionFormComponent', () => {
  let fixture: ComponentFixture<ReportDefinitionFormComponent>;
  let component: ReportDefinitionFormComponent;
  let http: HttpTestingController;
  let notifications: NotificationService;

  async function setup(id: string | null = '7'): Promise<void> {
    await TestBed.configureTestingModule({
      imports: [ReportDefinitionFormComponent],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        provideTranslateService({ lang: 'en', fallbackLang: 'en' }),
        { provide: ActivatedRoute, useValue: { snapshot: { paramMap: convertToParamMap(id ? { id } : {}) } } },
      ],
    }).compileComponents();
    TestBed.inject(TranslateService).setTranslation('en', enJson);
    http = TestBed.inject(HttpTestingController);
    notifications = TestBed.inject(NotificationService);
    fixture = TestBed.createComponent(ReportDefinitionFormComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  }

  const definitionRequest = (method: string): TestRequest =>
    http.expectOne((r) => r.method === method && r.url.endsWith('/reports/7/definition'));

  const el = (): HTMLElement => fixture.nativeElement as HTMLElement;
  const q = <T extends HTMLElement>(testId: string): T | null => el().querySelector<T>(`[data-testid="${testId}"]`);

  async function loadDefinition(body: ReportDefinition | null = stored): Promise<void> {
    definitionRequest('GET').flush(body, body ? { status: 200, statusText: 'OK' } : { status: 204, statusText: 'No Content' });
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
  }

  const textarea = (): HTMLTextAreaElement => q<HTMLTextAreaElement>('definition-json')!;

  async function typeJson(text: string): Promise<void> {
    const area = textarea();
    area.value = text;
    area.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
  }

  afterEach(() => http.verify());

  it('loads the definition and shows it pretty-printed in the editor', async () => {
    await setup();
    await loadDefinition();
    expect(textarea().value).toBe(JSON.stringify(JSON.parse(DEFINITION_JSON), null, 2));
    expect(textarea().disabled).toBe(false);
  });

  it('shows an empty definition template when the report has none (204)', async () => {
    await setup();
    await loadDefinition(null);
    const parsed = JSON.parse(textarea().value);
    expect(parsed.schemaVersion).toBe(1);
    expect(parsed.query.language).toBe('SQL');
  });

  it('reports a load failure through a notification', async () => {
    await setup();
    const spy = vi.spyOn(notifications, 'showError');
    definitionRequest('GET').flush({}, { status: 500, statusText: 'Server Error' });
    expect(spy).toHaveBeenCalledWith('reports.definition.errors.loadFailed');
  });

  it('shows an alert and does not call the API when the route id is invalid', async () => {
    await setup('abc');
    fixture.detectChanges();
    http.expectNone((r) => r.url.includes('/definition'));
    const alert = q('definition-errors');
    expect(alert?.getAttribute('role')).toBe('alert');
    expect(alert?.textContent).toContain('Invalid report identifier');
  });

  it('shows the invalid JSON error locally on save without calling the API', async () => {
    await setup();
    await loadDefinition();
    await typeJson('{ not json');
    q<HTMLButtonElement>('definition-btn-save')!.click();
    fixture.detectChanges();
    http.expectNone((r) => r.method === 'PUT');
    expect(q('definition-errors')).not.toBeNull();
  });

  it('saves the editor text and notifies success', async () => {
    await setup();
    await loadDefinition();
    const spy = vi.spyOn(notifications, 'showSuccess');
    q<HTMLButtonElement>('definition-btn-save')!.click();
    const req = definitionRequest('PUT');
    expect(JSON.parse(req.request.body as string)).toEqual(JSON.parse(DEFINITION_JSON));
    req.flush(stored);
    fixture.detectChanges();
    expect(spy).toHaveBeenCalledWith('reports.definition.saved');
    expect(q('definition-errors')).toBeNull();
  });

  it('lists the server validation errors with role=alert, focus and aria-describedby', async () => {
    await setup();
    await loadDefinition();
    q<HTMLButtonElement>('definition-btn-save')!.click();
    definitionRequest('PUT').flush(
      { errors: ['Query is empty', 'Unknown column type'], definition: null },
      { status: 400, statusText: 'Bad Request' },
    );
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    const alert = q('definition-errors')!;
    expect(alert.getAttribute('role')).toBe('alert');
    expect(alert.querySelectorAll('li').length).toBe(2);
    expect(alert.textContent).toContain('Query is empty');
    expect(document.activeElement).toBe(alert);
    expect(textarea().getAttribute('aria-invalid')).toBe('true');
    expect(textarea().getAttribute('aria-describedby')).toBe('definition-errors');
  });

  it('generates test inputs from the filters, prefilled with defaults, with labels', async () => {
    await setup();
    await loadDefinition();
    const year = q<HTMLInputElement>('definition-filter-year')!;
    expect(year.value).toBe('2026');
    expect(year.type).toBe('number');
    expect(el().querySelector(`label[for="${year.id}"]`)?.textContent).toContain('Year');
    expect(q<HTMLInputElement>('definition-filter-region')!.type).toBe('text');
  });

  it('tests the definition without saving, sending typed filter values, and shows the preview', async () => {
    await setup();
    await loadDefinition();
    const region = q<HTMLInputElement>('definition-filter-region')!;
    region.value = 'EU';
    region.dispatchEvent(new Event('input'));
    fixture.detectChanges();

    q<HTMLButtonElement>('definition-btn-test')!.click();
    const req = http.expectOne((r) => r.method === 'POST' && r.url.endsWith('/reports/7/definition/test'));
    expect(req.request.body.definition).toEqual(JSON.parse(DEFINITION_JSON));
    expect(req.request.body.filterValues).toEqual({ year: '2026', region: 'EU' });
    http.expectNone((r) => r.method === 'PUT');
    req.flush(testResult);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    expect(q('definition-preview-table')).not.toBeNull();
  });

  it('shows the errors of a failed test as an alert', async () => {
    await setup();
    await loadDefinition();
    q<HTMLButtonElement>('definition-btn-test')!.click();
    http
      .expectOne((r) => r.url.endsWith('/definition/test'))
      .flush({ errors: ['Syntax error'], result: null }, { status: 400, statusText: 'Bad Request' });
    fixture.detectChanges();
    expect(q('definition-errors')?.textContent).toContain('Syntax error');
    expect(q('definition-preview-table')).toBeNull();
  });

  it('navigates back to the report', async () => {
    await setup();
    await loadDefinition();
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    q<HTMLButtonElement>('definition-btn-back')!.click();
    expect(navigate).toHaveBeenCalledWith(['/reports', 7]);
  });

  it('disables the actions while the definition is loading', async () => {
    await setup();
    expect(q<HTMLButtonElement>('definition-btn-save')!.disabled).toBe(true);
    expect(q<HTMLButtonElement>('definition-btn-test')!.disabled).toBe(true);
    await loadDefinition();
    expect(q<HTMLButtonElement>('definition-btn-save')!.disabled).toBe(false);
    expect(component.loading()).toBe(false);
  });
});
