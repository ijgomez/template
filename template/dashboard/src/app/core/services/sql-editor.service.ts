import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { SqlExecutionRequest, SqlExecutionResponse, SqlHistory } from '../models/sql-editor.model';
import { Page } from '../models/page.model';

/**
 * Client for the SQL editor API: script execution and per-user history.
 */
@Injectable({ providedIn: 'root' })
export class SqlEditorService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = `${environment.apiUrl}/administration/sql-editor`;

  /** Executes a SQL script. A validation rejection is returned as HTTP 400. */
  execute(sql: string): Observable<SqlExecutionResponse> {
    const body: SqlExecutionRequest = { sql };
    return this.http.post<SqlExecutionResponse>(`${this.baseUrl}/execute`, body);
  }

  /** Retrieves a page of the authenticated user's execution history. */
  findHistory(page: number, size: number, sort?: string): Observable<Page<SqlHistory>> {
    let params = new HttpParams().set('page', page.toString()).set('size', size.toString());
    if (sort) {
      params = params.set('sort', sort);
    }
    return this.http.get<Page<SqlHistory>>(`${this.baseUrl}/history`, { params });
  }

  /** Deletes one of the authenticated user's history entries. */
  deleteHistory(id: number): Observable<void> {
    return this.http.delete<void>(`${this.baseUrl}/history/${id}`);
  }
}
