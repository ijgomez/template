import { ChangeDetectionStrategy, Component, DestroyRef, ElementRef, computed, inject, signal, viewChild } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { HttpErrorResponse } from '@angular/common/http';
import { TranslatePipe } from '@ngx-translate/core';
import { finalize } from 'rxjs';
import { SqlExecutionResponse, SqlStatementResult } from '../../../../core/models/sql-editor.model';
import { SqlEditorService } from '../../../../core/services/sql-editor.service';
import { TpModalComponent } from '../../../../shared/components/modal';
import { SqlFileError, validateSqlFile } from '../../../../shared/utils/sql-file';
import { SqlHistoryPanelComponent } from './components/sql-history-panel/sql-history-panel.component';
import { SqlResultTableComponent } from './components/sql-result-table/sql-result-table.component';
import { SqlResultTextComponent } from './components/sql-result-text/sql-result-text.component';

/**
 * SQL editor screen: write or load a script, run it and show one result block per
 * statement (table for SELECT, text for INSERT/UPDATE/DELETE) plus the user's history.
 * Files are read in the browser; nothing is sent to the backend until "Execute".
 */
@Component({
  selector: 'app-sql-editor',
  standalone: true,
  imports: [TranslatePipe, TpModalComponent, SqlResultTableComponent, SqlResultTextComponent, SqlHistoryPanelComponent],
  templateUrl: './sql-editor.component.html',
  styleUrl: './sql-editor.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class SqlEditorComponent {
  private readonly sqlEditorService = inject(SqlEditorService);
  private readonly destroyRef = inject(DestroyRef);

  private readonly fileInput = viewChild.required<ElementRef<HTMLInputElement>>('fileInput');
  private readonly history = viewChild(SqlHistoryPanelComponent);

  readonly sql = signal('');
  readonly running = signal(false);
  readonly response = signal<SqlExecutionResponse | null>(null);
  /** Error message of a rejected request (HTTP 400) or a transport failure. */
  readonly error = signal<string | null>(null);
  /** Error key of the last rejected file. */
  readonly fileError = signal<SqlFileError | null>(null);
  /** File content waiting for the user to confirm replacing the current text. */
  readonly pendingFileContent = signal<string | null>(null);

  readonly canExecute = computed(() => this.sql().trim().length > 0 && !this.running());
  readonly results = computed<SqlStatementResult[]>(() => this.response()?.results ?? []);
  readonly statementError = computed(() => this.response()?.error ?? null);
  readonly rolledBack = computed(() => this.response()?.status === 'FAILED');

  onInput(event: Event): void {
    this.sql.set((event.target as HTMLTextAreaElement).value);
  }

  onKeydown(event: KeyboardEvent): void {
    if (event.key === 'Enter' && (event.ctrlKey || event.metaKey)) {
      event.preventDefault();
      this.execute();
    }
  }

  execute(): void {
    if (!this.canExecute()) {
      return;
    }
    this.running.set(true);
    this.response.set(null);
    this.error.set(null);
    this.sqlEditorService
      .execute(this.sql())
      .pipe(
        finalize(() => {
          this.running.set(false);
          this.history()?.refresh();
        }),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe({
        next: response => this.response.set(response),
        error: (err: HttpErrorResponse) => this.error.set(err?.error?.message ?? err?.message ?? 'error'),
      });
  }

  clear(): void {
    this.sql.set('');
    this.response.set(null);
    this.error.set(null);
    this.fileError.set(null);
  }

  openFilePicker(): void {
    this.fileInput().nativeElement.click();
  }

  async onFileSelected(event: Event): Promise<void> {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    input.value = '';
    if (!file) {
      return;
    }
    this.fileError.set(null);
    // Extension and size are checked before reading; length needs the content.
    const early = validateSqlFile(file.name, file.size, '');
    if (!early.ok) {
      this.fileError.set(early.error);
      return;
    }
    const content = await file.text();
    const validation = validateSqlFile(file.name, file.size, content);
    if (!validation.ok) {
      this.fileError.set(validation.error);
      return;
    }
    if (this.sql().trim().length > 0) {
      this.pendingFileContent.set(content);
    } else {
      this.sql.set(content);
    }
  }

  confirmReplace(): void {
    const content = this.pendingFileContent();
    if (content !== null) {
      this.sql.set(content);
    }
    this.pendingFileContent.set(null);
  }

  cancelReplace(): void {
    this.pendingFileContent.set(null);
  }

  loadFromHistory(text: string): void {
    this.sql.set(text);
  }

  runFromHistory(text: string): void {
    this.sql.set(text);
    this.execute();
  }
}
