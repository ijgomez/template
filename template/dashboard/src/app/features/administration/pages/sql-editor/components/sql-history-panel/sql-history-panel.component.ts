import { ChangeDetectionStrategy, Component, DestroyRef, OnInit, computed, inject, output, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { TranslatePipe } from '@ngx-translate/core';
import { SqlEditorService } from '../../../../../../core/services/sql-editor.service';
import { SqlHistory } from '../../../../../../core/models/sql-editor.model';
import { LocalDatePipe } from '../../../../../../shared/pipes/local-date.pipe';

/**
 * Paginated list of the authenticated user's SQL execution history.
 *
 * Emits `load` (put the SQL into the editor without running it) and `run`
 * (put the SQL into the editor and execute it). Deletion is performed here
 * through {@link SqlEditorService} and the current page is reloaded afterwards.
 */
@Component({
  selector: 'app-sql-history-panel',
  standalone: true,
  imports: [TranslatePipe, LocalDatePipe],
  templateUrl: './sql-history-panel.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class SqlHistoryPanelComponent implements OnInit {
  private readonly sqlEditorService = inject(SqlEditorService);
  private readonly destroyRef = inject(DestroyRef);

  /** Most recent first (Req 10.5). */
  private static readonly SORT = 'createdAt,desc';

  readonly entries = signal<SqlHistory[]>([]);
  readonly currentPage = signal(0);
  readonly totalPages = signal(0);
  readonly isLoading = signal(false);
  readonly pageSize = 10;

  readonly hasPrevious = computed(() => this.currentPage() > 0);
  readonly hasNext = computed(() => this.currentPage() + 1 < this.totalPages());

  /** Emits the SQL text of the selected entry to load it into the editor. */
  readonly load = output<string>();
  /** Emits the SQL text of the selected entry to load and execute it. */
  readonly run = output<string>();

  ngOnInit(): void {
    this.refresh();
  }

  /** Reloads the current page (e.g. after a new execution is recorded). */
  refresh(page: number = this.currentPage()): void {
    this.isLoading.set(true);
    this.sqlEditorService
      .findHistory(page, this.pageSize, SqlHistoryPanelComponent.SORT)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: result => {
          this.entries.set(result.content);
          this.currentPage.set(result.page.number);
          this.totalPages.set(result.page.totalPages);
          this.isLoading.set(false);
        },
        error: () => this.isLoading.set(false),
      });
  }

  previous(): void {
    if (this.hasPrevious()) {
      this.refresh(this.currentPage() - 1);
    }
  }

  next(): void {
    if (this.hasNext()) {
      this.refresh(this.currentPage() + 1);
    }
  }

  onLoad(entry: SqlHistory): void {
    this.load.emit(entry.sqlText);
  }

  onRun(entry: SqlHistory): void {
    this.run.emit(entry.sqlText);
  }

  onDelete(entry: SqlHistory): void {
    this.sqlEditorService
      .deleteHistory(entry.id)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => {
        // If the last entry of the page was removed, go back one page.
        const page = this.entries().length === 1 && this.currentPage() > 0 ? this.currentPage() - 1 : this.currentPage();
        this.refresh(page);
      });
  }
}
