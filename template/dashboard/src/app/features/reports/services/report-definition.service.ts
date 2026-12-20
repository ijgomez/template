import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpErrorResponse, HttpHeaders } from '@angular/common/http';
import { Observable, catchError, map, of, throwError } from 'rxjs';
import { environment } from '../../../../environments/environment';
import {
  ReportDefinition,
  ReportDefinitionSaveResult,
  ReportDefinitionTestRequest,
  ReportDefinitionTestResult,
  ReportResult,
} from '../../../core/models/report.model';

/**
 * Service for the declarative definition of a report: read, save and test.
 * Validation errors (HTTP 400) are returned as values, not thrown.
 */
@Injectable({ providedIn: 'root' })
export class ReportDefinitionService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = `${environment.apiUrl}/reports`;

  /**
   * Reads the definition of a report. Emits `null` when the report has none (HTTP 204).
   */
  get(reportId: number): Observable<ReportDefinition | null> {
    return this.http
      .get<ReportDefinition | null>(`${this.baseUrl}/${reportId}/definition`)
      .pipe(map((definition) => definition ?? null));
  }

  /**
   * Validates and saves the definition. `json` is the definition document as JSON text.
   */
  save(reportId: number, json: string): Observable<ReportDefinitionSaveResult> {
    const headers = new HttpHeaders({ 'Content-Type': 'application/json' });
    return this.http
      .put<ReportDefinition>(`${this.baseUrl}/${reportId}/definition`, json, { headers })
      .pipe(
        map((definition): ReportDefinitionSaveResult => ({ errors: [], definition })),
        catchError((err: unknown) => this.validationErrors<ReportDefinitionSaveResult>(err)),
      );
  }

  /**
   * Validates and runs a definition with a low row limit, without saving it.
   */
  test(reportId: number, request: ReportDefinitionTestRequest): Observable<ReportDefinitionTestResult> {
    return this.http
      .post<ReportResult>(`${this.baseUrl}/${reportId}/definition/test`, request)
      .pipe(
        map((result): ReportDefinitionTestResult => ({ errors: [], result })),
        catchError((err: unknown) => this.validationErrors<ReportDefinitionTestResult>(err)),
      );
  }

  /**
   * Turns a 400 response with `errors` into a value; rethrows any other error.
   * The `authInterceptor` rethrows HTTP errors wrapped as `{ status, messageKey, originalError }`,
   * so the original `HttpErrorResponse` is read from `originalError` when present.
   */
  private validationErrors<T extends { errors: string[] }>(err: unknown): Observable<T> {
    const response = err instanceof HttpErrorResponse ? err : (err as { originalError?: unknown } | null)?.originalError;
    if (response instanceof HttpErrorResponse && response.status === 400 && Array.isArray(response.error?.errors)) {
      return of(response.error as T);
    }
    return throwError(() => err);
  }
}
