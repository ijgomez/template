import { Component, ChangeDetectionStrategy, inject, signal, computed, OnInit, DestroyRef } from '@angular/core';
import { ActivatedRoute } from '@angular/router';
import { toObservable, takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { debounceTime, distinctUntilChanged, skip } from 'rxjs';
import { FormsModule } from '@angular/forms';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';

import { AuditService } from '../../../../core/services/audit.service';
import { AuthService } from '../../../../core/services/auth.service';
import { NotificationService } from '../../../../core/services/notification.service';
import { DateService } from '../../../../core/services/date.service';
import { CsvExportService } from '../../../../core/services/csv-export.service';
import { LocalDatePipe } from '../../../../shared/pipes/local-date.pipe';
import { TpDatePickerComponent } from '../../../../shared/components/date-picker/date-picker.component';
import { TpDataTableComponent, TpColumnDirective, ColumnDef, SortEvent, SortDirection } from '../../../../shared/components/data-table';
import { ListUrlState, sortableColumns, urlDate, urlFilter, urlOneOf, urlText } from '../../../../shared/utils/list-url-state';
import { AuditLog, AuditCriteria, OperationType, AuditSection } from '../../../../core/models/audit.model';
import { TpDetailButtonComponent } from '../../../../shared/components/detail-button';
import { TpFilterButtonComponent } from '../../../../shared/components/filter-button';
import { TpClearButtonComponent } from '../../../../shared/components/clear-button';
import { TpExportButtonComponent } from '../../../../shared/components/export-button';

/**
 * Audit log component.
 * Displays a paginated, filterable table of audit log entries (read-only per Req 25.12).
 * Supports detail view and CSV export.
 */
@Component({
  selector: 'app-audit-list',
  standalone: true,
  imports: [FormsModule, TranslatePipe, LocalDatePipe, TpDatePickerComponent, TpDataTableComponent, TpColumnDirective, TpDetailButtonComponent, TpFilterButtonComponent, TpClearButtonComponent, TpExportButtonComponent],
  templateUrl: './audit-list.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AuditListComponent implements OnInit {
  private readonly auditService = inject(AuditService);
  private readonly authService = inject(AuthService);
  private readonly notificationService = inject(NotificationService);
  private readonly translateService = inject(TranslateService);
  private readonly dateService = inject(DateService);
  private readonly csvExportService = inject(CsvExportService);
  private readonly route = inject(ActivatedRoute);
  private readonly destroyRef = inject(DestroyRef);

  // View state
  readonly viewMode = signal<'list' | 'detail'>('list');
  readonly selectedAuditLog = signal<AuditLog | null>(null);
  readonly selectedRow = signal<AuditLog | null>(null);

  // Pagination state
  readonly auditLogs = signal<AuditLog[]>([]);
  readonly totalElements = signal(0);
  readonly currentPage = signal(0);
  readonly pageSize = signal(10);
  readonly totalPages = computed(() => Math.ceil(this.totalElements() / this.pageSize()));
  readonly isLoading = signal(false);

  // Sort state
  readonly sortParam = signal('');

  // Filter state
  readonly filterDateFrom = signal('');
  readonly filterDateTo = signal('');
  readonly filterUsername = signal('');
  readonly filterOperationType = signal('');
  readonly filterSection = signal('');

  readonly hasInvalidDateRange = computed(
    () => !!this.filterDateFrom() && !!this.filterDateTo() && this.filterDateFrom() > this.filterDateTo(),
  );

  readonly isFilterDisabled = computed(() => this.isLoading() || this.hasInvalidDateRange());

  // Pagination display helpers
  readonly showingFrom = computed(() => this.totalElements() === 0 ? 0 : this.currentPage() * this.pageSize() + 1);
  readonly showingTo = computed(() => Math.min((this.currentPage() + 1) * this.pageSize(), this.totalElements()));

  // Page size options
  readonly pageSizes = [5, 10, 20, 50];

  // Filter dropdown options
  readonly operationTypes: OperationType[] = ['CREATE', 'UPDATE', 'DELETE', 'EXECUTE'];
  readonly auditSections: AuditSection[] = ['SECURITY', 'REPORTS', 'INTERFACES', 'CLUSTER', 'SYSTEM'];

  // Column definitions for tp-data-table
  readonly columns: ColumnDef[] = [
    { key: 'timestamp', header: 'audit.fields.timestamp', sortable: true, resizable: true, reorderable: true, width: '152px', cssClass: 'text-nowrap' },
    { key: 'username', header: 'audit.fields.username', sortable: true, resizable: true, reorderable: true },
    { key: 'operationType', header: 'audit.fields.operationType', sortable: true, resizable: true, reorderable: true },
    { key: 'section', header: 'audit.fields.section', sortable: true, resizable: true, reorderable: true },
    { key: 'entityName', header: 'audit.fields.entityName', sortable: true, resizable: true, reorderable: true },
    { key: 'entityId', header: 'audit.fields.entityId' },
    { key: 'detail', header: 'audit.fields.detail' },
  ];

  /** Sort indicator passed to the table, so a sort restored from the URL is shown. */
  readonly sortColumn = computed(() => this.sortParam().split(',')[0] ?? '');
  readonly sortDirection = computed(() => (this.sortParam().split(',')[1] ?? '') as SortDirection);

  /**
   * List state ↔ URL: ?dateFrom=&dateTo=&username=&operationType=&section=&page=&size=&sort=
   * (dates as `YYYY-MM-DD` local days). The detail view is not in the URL.
   */
  private readonly listUrl = new ListUrlState({
    filters: {
      dateFrom: urlFilter(this.filterDateFrom, urlDate()),
      dateTo: urlFilter(this.filterDateTo, urlDate()),
      username: urlFilter(this.filterUsername, urlText()),
      operationType: urlFilter(this.filterOperationType, urlOneOf(this.operationTypes)),
      section: urlFilter(this.filterSection, urlOneOf(this.auditSections)),
    },
    page: this.currentPage,
    pageSize: { signal: this.pageSize, options: this.pageSizes, default: 10 },
    sort: { value: this.sortParam, columns: sortableColumns(this.columns) },
    isListView: () => this.viewMode() === 'list',
  });

  /** Snapshot of the active filter values. Drives automatic (debounced) search. */
  private readonly filterState = computed(() => ({
    dateFrom: this.filterDateFrom(),
    dateTo: this.filterDateTo(),
    username: this.filterUsername(),
    operationType: this.filterOperationType(),
    section: this.filterSection(),
  }));

  constructor() {
    // Automatically apply filters as the user types or picks values, debounced
    // to avoid flooding the backend on every keystroke. applyFilters() already
    // skips the request when the date range is invalid.
    toObservable(this.filterState)
      .pipe(
        skip(1),
        debounceTime(300),
        distinctUntilChanged(
          (a, b) =>
            a.dateFrom === b.dateFrom &&
            a.dateTo === b.dateTo &&
            a.username === b.username &&
            a.operationType === b.operationType &&
            a.section === b.section,
        ),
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
    this.listUrl.restoreInitial(this.route.snapshot.queryParams);
    this.dropInvalidDateRange();
    this.loadAuditLogs();
    // Back/forward or a new deep link to the list.
    this.route.queryParams
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((params) => {
        if (this.listUrl.restore(params)) {
          this.dropInvalidDateRange();
          this.loadAuditLogs();
        }
      });
  }

  /** A URL with `dateFrom` after `dateTo` cannot be searched: ignore both dates. */
  private dropInvalidDateRange(): void {
    if (this.hasInvalidDateRange()) {
      this.filterDateFrom.set('');
      this.filterDateTo.set('');
      this.listUrl.sync();
    }
  }

  /**
   * Loads audit log entries from the backend with current pagination and filters.
   */
  loadAuditLogs(): void {
    this.isLoading.set(true);
    const criteria = this.buildCriteria();
    this.listUrl.markApplied();
    const progressId = this.notificationService.showProgress('notification.pagination.progress');

    this.auditService.findByCriteria(criteria, this.currentPage(), this.pageSize(), this.sortParam()).subscribe({
      next: (page) => {
        this.auditLogs.set(page.content);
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
    if (this.hasInvalidDateRange()) {
      return;
    }

    this.currentPage.set(0);
    this.loadAuditLogs();
    this.listUrl.sync();
  }

  /**
   * Clears all filters and reloads.
   */
  clearFilters(): void {
    this.filterDateFrom.set('');
    this.filterDateTo.set('');
    this.filterUsername.set('');
    this.filterOperationType.set('');
    this.filterSection.set('');
    this.currentPage.set(0);
    this.loadAuditLogs();
    this.listUrl.sync();
  }

  /**
   * Handles sort events from the data table.
   */
  onSort(event: SortEvent): void {
    this.sortParam.set(event.direction ? `${event.column},${event.direction}` : '');
    this.currentPage.set(0);
    this.loadAuditLogs();
    this.listUrl.sync();
  }

  /**
   * Navigates to a specific page.
   */
  goToPage(page: number): void {
    if (page >= 0 && page < this.totalPages()) {
      this.currentPage.set(page);
      this.loadAuditLogs();
    }
    this.listUrl.sync();
  }

  /**
   * Changes the page size, resets to page 0, and reloads.
   */
  changePageSize(size: number): void {
    this.pageSize.set(size);
    this.currentPage.set(0);
    this.loadAuditLogs();
    this.listUrl.sync();
  }

  /**
   * Selects or deselects a row in the table.
   */
  selectRow(auditLog: AuditLog): void {
    this.selectedRow.set(this.selectedRow()?.id === auditLog.id ? null : auditLog);
  }

  /**
   * Opens the detail view for the currently selected row.
   */
  viewSelected(): void {
    const log = this.selectedRow();
    if (log) {
      this.viewDetail(log);
    }
  }

  /**
   * Opens the detail view for an audit log entry.
   */
  viewDetail(auditLog: AuditLog): void {
    this.selectedAuditLog.set(auditLog);
    this.viewMode.set('detail');
  }

  /**
   * Returns to the list view.
   */
  backToList(): void {
    this.viewMode.set('list');
    this.selectedAuditLog.set(null);
    // RF-AUD-3 AC3.4: returning to the list clears the current selection.
    this.selectedRow.set(null);
  }

  /**
   * Exports the full filtered list to CSV, ignoring the current pagination.
   * Fetches all rows matching the active criteria from the backend.
   */
  exportCsv(): void {
    const progressId = this.notificationService.showProgress('notification.export.progress');

    this.auditService.findAllByCriteria(this.buildCriteria(), this.sortParam()).subscribe({
      next: (data) => {
        if (data.length === 0) {
          this.notificationService.updateToError(progressId, 'notification.export.empty');
          return;
        }

        try {
          const headers = [
            this.translateService.instant('audit.fields.timestamp'),
            this.translateService.instant('audit.fields.username'),
            this.translateService.instant('audit.fields.operationType'),
            this.translateService.instant('audit.fields.section'),
            this.translateService.instant('audit.fields.entityId'),
            this.translateService.instant('audit.fields.entityName'),
            this.translateService.instant('audit.fields.detail'),
          ];

          const rows = data.map((log) => [
            log.timestamp ? this.dateService.toLocalString(log.timestamp) : '',
            log.username ?? '',
            log.operationType ?? '',
            log.section ?? '',
            String(log.entityId ?? ''),
            log.entityName ?? '',
            log.detail ?? '',
          ]);

          this.csvExportService.export(headers, rows, 'audit');

          this.notificationService.updateToSuccess(progressId, 'notification.export.success');
        } catch {
          this.notificationService.updateToError(progressId, 'notification.export.error');
        }
      },
      error: () => {
        this.notificationService.updateToError(progressId, 'notification.export.error');
      },
    });
  }

  private buildCriteria(): AuditCriteria {
    const criteria: AuditCriteria = {};
    if (this.filterDateFrom()) criteria.dateFrom = this.filterDateFrom();
    if (this.filterDateTo()) criteria.dateTo = this.filterDateTo();
    if (this.filterUsername()) criteria.username = this.filterUsername();
    if (this.filterOperationType()) criteria.operationType = this.filterOperationType() as OperationType;
    if (this.filterSection()) criteria.section = this.filterSection() as AuditSection;
    return criteria;
  }
}
