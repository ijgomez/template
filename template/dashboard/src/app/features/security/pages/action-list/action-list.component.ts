import { Component, ChangeDetectionStrategy, inject, signal, computed, OnInit, DestroyRef } from '@angular/core';
import { toObservable, takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { debounceTime, distinctUntilChanged, skip } from 'rxjs';
import { FormsModule } from '@angular/forms';
import { Router, ActivatedRoute, Params } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';

import { ActionService } from '../../../../core/services/action.service';
import { AuthService } from '../../../../core/services/auth.service';
import { NotificationService } from '../../../../core/services/notification.service';
import { CsvExportService } from '../../../../core/services/csv-export.service';
import { TpDataTableComponent, TpColumnDirective, ColumnDef, SortEvent, SortDirection } from '../../../../shared/components/data-table';
import { ListUrlState, DEFAULT_PAGE_SIZES, sortableColumns, urlFilter, urlOneOf, urlText } from '../../../../shared/utils/list-url-state';
import { Action, ActionCriteria } from '../../models/action.model';
import { ActionFormComponent } from '../action-form/action-form.component';
import { TpDetailButtonComponent } from '../../../../shared/components/detail-button';
import { TpEditButtonComponent } from '../../../../shared/components/edit-button';
import { TpFilterButtonComponent } from '../../../../shared/components/filter-button';
import { TpClearButtonComponent } from '../../../../shared/components/clear-button';
import { TpExportButtonComponent } from '../../../../shared/components/export-button';

type ViewMode = 'list' | 'detail' | 'edit';

/**
 * Actions list view component.
 * Displays a paginated table with filters (code, type) and CSV export.
 * Orchestrates navigation to detail and edit sub-components.
 * Only supports Edit and View Detail options (no Create/Delete per Req 25.11).
 */
@Component({
  selector: 'app-action-list',
  standalone: true,
  imports: [FormsModule, TranslatePipe, TpDataTableComponent, TpColumnDirective, ActionFormComponent, TpDetailButtonComponent, TpEditButtonComponent, TpFilterButtonComponent, TpClearButtonComponent, TpExportButtonComponent],
  templateUrl: './action-list.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ActionListComponent implements OnInit {
  private readonly actionService = inject(ActionService);
  private readonly authService = inject(AuthService);
  private readonly notificationService = inject(NotificationService);
  private readonly csvExportService = inject(CsvExportService);
  private readonly translateService = inject(TranslateService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  private readonly destroyRef = inject(DestroyRef);

  // View state
  readonly viewMode = signal<ViewMode>('list');
  readonly selectedAction = signal<Action | null>(null);
  readonly selectedRow = signal<Action | null>(null);

  // Pagination state
  readonly actions = signal<Action[]>([]);
  readonly totalElements = signal(0);
  readonly currentPage = signal(0);
  readonly pageSize = signal(10);
  readonly totalPages = computed(() => Math.ceil(this.totalElements() / this.pageSize()));
  readonly isLoading = signal(false);

  // Table columns
  readonly columns: ColumnDef[] = [
    { key: 'code', header: 'actions.table.code', sortable: true, resizable: true, reorderable: true },
    { key: 'name', header: 'actions.table.name', sortable: true, resizable: true, reorderable: true },
    { key: 'type', header: 'actions.table.type', sortable: true, resizable: true, reorderable: true },
    { key: 'description', header: 'actions.table.description' },
  ];

  // Sort state
  readonly sortParam = signal('');

  // Filter state
  readonly filterCode = signal('');
  readonly filterType = signal('');

  // Save state (shared with form sub-component)
  readonly isSaving = signal(false);

  // Action types for filter dropdown
  readonly actionTypes = ['READ', 'WRITE', 'EXECUTE'];

  /** Whether the current user can edit actions */
  readonly canEdit = computed(() => this.authService.hasAction('ACTION_WRITE'));

  /** Sort indicator passed to the table, so a sort restored from the URL is shown. */
  readonly sortColumn = computed(() => this.sortParam().split(',')[0] ?? '');
  readonly sortDirection = computed(() => (this.sortParam().split(',')[1] ?? '') as SortDirection);

  /** List state ↔ URL: ?code=&type=&page=&size=&sort= */
  private readonly listUrl = new ListUrlState({
    filters: {
      code: urlFilter(this.filterCode, urlText()),
      type: urlFilter(this.filterType, urlOneOf(this.actionTypes)),
    },
    page: this.currentPage,
    pageSize: { signal: this.pageSize, options: DEFAULT_PAGE_SIZES, default: 10 },
    sort: { value: this.sortParam, columns: sortableColumns(this.columns) },
    isListView: () => this.viewMode() === 'list',
  });

  /** Snapshot of the active filter values. Drives automatic (debounced) search. */
  private readonly filterState = computed(() => ({
    code: this.filterCode(),
    type: this.filterType(),
  }));

  constructor() {
    // Automatically apply filters as the user types, debounced to avoid
    // flooding the backend on every keystroke (mirrors the auto-search UX).
    toObservable(this.filterState)
      .pipe(
        skip(1),
        debounceTime(300),
        distinctUntilChanged((a, b) => a.code === b.code && a.type === b.type),
        takeUntilDestroyed(),
      )
      // Skip when the filters were already loaded (clearFilters, URL restore).
      .subscribe(() => {
        if (this.listUrl.filtersPending()) {
          this.applyFilters();
        }
      });
  }

  ngOnInit(): void {
    // Initial deep link: restore filters, page, size and sort before the first load.
    if (!this.route.snapshot.queryParams['view']) {
      this.listUrl.restoreInitial(this.route.snapshot.queryParams);
    }
    this.loadActions();
    this.route.queryParams
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((params) => this.restoreViewFromParams(params));
  }

  /**
   * Restores the view from URL query params (deep links, back/forward, reload):
   * `?view=detail&id=<id>`, `?view=edit&id=<id>`, or list. (No create mode.)
   */
  private restoreViewFromParams(params: Params): void {
    const view = params['view'] as ViewMode | undefined;
    const id = params['id'] ? Number(params['id']) : null;

    if ((view === 'detail' || view === 'edit') && id !== null) {
      const known = this.actions().find((a) => a.id === id) ?? (this.selectedAction()?.id === id ? this.selectedAction() : null);
      const apply = (action: Action) => {
        this.selectedAction.set(action);
        this.viewMode.set(view === 'edit' ? 'edit' : 'detail');
      };
      if (known) {
        apply(known);
      } else {
        this.actionService.findById(id).subscribe({
          next: (action) => apply(action),
          error: () => this.goToListUrl(),
        });
      }
      return;
    }

    this.viewMode.set('list');
    // Back/forward or a new deep link may carry another list state.
    if (this.listUrl.restore(params)) {
      this.loadActions();
    }
  }

  // ─── List Actions ──────────────────────────────────────────

  /**
   * Loads actions from the backend with current pagination and filters.
   */
  loadActions(): void {
    this.isLoading.set(true);
    const criteria = this.buildCriteria();
    this.listUrl.markApplied();
    const progressId = this.notificationService.showProgress('notification.pagination.progress');

    this.actionService.findByCriteria(criteria, this.currentPage(), this.pageSize(), this.sortParam()).subscribe({
      next: (page) => {
        this.actions.set(page.content);
        this.totalElements.set(page.page.totalElements);
        this.isLoading.set(false);
        this.notificationService.dismiss(progressId);
      },
      error: () => {
        this.isLoading.set(false);
        this.notificationService.updateToError(progressId, 'notification.error');
      },
    });
  }

  /**
   * Applies filters and reloads the data from page 0.
   */
  applyFilters(): void {
    this.currentPage.set(0);
    this.loadActions();
    this.listUrl.sync();
  }

  /**
   * Clears all filters and reloads.
   */
  clearFilters(): void {
    this.filterCode.set('');
    this.filterType.set('');
    this.currentPage.set(0);
    this.loadActions();
    this.listUrl.sync();
  }

  /**
   * Handles sort events from the data table.
   */
  onSort(event: SortEvent): void {
    this.sortParam.set(event.direction ? `${event.column},${event.direction}` : '');
    this.currentPage.set(0);
    this.loadActions();
    this.listUrl.sync();
  }

  /**
   * Navigates to a specific page.
   */
  goToPage(page: number): void {
    if (page >= 0 && page < this.totalPages()) {
      this.currentPage.set(page);
      this.loadActions();
    }
    this.listUrl.sync();
  }

  /**
   * Changes page size and reloads from page 0.
   */
  changePageSize(size: number): void {
    this.pageSize.set(size);
    this.currentPage.set(0);
    this.selectedRow.set(null);
    this.loadActions();
    this.listUrl.sync();
  }

  /**
   * Selects or deselects a row in the table.
   */
  selectRow(action: Action): void {
    this.selectedRow.set(this.selectedRow()?.id === action.id ? null : action);
  }

  /**
   * Opens the detail view for the currently selected row.
   */
  viewSelectedAction(): void {
    const row = this.selectedRow();
    if (row) {
      this.showDetail(row);
    }
  }

  /**
   * Opens the edit form for the currently selected row.
   */
  editSelectedAction(): void {
    const row = this.selectedRow();
    if (row) {
      this.showEditForm(row);
    }
  }

  /**
   * Exports the full filtered list to CSV, ignoring the current pagination.
   * Fetches all rows matching the active criteria from the backend.
   */
  exportCsv(): void {
    const progressId = this.notificationService.showProgress('notification.export.progress');

    this.actionService.findAllByCriteria(this.buildCriteria(), this.sortParam()).subscribe({
      next: (data) => {
        if (data.length === 0) {
          this.notificationService.updateToError(progressId, 'notification.export.empty');
          return;
        }

        const headers = [
          this.translateService.instant('actions.table.code'),
          this.translateService.instant('actions.table.name'),
          this.translateService.instant('actions.table.type'),
          this.translateService.instant('actions.table.description'),
        ];

        const rows = data.map((action) => [
          action.code,
          action.name,
          action.type,
          action.description ?? '',
        ]);

        this.csvExportService.export(headers, rows, 'actions');
        this.notificationService.updateToSuccess(progressId, 'notification.export.success');
      },
      error: () => {
        this.notificationService.updateToError(progressId, 'notification.export.error');
      },
    });
  }

  // ─── Navigation ────────────────────────────────────────────

  /**
   * Opens the detail view for an action.
   */
  showDetail(action: Action): void {
    this.selectedAction.set(action);
    this.viewMode.set('detail');
    this.navigateToView('detail', action.id);
  }

  /**
   * Opens the edit form for an action.
   */
  showEditForm(action: Action): void {
    this.selectedAction.set(action);
    this.viewMode.set('edit');
    this.navigateToView('edit', action.id);
  }

  /**
   * Returns to the list view.
   */
  backToList(): void {
    this.viewMode.set('list');
    this.selectedAction.set(null);
    this.selectedRow.set(null);
    this.goToListUrl();
  }

  /** Reflects the current sub-view in the URL query params for deep linking. */
  private navigateToView(view: Exclude<ViewMode, 'list'>, id: number): void {
    this.router.navigate([], { relativeTo: this.route, queryParams: { view, id }, queryParamsHandling: '' });
  }

  /** Navigates back to the plain list URL (clears the sub-view query params). */
  private goToListUrl(): void {
    this.router.navigate([], { relativeTo: this.route, queryParams: this.listUrl.toParams() });
  }

  // ─── CRUD Actions ──────────────────────────────────────────

  /**
   * Saves the edited action (called from the form sub-component).
   */
  saveAction(payload: Partial<Action>): void {
    if (!payload.id) return;

    this.isSaving.set(true);
    const progressId = this.notificationService.showProgress('notification.update.progress');

    this.actionService.update(payload.id, payload).subscribe({
      next: () => {
        this.isSaving.set(false);
        this.notificationService.updateToSuccess(progressId, 'notification.update.success');
        this.backToList();
        this.loadActions();
      },
      error: () => {
        this.isSaving.set(false);
        this.notificationService.updateToError(progressId, 'notification.update.error');
      },
    });
  }

  // ─── Private ───────────────────────────────────────────────

  private buildCriteria(): ActionCriteria {
    const criteria: ActionCriteria = {};
    if (this.filterCode()) criteria.code = this.filterCode();
    if (this.filterType()) criteria.type = this.filterType();
    return criteria;
  }
}
