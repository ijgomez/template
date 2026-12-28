import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideTranslateService } from '@ngx-translate/core';
import { SqlEditorComponent } from './sql-editor.component';
import { SqlExecutionResponse, SqlStatementResult } from '../../../../core/models/sql-editor.model';
import { environment } from '../../../../../environments/environment';

/**
 * Component tests for the SQL editor screen. The history panel and the Execute button
 * property are covered by their own specs.
 */
describe('SqlEditorComponent', () => {
  let fixture: ComponentFixture<SqlEditorComponent>;
  let component: SqlEditorComponent;
  let http: HttpTestingController;
  const baseUrl = `${environment.apiUrl}/administration/sql-editor`;

  const query: SqlStatementResult = {
    position: 1, statement: 'select a, b from t', type: 'QUERY', columns: ['a', 'b'],
    rows: [[1, 'x'], [null, 'y']], truncated: false, affectedRows: null, durationMs: 3, rolledBack: false,
  };
  const update: SqlStatementResult = {
    position: 2, statement: 'update t set a = 1', type: 'UPDATE', columns: null, rows: null,
    truncated: false, affectedRows: 5, durationMs: 2, rolledBack: false,
  };

  function byTestId<T extends HTMLElement = HTMLElement>(id: string): T | null {
    return fixture.nativeElement.querySelector(`[data-testid="${id}"]`);
  }

  function typeSql(value: string): void {
    const textarea = byTestId<HTMLTextAreaElement>('sql-editor-input')!;
    textarea.value = value;
    textarea.dispatchEvent(new Event('input'));
    fixture.detectChanges();
  }

  async function selectFile(name: string, content: string, expected: () => boolean): Promise<void> {
    const input = byTestId<HTMLInputElement>('sql-editor-file-input')!;
    const file = new File([content], name, { type: 'text/plain' });
    Object.defineProperty(input, 'files', { value: [file], configurable: true });
    input.dispatchEvent(new Event('change'));
    // File.text() resolves outside Angular's zone: wait for the component to react.
    await vi.waitFor(() => {
      fixture.detectChanges();
      if (!expected()) {
        throw new Error('file not processed');
      }
    });
  }

  function flushHistory(): void {
    http.match(r => r.url === `${baseUrl}/history` && r.method === 'GET')
      .forEach(r => r.flush({ content: [], page: { size: 10, number: 0, totalElements: 0, totalPages: 0 } }));
  }

  function respond(response: SqlExecutionResponse): void {
    http.expectOne(`${baseUrl}/execute`).flush(response);
    flushHistory();
    fixture.detectChanges();
  }

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [SqlEditorComponent],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideTranslateService({ lang: 'en', fallbackLang: 'en' }),
      ],
    }).compileComponents();
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(SqlEditorComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
    flushHistory();
  });

  describe('results', () => {
    it('should render a table for SELECT and a read-only textarea for UPDATE, in order', () => {
      typeSql('select a, b from t; update t set a = 1');
      byTestId('sql-editor-execute')!.click();
      respond({ status: 'SUCCESS', durationMs: 5, results: [query, update], error: null });

      const results = byTestId('sql-editor-results')!;
      const table = byTestId('sql-editor-result-1')!;
      const text = byTestId<HTMLTextAreaElement>('sql-editor-result-2-text')!;
      expect(table.querySelectorAll('tbody tr').length).toBe(2);
      expect(text.readOnly).toBe(true);
      expect(text.value).toContain('sqlEditor.result.affectedRows');
      expect(table.compareDocumentPosition(byTestId('sql-editor-result-2')!) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
      expect(results.getAttribute('aria-live')).toBe('polite');
    });

    it('should show NULL in italics and the truncation notice', () => {
      typeSql('select a, b from t');
      byTestId('sql-editor-execute')!.click();
      respond({ status: 'SUCCESS', durationMs: 5, results: [{ ...query, truncated: true }], error: null });

      const nulls = fixture.nativeElement.querySelectorAll('em[data-testid="sql-editor-null"]');
      expect(nulls.length).toBe(1);
      expect(nulls[0].textContent).toBe('NULL');
      expect(byTestId('sql-editor-result-1-truncated')).not.toBeNull();
      expect(byTestId('sql-editor-result-1-summary')!.textContent).toContain('sqlEditor.result.rowCount');
    });

    it('should show a statement error as an alert with rollback notice', () => {
      typeSql('select 1; bad');
      byTestId('sql-editor-execute')!.click();
      respond({
        status: 'FAILED', durationMs: 1, results: [],
        error: { position: 2, statement: 'bad', message: 'syntax error' },
      });

      const error = byTestId('sql-editor-error')!;
      expect(error.getAttribute('role')).toBe('alert');
      expect(byTestId<HTMLTextAreaElement>('sql-editor-error-text')!.value).toContain('syntax error');
    });

    it('should show the backend message on HTTP 400', () => {
      typeSql('drop table t');
      byTestId('sql-editor-execute')!.click();
      http.expectOne(`${baseUrl}/execute`).flush({ message: 'Statement not allowed' }, { status: 400, statusText: 'Bad Request' });
      flushHistory();
      fixture.detectChanges();

      expect(byTestId('sql-editor-error')!.getAttribute('role')).toBe('alert');
      expect(byTestId<HTMLTextAreaElement>('sql-editor-error-text')!.value).toContain('Statement not allowed');
    });
  });

  describe('execution state', () => {
    it('should disable Execute and show progress while running', () => {
      typeSql('select 1');
      byTestId('sql-editor-execute')!.click();
      fixture.detectChanges();

      expect(byTestId<HTMLButtonElement>('sql-editor-execute')!.disabled).toBe(true);
      expect(byTestId('sql-editor-progress')).not.toBeNull();
      respond({ status: 'SUCCESS', durationMs: 1, results: [], error: null });
      expect(byTestId('sql-editor-progress')).toBeNull();
    });

    it('should clear the text and the results', () => {
      typeSql('select a, b from t');
      byTestId('sql-editor-execute')!.click();
      respond({ status: 'SUCCESS', durationMs: 1, results: [query], error: null });

      byTestId('sql-editor-clear')!.click();
      fixture.detectChanges();

      expect(byTestId<HTMLTextAreaElement>('sql-editor-input')!.value).toBe('');
      expect(byTestId('sql-editor-result-1')).toBeNull();
    });

    it('should execute with Ctrl+Enter and Cmd+Enter but not with Enter alone', () => {
      typeSql('select 1');
      const textarea = byTestId('sql-editor-input')!;

      textarea.dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter' }));
      http.expectNone(`${baseUrl}/execute`);

      textarea.dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter', ctrlKey: true }));
      http.expectOne(`${baseUrl}/execute`).flush({ status: 'SUCCESS', durationMs: 1, results: [], error: null });
      flushHistory();
      fixture.detectChanges();

      textarea.dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter', metaKey: true }));
      http.expectOne(`${baseUrl}/execute`).flush({ status: 'SUCCESS', durationMs: 1, results: [], error: null });
      flushHistory();
    });
  });

  describe('file loading', () => {
    it('should load into an empty editor without confirmation and without HTTP calls', async () => {
      await selectFile('script.sql', 'select 42', () => component.sql() === 'select 42');

      expect(component.sql()).toBe('select 42');
      expect(byTestId('sql-editor-replace-modal')).toBeNull();
      http.expectNone(r => r.url.startsWith(baseUrl));
    });

    it('should ask for confirmation before replacing existing text', async () => {
      typeSql('select 1');
      await selectFile('script.sql', 'select 2', () => component.pendingFileContent() !== null);

      expect(component.sql()).toBe('select 1');
      expect(byTestId('sql-editor-replace-modal')).not.toBeNull();

      byTestId('sql-editor-replace-confirm')!.click();
      fixture.detectChanges();

      expect(component.sql()).toBe('select 2');
      expect(byTestId('sql-editor-replace-modal')).toBeNull();
      http.expectNone(r => r.url.startsWith(baseUrl));
    });

    it('should keep the current text when the replacement is cancelled', async () => {
      typeSql('select 1');
      await selectFile('script.sql', 'select 2', () => component.pendingFileContent() !== null);

      byTestId('sql-editor-replace-cancel')!.click();
      fixture.detectChanges();

      expect(component.sql()).toBe('select 1');
      expect(byTestId('sql-editor-replace-modal')).toBeNull();
    });

    it('should reject a file without .sql extension', async () => {
      await selectFile('script.txt', 'select 1', () => component.fileError() !== null);

      expect(component.sql()).toBe('');
      expect(byTestId('sql-editor-file-error')!.getAttribute('role')).toBe('alert');
      http.expectNone(r => r.url.startsWith(baseUrl));
    });
  });

  describe('history integration', () => {
    it('should load history text into the editor without executing', () => {
      component.loadFromHistory('select 9');
      fixture.detectChanges();

      expect(byTestId<HTMLTextAreaElement>('sql-editor-input')!.value).toBe('select 9');
      http.expectNone(`${baseUrl}/execute`);
    });

    it('should execute the history text when running from history', () => {
      component.runFromHistory('select 9');

      const req = http.expectOne(`${baseUrl}/execute`);
      expect(req.request.body).toEqual({ sql: 'select 9' });
      req.flush({ status: 'SUCCESS', durationMs: 1, results: [], error: null });
      flushHistory();
    });
  });
});
