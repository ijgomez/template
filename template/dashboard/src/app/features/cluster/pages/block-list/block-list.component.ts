import { Component, ChangeDetectionStrategy, inject, signal, computed, OnInit, DestroyRef } from '@angular/core';
import { ActivatedRoute } from '@angular/router';
import { toObservable, takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { debounceTime, distinctUntilChanged, skip } from 'rxjs';
import { FormsModule } from '@angular/forms';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';

import { ClusterService } from '../../../../core/services/cluster.service';
import { NotificationService } from '../../../../core/services/notification.service';
import { DateService } from '../../../../core/services/date.service';
import { CsvExportService } from '../../../../core/services/csv-export.service';
import { LocalDatePipe } from '../../../../shared/pipes/local-date.pipe';
import { TpDataTableComponent, TpColumnDirective, ColumnDef, SortEvent, SortDirection } from '../../../../shared/components/data-table';
import { ListUrlState, sortableColumns, urlFilter, urlText } from '../../../../shared/utils/list-url-state';
import { TpFilterButtonComponent } from '../../../../shared/components/filter-button';
import { TpClearButtonComponent } from '../../../../shared/components/clear-button';
import { TpExportButtonComponent } from '../../../../shared/components/export-button';
import { ClusterBlock, ClusterBlockCriteria } from '../../../../core/models/cluster.model';

/**
 * Cluster blocks component.
 * Displays a paginated, filterable table of cluster blocks (read-only per Req 25.12).
 */
@Component({
  selector: 'app-cluster-block-list',
  standalone: true,
  imports: [FormsModule, TranslatePipe, LocalDatePipe, TpDataTableComponent, TpColumnDirective, TpFilterButtonComponent, TpClearButtonComponent, TpExportButtonComponent],
  templateUrl: './block-list.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class BlockListComponent implements OnInit {
  private readonly clusterService = inject(ClusterService);
  private readonly notificationService = inject(NotificationService);
  private readonly translateService = inject(TranslateService);
  private readonly dateService = inject(DateService);
  private readonly csvExportService = inject(CsvExportService);
  private readonly route = inject(ActivatedRoute);
  private readonly destroyRef = inject(DestroyRef);

  // Column definitions for tp-data-table
  readonly columns: ColumnDef[] = [
    { key: 'name', header: 'cluster.blocks.fields.name', sortable: true, resizable: true, reorderable: true },
    { key: 'startDate', header: 'cluster.blocks.fields.startDate', sortable: true, resizable: true, reorderable: true, width: '152px', cssClass: 'text-nowrap' },
    { key: 'avgTime', header: 'cluster.blocks.fields.avgTime', sortable: true, resizable: true, reorderable: true, cssClass: 'text-end' },
    { key: 'minTime', header: 'cluster.blocks.fields.minTime', sortable: true, resizable: true, reorderable: true, cssClass: 'text-end' },
    { key: 'maxTime', header: 'cluster.blocks.fields.maxTime', sortable: true, resizable: true, reorderable: true, cssClass: 'text-end' },
    { key: 'total', header: 'cluster.blocks.fields.total', sortable: true, resizable: true, reorderable: true, cssClass: 'text-end' },
  ];

  // Pagination state
  readonly blocks = signal<ClusterBlock[]>([]);
  readonly totalElements = signal(0);
  readonly currentPage = signal(0);
  readonly pageSize = signal(10);
  readonly pageSizes = [5, 10, 20, 50];
  readonly totalPages = computed(() => Math.ceil(this.totalElements() / this.pageSize()));
  readonly isLoading = signal(false);

  // Sort state
  readonly sortParam = signal('');

  // Filter state
  readonly filterName = signal('');

  // Pagination display helpers
  readonly showingFrom = computed(() => this.totalElements() === 0 ? 0 : this.currentPage() * this.pageSize() + 1);
  readonly showingTo = computed(() => Math.min((this.currentPage() + 1) * this.pageSize(), this.totalElements()));

  /** Sort indicator passed to the table, so a sort restored from the URL is shown. */
  readonly sortColumn = computed(() => this.sortParam().split(',')[0] ?? '');
  readonly sortDirection = computed(() => (this.sortParam().split(',')[1] ?? '') as SortDirection);

  /** List state ↔ URL: ?name=&page=&size=&sort= */
  private readonly listUrl = new ListUrlState({
    filters: { name: urlFilter(this.filterName, urlText()) },
    page: this.currentPage,
    pageSize: { signal: this.pageSize, options: this.pageSizes, default: 10 },
    sort: { value: this.sortParam, columns: sortableColumns(this.columns) },
  });

  constructor() {
    // Automatically apply the filter as the user types, debounced to avoid
    // flooding the backend on every keystroke (mirrors the auto-search UX).
    toObservable(this.filterName)
      .pipe(skip(1), debounceTime(300), distinctUntilChanged(), takeUntilDestroyed())
      // Skip when the filter was already loaded (clearFilters, URL restore).
      .subscribe(() => {
        if (this.listUrl.filtersPending()) {
          this.applyFilters();
        }
      });
  }

  ngOnInit(): void {
    // Initial deep link: restore filter, page, size and sort before the first load.
    this.listUrl.restoreInitial(this.route.snapshot.queryParams);
    this.loadBlocks();
    // Back/forward or a new deep link to the list.
    this.route.queryParams
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((params) => {
        if (this.listUrl.restore(params)) {
          this.loadBlocks();
        }
      });
  }

  /**
   * Loads cluster blocks from the backend with current pagination and filters.
   */
  loadBlocks(): void {
    this.isLoading.set(true);
    const criteria = this.buildCriteria();
    this.listUrl.markApplied();
    const progressId = this.notificationService.showProgress('notification.pagination.progress');

    this.clusterService.findBlocksByCriteria(criteria, this.currentPage(), this.pageSize(), this.sortParam()).subscribe({
      next: (page) => {
        this.blocks.set(page.content);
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
    this.loadBlocks();
    this.listUrl.sync();
  }

  /**
   * Clears all filters and reloads.
   */
  clearFilters(): void {
    this.filterName.set('');
    this.currentPage.set(0);
    this.loadBlocks();
    this.listUrl.sync();
  }

  /**
   * Handles sort events from the data table.
   */
  onSort(event: SortEvent): void {
    this.sortParam.set(event.direction ? `${event.column},${event.direction}` : '');
    this.currentPage.set(0);
    this.loadBlocks();
    this.listUrl.sync();
  }

  /**
   * Navigates to a specific page.
   */
  goToPage(page: number): void {
    if (page >= 0 && page < this.totalPages()) {
      this.currentPage.set(page);
      this.loadBlocks();
    }
    this.listUrl.sync();
  }

  /**
   * Changes the page size, resets to page 0 and reloads.
   */
  changePageSize(size: number): void {
    this.pageSize.set(size);
    this.currentPage.set(0);
    this.loadBlocks();
    this.listUrl.sync();
  }

  /**
   * Exports the full filtered list to CSV, ignoring the current pagination. The file is generated
   * by the server (user's language and time zone, same filters, sort and permissions as the list).
   */
  exportCsv(): void {
    if (this.totalElements() === 0) {
      this.notificationService.showError('notification.export.empty');
      return;
    }
    const progressId = this.notificationService.showProgress('notification.export.progress');
    this.clusterService.exportBlocksCsv(this.buildCriteria(), this.sortParam(), this.csvExportService.exportOptions()).subscribe({
      next: (blob) => {
        this.csvExportService.download(blob, 'cluster_blocks');
        this.notificationService.updateToSuccess(progressId, 'notification.export.success');
      },
      error: () => {
        this.notificationService.updateToError(progressId, 'notification.export.error');
      },
    });
  }

  private buildCriteria(): ClusterBlockCriteria {
    const criteria: ClusterBlockCriteria = {};
    if (this.filterName()) criteria.name = this.filterName();
    return criteria;
  }
}
