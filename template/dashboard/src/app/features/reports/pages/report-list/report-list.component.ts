import { TpExecuteButtonComponent } from '../../../../shared/components/execute-button';
import { TpExportButtonComponent } from '../../../../shared/components/export-button';
import { TpClearButtonComponent } from '../../../../shared/components/clear-button';
import { Component, ChangeDetectionStrategy, afterNextRender, inject, signal, computed, Injector, OnInit, OnDestroy, runInInjectionContext, WritableSignal } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { FormsModule } from '@angular/forms';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { HttpErrorResponse } from '@angular/common/http';
import { Subscription } from 'rxjs';

import { AuthService } from '../../../../core/services/auth.service';
import { ReportService } from '../../../../core/services/report.service';
import { NotificationService } from '../../../../core/services/notification.service';
import { TpDatePickerComponent } from '../../../../shared/components/date-picker/date-picker.component';
import { DateService } from '../../../../core/services/date.service';
import { Report, ReportColumn, ReportFilter, ReportResult, ExportFormat } from '../../../../core/models/report.model';
import { TpDataTableComponent } from '../../../../shared/components/data-table/data-table.component';
import { ColumnDef } from '../../../../shared/components/data-table/models/column-def.model';
import { SortDirection, SortEvent } from '../../../../shared/components/data-table/models/sort-event.model';
import { DEFAULT_PAGE_SIZES, ListUrlState, UrlParamCodec, urlFilter } from '../../../../shared/utils/list-url-state';

/** Result row with every value already formatted for display. */
type ReportRow = Record<string, string>;

/** Default page size of the results table. */
const DEFAULT_PAGE_SIZE = 10;
/** Prefix of the filter query params, so they never collide with page/size/sort. */
const FILTER_PARAM_PREFIX = 'f_';

/**
 * Report execution component.
 * Loaded via /reports/:id — displays the report's dynamic filters and results table.
 * Data is NOT loaded until the user clicks "Ejecutar".
 * Follows the standard list-view pattern: filter bar + export toolbar + `tp-data-table` (server-side paging and sorting).
 *
 * Requirements: 18.1, 18.4, 18.5, 18.6, 18.7, 19.1, RF-4.3, RF-4.4, RF-4.5, RF-5.2, RF-5.3
 */
