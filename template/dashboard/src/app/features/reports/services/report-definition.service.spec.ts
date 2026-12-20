import { TestBed } from '@angular/core/testing';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { ReportDefinitionService } from './report-definition.service';
import { authInterceptor } from '../../../core/interceptors/auth.interceptor';
import { AuthService } from '../../../core/services/auth.service';
import { ReportDefinition, ReportResult } from '../../../core/models/report.model';
import { environment } from '../../../../environments/environment';

describe('ReportDefinitionService', () => {
  let service: ReportDefinitionService;
  let httpMock: HttpTestingController;
  const url = `${environment.apiUrl}/reports/7/definition`;

  const definition: ReportDefinition = {
    reportId: 7,
    schemaVersion: 1,
    definition: '{"schemaVersion":1}',
    createdAt: '2026-01-01T00:00:00Z',
    lastModifiedAt: '2026-01-02T00:00:00Z',
  };
  const result: ReportResult = {
    columns: [],
    rows: [],
    totalElements: 0,
    totalPages: 0,
    size: 10,
    number: 0,
    withoutDefinition: false,
  };

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(ReportDefinitionService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => httpMock.verify());

  describe('get', () => {
    it('should GET the definition', () => {
      let received: ReportDefinition | null | undefined;
      service.get(7).subscribe((d) => (received = d));
      const req = httpMock.expectOne(url);
      expect(req.request.method).toBe('GET');
      req.flush(definition);
      expect(received).toEqual(definition);
    });

    it('should emit null when the report has no definition (204)', () => {
      let received: ReportDefinition | null | undefined;
      service.get(7).subscribe((d) => (received = d));
      httpMock.expectOne(url).flush(null, { status: 204, statusText: 'No Content' });
      expect(received).toBeNull();
    });

    it('should propagate other errors', () => {
      let status = 0;
      service.get(7).subscribe({ error: (e) => (status = e.status) });
      httpMock.expectOne(url).flush({}, { status: 500, statusText: 'Server Error' });
      expect(status).toBe(500);
    });
  });

  describe('save', () => {
    it('should PUT the JSON text as application/json and return the saved definition', () => {
      const json = '{"schemaVersion":1}';
      let outcome: { errors: string[]; definition: ReportDefinition | null } | undefined;
      service.save(7, json).subscribe((o) => (outcome = o));
      const req = httpMock.expectOne(url);
      expect(req.request.method).toBe('PUT');
      expect(req.request.body).toBe(json);
      expect(req.request.headers.get('Content-Type')).toBe('application/json');
      req.flush(definition);
      expect(outcome).toEqual({ errors: [], definition });
    });

    it('should return the validation errors as a value on 400', () => {
      const body = { errors: ['reports.definition.errors.query', 'other'], definition: null };
      let outcome: { errors: string[]; definition: ReportDefinition | null } | undefined;
      let failed = false;
      service.save(7, '{}').subscribe({ next: (o) => (outcome = o), error: () => (failed = true) });
      httpMock.expectOne(url).flush(body, { status: 400, statusText: 'Bad Request' });
      expect(failed).toBe(false);
      expect(outcome).toEqual(body);
    });

    it('should return the validation errors when the error arrives wrapped by the auth interceptor', () => {
      // Arrange: the authInterceptor rethrows HTTP errors as { status, messageKey, originalError }
      TestBed.resetTestingModule();
      TestBed.configureTestingModule({
        providers: [provideHttpClient(withInterceptors([authInterceptor])), provideHttpClientTesting()],
      });
      vi.spyOn(TestBed.inject(AuthService), 'getAccessToken').mockReturnValue(null);
      const wrappedService = TestBed.inject(ReportDefinitionService);
      const wrappedHttp = TestBed.inject(HttpTestingController);
      const body = { errors: ['query.language HQL is not supported yet'], definition: null };
      let outcome: { errors: string[]; definition: ReportDefinition | null } | undefined;
      let failed = false;

      // Act
      wrappedService.save(7, '{}').subscribe({ next: (o) => (outcome = o), error: () => (failed = true) });
      wrappedHttp.expectOne(url).flush(body, { status: 400, statusText: 'Bad Request' });

      // Assert
      expect(failed).toBe(false);
      expect(outcome).toEqual(body);
      wrappedHttp.verify();
      httpMock = wrappedHttp;
    });

    it('should rethrow a 400 without an errors list', () => {
      let status = 0;
      service.save(7, '{}').subscribe({ error: (e) => (status = e.status) });
      httpMock.expectOne(url).flush({ message: 'x' }, { status: 400, statusText: 'Bad Request' });
      expect(status).toBe(400);
    });

    it('should rethrow non-400 errors', () => {
      let status = 0;
      service.save(7, '{}').subscribe({ error: (e) => (status = e.status) });
      httpMock.expectOne(url).flush({}, { status: 403, statusText: 'Forbidden' });
      expect(status).toBe(403);
    });
  });

  describe('test', () => {
    const request = { definition: { schemaVersion: 1 }, filterValues: { year: '2026' } };

    it('should POST the request to /definition/test and return the result', () => {
      let outcome: { errors: string[]; result: ReportResult | null } | undefined;
      service.test(7, request).subscribe((o) => (outcome = o));
      const req = httpMock.expectOne(`${url}/test`);
      expect(req.request.method).toBe('POST');
      expect(req.request.body).toEqual(request);
      req.flush(result);
      expect(outcome).toEqual({ errors: [], result });
    });

    it('should return the validation errors as a value on 400', () => {
      const body = { errors: ['bad query'], result: null };
      let outcome: { errors: string[]; result: ReportResult | null } | undefined;
      service.test(7, request).subscribe((o) => (outcome = o));
      httpMock.expectOne(`${url}/test`).flush(body, { status: 400, statusText: 'Bad Request' });
      expect(outcome).toEqual(body);
    });

    it('should rethrow non-400 errors', () => {
      let status = 0;
      service.test(7, request).subscribe({ error: (e) => (status = e.status) });
      httpMock.expectOne(`${url}/test`).flush({}, { status: 500, statusText: 'Server Error' });
      expect(status).toBe(500);
    });
  });
});
