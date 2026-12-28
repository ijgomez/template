import { TestBed } from '@angular/core/testing';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideHttpClient } from '@angular/common/http';
import { SqlEditorService } from './sql-editor.service';
import { SqlExecutionResponse, SqlHistory } from '../models/sql-editor.model';
import { Page } from '../models/page.model';
import { environment } from '../../../environments/environment';

describe('SqlEditorService', () => {
  let service: SqlEditorService;
  let httpMock: HttpTestingController;
  const baseUrl = `${environment.apiUrl}/administration/sql-editor`;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(SqlEditorService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('should POST the script to /execute', () => {
    const response: SqlExecutionResponse = {
      status: 'SUCCESS',
      durationMs: 5,
      results: [],
      error: null,
    };
    service.execute('select 1').subscribe((r) => expect(r).toEqual(response));
    const req = httpMock.expectOne(`${baseUrl}/execute`);
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({ sql: 'select 1' });
    req.flush(response);
  });

  it('should GET history with pagination and sort', () => {
    const page: Page<SqlHistory> = {
      content: [{ id: 1, sqlText: 'select 1', status: 'SUCCESS', durationMs: 3, createdAt: '2026-01-01T00:00:00Z' }],
      page: { size: 10, number: 0, totalElements: 1, totalPages: 1 },
    };
    service.findHistory(0, 10, 'createdAt,desc').subscribe((p) => expect(p).toEqual(page));
    const req = httpMock.expectOne((r) => r.url === `${baseUrl}/history`);
    expect(req.request.method).toBe('GET');
    expect(req.request.params.get('page')).toBe('0');
    expect(req.request.params.get('size')).toBe('10');
    expect(req.request.params.get('sort')).toBe('createdAt,desc');
    req.flush(page);
  });

  it('should omit sort when not provided', () => {
    service.findHistory(1, 5).subscribe();
    const req = httpMock.expectOne((r) => r.url === `${baseUrl}/history`);
    expect(req.request.params.has('sort')).toBe(false);
    req.flush({ content: [], page: { size: 5, number: 1, totalElements: 0, totalPages: 0 } });
  });

  it('should DELETE a history entry', () => {
    service.deleteHistory(7).subscribe();
    const req = httpMock.expectOne(`${baseUrl}/history/7`);
    expect(req.request.method).toBe('DELETE');
    req.flush(null);
  });
});