@Component({
  selector: 'app-report-list',
  standalone: true,
  imports: [FormsModule, RouterLink, TranslatePipe, TpDatePickerComponent, TpExecuteButtonComponent, TpClearButtonComponent, TpExportButtonComponent, TpDataTableComponent],
  templateUrl: './report-list.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ReportListComponent implements OnInit, OnDestroy {
  private readonly route = inject(ActivatedRoute);
  private readonly reportService = inject(ReportService);
  private readonly authService = inject(AuthService);
  /** True when the user may edit report definitions (REPORT_DEFINITION_WRITE). */
  readonly canEditDefinition = this.authService.hasAction('REPORT_DEFINITION_WRITE');
  private readonly notificationService = inject(NotificationService);
  private readonly dateService = inject(DateService);
  private readonly translate = inject(TranslateService);
  private readonly injector = inject(Injector);
  private routeSub?: Subscription;
  private querySub?: Subscription;

  // Report metadata
  readonly report = signal<Report | null>(null);
  readonly isLoadingFilters = signal(false);

  // Filters
  readonly filters = signal<ReportFilter[]>([]);
  /** One signal per filter (bound to the URL); recreated for every report. */
  private readonly filterSignals = signal<Record<string, WritableSignal<string>>>({});
  readonly filterValues = computed(() => {
    const values: Record<string, string> = {};
    for (const [name, sig] of Object.entries(this.filterSignals())) {
      values[name] = sig();
    }
    return values;
  });
  /** True after the user tried to execute; required-field errors are shown from then on. */
  readonly submitted = signal(false);
  /** Names of required filters that are currently empty (only populated after a submit attempt). */
  readonly invalidFilters = computed(() => {
    if (!this.submitted()) return new Set<string>();
    const values = this.filterValues();
    return new Set(this.filters().filter((f) => f.required && !values[f.name]).map((f) => f.name));
  });

  // Execution state
  readonly isExecuting = signal(false);
  readonly hasExecuted = signal(false);
  /** True while an export is being generated and downloaded. */
  readonly isExporting = signal(false);
  /** True when the last execution failed. */
  readonly hasError = signal(false);

  // Results
  readonly result = signal<ReportResult | null>(null);
  readonly resultPage = signal(0);
  readonly resultSize = signal(DEFAULT_PAGE_SIZE);
  /** Sort as `field,asc|desc`, or empty. */
  readonly sortParam = signal('');
  readonly sortColumn = computed(() => this.sortParam().split(',')[0] ?? '');
  readonly sortDirection = computed(() => (this.sortParam().split(',')[1] ?? '') as SortDirection);
  readonly resultTotalElements = computed(() => this.result()?.totalElements ?? 0);

  /** Columns of the result mapped to `tp-data-table` column definitions. */
  readonly tableColumns = computed<ColumnDef[]>(() =>
    (this.result()?.columns ?? []).map((col) => ({
      key: col.field,
      header: col.label,
      sortable: col.sortable,
      hidden: col.hidden,
      width: col.width ?? undefined,
    })),
  );

  /** Result rows with values formatted by column type. Recomputed when the language changes. */
  readonly tableRows = computed<ReportRow[]>(() => {
    const res = this.result();
    if (!res) return [];
    const lang = this.translate.currentLang() ?? undefined;
    return res.rows.map((row) => {
      const formatted: ReportRow = {};
      for (const col of res.columns) {
        formatted[col.field] = this.formatValue(row[col.field], col, lang);
      }
      return formatted;
    });
  });

  // Export formats
  readonly exportFormats: ExportFormat[] = ['PDF', 'XLSX', 'CSV', 'TXT'];

  // Page size options
  readonly pageSizeOptions = DEFAULT_PAGE_SIZES as number[];

  /** Sortable column keys accepted when restoring the sort from the URL. */
  private readonly sortKeys: string[] = [];
  /** List state <-> URL (?f_<filter>=&page=&size=&sort=); created once the filters are known. */
  private listUrl: ListUrlState | null = null;

  ngOnInit(): void {
    this.routeSub = this.route.paramMap.subscribe((params) => {
      const idParam = params.get('id');
      if (idParam) {
        const reportId = Number(idParam);
        this.loadReport(reportId);
      }
    });
    // Back/forward or a new deep link on the same report.
    this.querySub = this.route.queryParams.subscribe((params) => {
      if (this.listUrl?.restore(params)) {
        this.run();
      }
    });
  }

  ngOnDestroy(): void {
    this.routeSub?.unsubscribe();
    this.querySub?.unsubscribe();
  }

  /**
   * Loads report metadata and filter definitions for the given report ID.
   */
  private loadReport(reportId: number): void {
    // Reset state when navigating to a different report
    this.hasExecuted.set(false);
    this.hasError.set(false);
    this.result.set(null);
    this.resultPage.set(0);
    this.resultSize.set(DEFAULT_PAGE_SIZE);
    this.sortParam.set('');
    this.sortKeys.length = 0;
    this.listUrl = null;
    this.filterSignals.set({});
    this.submitted.set(false);
    this.filters.set([]);
    this.isLoadingFilters.set(true);

    // Load report metadata from user's assigned reports
    this.reportService.findUserReports().subscribe({
      next: (reports) => {
        const found = reports.find((r) => r.id === reportId) ?? null;
        this.report.set(found);
      },
      error: () => {
        this.report.set(null);
      },
    });

    // Load filter definitions
    this.reportService.getFilters(reportId).subscribe({
      next: (filters) => {
        this.filters.set(filters);
        this.filterSignals.set(this.createFilterSignals(filters));
        this.listUrl = this.createListUrl(filters);
        this.isLoadingFilters.set(false);
        this.restoreFromUrl();
      },
      error: () => {
        this.isLoadingFilters.set(false);
        this.notificationService.showError('notification.error');
      },
    });
  }

  /** Builds one signal per filter, initialised with its default value. */
  private createFilterSignals(filters: ReportFilter[]): Record<string, WritableSignal<string>> {
    const signals: Record<string, WritableSignal<string>> = {};
    for (const f of filters) {
      signals[f.name] = signal(f.defaultValue ?? '');
    }
    return signals;
  }

  /**
   * Text codec whose default is the filter's `defaultValue`: a missing param means the default,
   * and an explicitly emptied filter is kept in the URL as an empty param.
   */
  private filterCodec(defaultValue: string): UrlParamCodec<string> {
    return {
      read: (raw) => (raw == null ? defaultValue : String(raw)),
      write: (value) => (value === defaultValue ? null : value),
    };
  }

  private createListUrl(filters: ReportFilter[]): ListUrlState {
    const signals = this.filterSignals();
    const urlFilters = Object.fromEntries(
      filters.map((f) => [FILTER_PARAM_PREFIX + f.name, urlFilter(signals[f.name], this.filterCodec(f.defaultValue ?? ''))]),
    );
    return runInInjectionContext(this.injector, () => new ListUrlState({
      filters: urlFilters,
      page: this.resultPage,
      pageSize: { signal: this.resultSize, options: this.pageSizeOptions, default: DEFAULT_PAGE_SIZE },
      sort: { value: this.sortParam, columns: this.sortKeys },
    }));
  }

  /**
   * Deep link: applies filters, page, size and sort from the URL and, when the URL carried
   * any state, runs the report. Without URL state the report waits for "Ejecutar".
   */
  private restoreFromUrl(): void {
    const params = this.route.snapshot.queryParams;
    this.allowSortFromUrl(params['sort']);
    this.listUrl?.restoreInitial(params);
    if (Object.keys(params).length > 0) {
      this.run();
    }
  }

  /** The sortable columns are only known after the first run: accept a well-formed sort from the URL until then. */
  private allowSortFromUrl(raw: unknown): void {
    const [column, direction] = (raw == null ? '' : String(raw)).split(',');
    if (column && (direction === 'asc' || direction === 'desc') && !this.sortKeys.includes(column)) {
      this.sortKeys.push(column);
    }
  }

  /**
   * Updates a filter value.
   */
  updateFilterValue(name: string, value: string | number | null): void {
    this.filterSignals()[name]?.set(value === null || value === undefined ? '' : String(value));
  }

  /**
   * "Ejecutar": runs the report with the current filters from the first page.
   * This is the only way (besides a URL with state) data gets loaded.
   */
  executeReport(): void {
    this.resultPage.set(0);
    this.run();
  }

  /** Runs the report for the current filters, page, size and sort, and mirrors that state in the URL. */
  private run(): void {
    const report = this.report();
    if (!report) return;

    // Validate mandatory filters
    this.submitted.set(true);
    if (this.invalidFilters().size > 0) {
      this.focusFirstInvalid();
      return;
    }

    this.isExecuting.set(true);
    this.hasError.set(false);
    this.listUrl?.markApplied();
    this.listUrl?.sync();
    const progressId = this.notificationService.showProgress('notification.progress');

    this.reportService
      .execute(report.id, this.filterValues(), this.resultPage(), this.resultSize(), this.sortParam())
      .subscribe({
        next: (result) => {
          this.sortKeys.splice(0, this.sortKeys.length, ...result.columns.filter((c) => c.sortable).map((c) => c.field));
          this.result.set(result);
          this.hasExecuted.set(true);
          this.isExecuting.set(false);
          this.notificationService.dismiss(progressId);
          if (this.sortParam() && !this.sortKeys.includes(this.sortColumn())) {
            // The sort from the URL is not valid for this report: drop it.
            this.sortParam.set('');
            this.listUrl?.sync();
          }
        },
        error: () => {
          this.isExecuting.set(false);
          this.hasError.set(true);
          this.notificationService.updateToError(progressId, 'notification.error');
        },
      });
  }

  /**
   * Clears all filter values and resets the results.
   */
  clearFilters(): void {
    for (const f of this.filters()) {
      this.filterSignals()[f.name]?.set(f.defaultValue ?? '');
    }
    this.submitted.set(false);
    this.hasExecuted.set(false);
    this.hasError.set(false);
    this.result.set(null);
    this.resultPage.set(0);
    this.resultSize.set(DEFAULT_PAGE_SIZE);
    this.sortParam.set('');
    this.listUrl?.sync();
  }

  /** Moves the focus to the first filter with an error once its error state is rendered (WCAG 3.3.1). */
  private focusFirstInvalid(): void {
    const invalid = this.invalidFilters();
    const first = this.filters().find((f) => invalid.has(f.name));
    if (!first) return;
    afterNextRender(() => document.getElementById(`filter-${first.name}`)?.focus(), { injector: this.injector });
  }

  /** Table page change: re-runs the report on the server. */
  onPageChange(page: number): void {
    this.resultPage.set(page);
    this.run();
  }

  /** Table page size change: back to page 0. */
  onPageSizeChange(size: number): void {
    this.resultSize.set(size);
    this.resultPage.set(0);
    this.run();
  }

  /** Table sort change: back to page 0. */
  onSortChange(event: SortEvent): void {
    this.sortParam.set(event.direction ? `${event.column},${event.direction}` : '');
    this.resultPage.set(0);
    this.run();
  }

  /** Formats a cell value for display according to the column type. */
  private formatValue(value: unknown, col: ReportColumn, lang?: string): string {
    if (value === null || value === undefined || value === '') return '';
    switch (col.type) {
      case 'DATE': {
        const text = String(value);
        // A date-only value has no timezone: anchor it at noon UTC so every local zone shows the same day.
        return this.dateService.formatDate(/^\d{4}-\d{2}-\d{2}$/.test(text) ? `${text}T12:00:00Z` : text);
      }
      case 'DATETIME':
        return this.dateService.formatDateTime(String(value));
      case 'NUMBER': {
        const num = Number(value);
        return Number.isFinite(num) ? new Intl.NumberFormat(lang).format(num) : String(value);
      }
      case 'BOOLEAN':
        return this.translate.instant(value === true || value === 'true' ? 'common.yes' : 'common.no');
      default:
        return String(value);
    }
  }

  /**
   * Exports the report in the given format (server-side, no paging). Validates the mandatory
   * filters like "Ejecutar". A 400 means invalid filters or more rows than the configured maximum.
   */
  exportReport(format: ExportFormat): void {
    const report = this.report();
    if (!report || this.isExporting()) return;

    this.submitted.set(true);
    if (this.invalidFilters().size > 0) {
      this.focusFirstInvalid();
      return;
    }

    this.isExporting.set(true);
    const progressId = this.notificationService.showProgress('notification.export.progress');

    this.reportService.export(report.id, this.filterValues(), format).subscribe({
      next: (blob) => {
        const url = URL.createObjectURL(blob);
        const link = document.createElement('a');
        link.href = url;
        link.download = `${report.name}_${new Date().toISOString().slice(0, 10)}.${format.toLowerCase()}`;
        link.click();
        URL.revokeObjectURL(url);
        this.isExporting.set(false);
        this.notificationService.updateToSuccess(progressId, 'notification.export.success');
      },
      error: (err: unknown) => {
        this.isExporting.set(false);
        const tooLarge = err instanceof HttpErrorResponse && err.status === 400;
        this.notificationService.updateToError(progressId, tooLarge ? 'notification.export.limit' : 'notification.export.error');
      },
    });
  }
}
