import { Component, ChangeDetectionStrategy, inject, signal, computed, OnInit, DestroyRef } from '@angular/core';
import { takeUntilDestroyed, toObservable } from '@angular/core/rxjs-interop';
import { debounceTime, skip } from 'rxjs';
import { FormsModule } from '@angular/forms';
import { Router, ActivatedRoute, Params } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';

import { InterfaceService } from '../../../../core/services/interface.service';
import { NotificationService } from '../../../../core/services/notification.service';
import { DateService } from '../../../../core/services/date.service';
import { CsvExportService } from '../../../../core/services/csv-export.service';
import { LocalDatePipe } from '../../../../shared/pipes/local-date.pipe';
import { TpDataTableComponent, TpColumnDirective, ColumnDef, SortEvent, SortDirection } from '../../../../shared/components/data-table';
import { ListUrlState, sortableColumns, urlFilter, urlOneOf, urlText } from '../../../../shared/utils/list-url-state';
import { InterfaceConfig, InterfaceConfigCriteria, InterfaceStatus } from '../../../../core/models/interface.model';
import { ConfigurationFormComponent } from '../configuration-form/configuration-form.component';
import { ProtocolSelectComponent } from '../../components/protocol-select';
import { TpDetailButtonComponent } from '../../../../shared/components/detail-button';
import { TpFilterButtonComponent } from '../../../../shared/components/filter-button';
import { TpClearButtonComponent } from '../../../../shared/components/clear-button';
import { TpExportButtonComponent } from '../../../../shared/components/export-button';

/** Primitive values that can be compared as text without object stringification. */
type SortableValue = string | number | boolean | null | undefined;

/**
 * Interface configuration list component.
 * Displays all interface configurations with status indicators (read-only).
 * Client-side filtering and pagination for consistency with the standard listing pattern.
 * Supports row selection and a read-only detail view rendered via ConfigurationFormComponent.
 */
@Component({
  selector: 'app-configuration-list',
  standalone: true,
  imports: [FormsModule, TranslatePipe, LocalDatePipe, TpDataTableComponent, TpColumnDirective, ConfigurationFormComponent, ProtocolSelectComponent, TpDetailButtonComponent, TpFilterButtonComponent, TpClearButtonComponent, TpExportButtonComponent],
  templateUrl: './configuration-list.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ConfigurationListComponent implements OnInit {
  private readonly interfaceService = inject(InterfaceService);
  private readonly notificationService = inject(NotificationService);
  private readonly translateService = inject(TranslateService);
  private readonly dateService = inject(DateService);
  private readonly csvExportService = inject(CsvExportService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  private readonly destroyRef = inject(DestroyRef);

  // View state
  readonly viewMode = signal<'list' | 'detail'>('list');
  readonly selectedConfig = signal<InterfaceConfig | null>(null);

  // Data state
  readonly configurations = signal<InterfaceConfig[]>([]);
  readonly isLoading = signal(false);

  // Selection
  readonly selectedRow = signal<InterfaceConfig | null>(null);

  // Sort state
  readonly sortColumn = signal('');
  readonly sortDirection = signal<SortDirection>('');

  // Filters
  readonly filterName = signal('');
  readonly filterProtocol = signal('');
  readonly filterStatus = signal('');

  // Pagination
  readonly pageSizes = [5, 10, 20, 50];
  readonly pageSize = signal(10);
  readonly currentPage = signal(0);

  // Column definitions for tp-data-table
  readonly columns: ColumnDef[] = [
    { key: 'name', header: 'interfaces.configuration.fields.name', sortable: true, resizable: true, reorderable: true },
    { key: 'protocol', header: 'interfaces.configuration.fields.protocol', sortable: true, resizable: true, reorderable: true },
    { key: 'url', header: 'interfaces.configuration.fields.url' },
    { key: 'status', header: 'interfaces.configuration.fields.status', sortable: true, resizable: true, reorderable: true },
    { key: 'checkFrequency', header: 'interfaces.configuration.fields.checkFrequency', sortable: true, resizable: true, reorderable: true, cssClass: 'text-end' },
    { key: 'lastModifiedAt', header: 'interfaces.configuration.fields.lastModifiedAt', sortable: true, resizable: true, reorderable: true, width: '152px', cssClass: 'text-nowrap' },
  ];

  // Computed: filtered configurations
  readonly filteredConfigs = computed(() => {
    let configs = this.configurations();
    const name = this.filterName().trim().toLowerCase();
    const protocol = this.filterProtocol();
    const status = this.filterStatus();

    if (name) {
      configs = configs.filter((c) => c.name.toLowerCase().includes(name));
    }
    if (protocol) {
      configs = configs.filter((c) => c.protocol === protocol);
    }
    if (status) {
      configs = configs.filter((c) => c.status === status);
    }

    // Apply sort
    const col = this.sortColumn();
    const dir = this.sortDirection();
    if (col && dir) {
      configs = [...configs].sort((a, b) => {
        const aVal = (a as unknown as Record<string, SortableValue>)[col];
        const bVal = (b as unknown as Record<string, SortableValue>)[col];
        const comparison = String(aVal ?? '').localeCompare(String(bVal ?? ''), undefined, { numeric: true, sensitivity: 'base' });
        return dir === 'asc' ? comparison : -comparison;
      });
    }

    return configs;
  });

  // Computed: pagination metadata
  readonly totalElements = computed(() => this.filteredConfigs().length);
  readonly totalPages = computed(() => Math.ceil(this.totalElements() / this.pageSize()) || 1);
  readonly paginatedConfigs = computed(() => {
    const start = this.currentPage() * this.pageSize();
    return this.filteredConfigs().slice(start, start + this.pageSize());
  });
  readonly showingFrom = computed(() => (this.totalElements() === 0 ? 0 : this.currentPage() * this.pageSize() + 1));
  readonly showingTo = computed(() => Math.min((this.currentPage() + 1) * this.pageSize(), this.totalElements()));

  /**
   * List state ↔ URL: ?name=&protocol=&status=&sort=. Configurations are loaded in full and
   * paginated in the browser, so only the filters and the sort are kept in the URL.
   * `?name=` is also the global search "Ver todos" link.
   */
  private readonly listUrl = new ListUrlState({
    filters: {
      name: urlFilter(this.filterName, urlText()),
      protocol: urlFilter(this.filterProtocol, urlOneOf(['REST', 'SOAP', 'LDAP', 'SMTP'])),
      status: urlFilter(this.filterStatus, urlOneOf(['ACTIVE', 'INACTIVE', 'ERROR'])),
    },
    sort: { column: this.sortColumn, direction: this.sortDirection, columns: sortableColumns(this.columns) },
    isListView: () => this.viewMode() === 'list',
  });

  constructor() {
    // Filtering is client-side and immediate; write the filters to the URL once the
    // user pauses typing, so the history is not rewritten on every keystroke.
    toObservable(computed(() => [this.filterName(), this.filterProtocol(), this.filterStatus()]))
      .pipe(skip(1), debounceTime(300), takeUntilDestroyed())
      .subscribe(() => this.listUrl.sync());
  }

  ngOnInit(): void {
    // Initial deep link: restore filters and sort before the first load.
    if (!this.route.snapshot.queryParams['view']) {
      this.listUrl.restoreInitial(this.route.snapshot.queryParams);
    }
    this.loadConfigurations();
    this.route.queryParams
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((params) => this.restoreViewFromParams(params));
  }

  /**
   * Restores the view from URL query params (deep links, back/forward, reload):
   * `?view=detail&id=<id>` or list.
   */
  private restoreViewFromParams(params: Params): void {
    const view = params['view'];
    const id = params['id'] ? Number(params['id']) : null;

    if (view === 'detail' && id !== null) {
      const known = this.configurations().find((c) => c.id === id) ?? (this.selectedConfig()?.id === id ? this.selectedConfig() : null);
      if (known) {
        this.selectedConfig.set(known);
        this.viewMode.set('detail');
      } else {
        this.interfaceService.findConfigurationById(id).subscribe({
          next: (config) => {
            this.selectedConfig.set(config);
            this.viewMode.set('detail');
          },
          error: () => this.goToListUrl(),
        });
      }
      return;
    }

    this.viewMode.set('list');
    // Back/forward or a new deep link (e.g. global search `?name=`): filtering is reactive.
    if (this.listUrl.restore(params)) {
      this.currentPage.set(0);
    }
  }

  /**
   * Loads all interface configurations from the backend.
   */
  loadConfigurations(): void {
    this.isLoading.set(true);
    const progressId = this.notificationService.showProgress('notification.pagination.progress');

    this.interfaceService.findAllConfigurations().subscribe({
      next: (configs) => {
        this.configurations.set(configs);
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
   * Selects or deselects a row in the table.
   */
  selectRow(config: InterfaceConfig): void {
    this.selectedRow.set(this.selectedRow()?.id === config.id ? null : config);
  }

  /**
   * Applies filters and resets pagination.
   */
  applyFilters(): void {
    this.currentPage.set(0);
    this.selectedRow.set(null);
  }

  /**
   * Clears all filters and resets pagination.
   */
  clearFilters(): void {
    this.filterName.set('');
    this.filterProtocol.set('');
    this.filterStatus.set('');
    this.currentPage.set(0);
    this.selectedRow.set(null);
    this.listUrl.sync();
  }

  /**
   * Handles sort events from the data table.
   */
  onSort(event: SortEvent): void {
    this.sortColumn.set(event.column);
    this.sortDirection.set(event.direction);
    this.currentPage.set(0);
    this.listUrl.sync();
  }

  /**
   * Navigates to a specific page.
   */
  goToPage(page: number): void {
    if (page >= 0 && page < this.totalPages()) {
      this.currentPage.set(page);
    }
  }

  /**
   * Changes the page size and resets to page 0.
   */
  changePageSize(size: number): void {
    this.pageSize.set(size);
    this.currentPage.set(0);
  }

  /**
   * Opens the detail view for the currently selected row.
   */
  viewSelectedDetail(): void {
    const config = this.selectedRow();
    if (config) {
      this.viewDetail(config);
    }
  }

  /**
   * Opens the detail view for a configuration.
   */
  viewDetail(config: InterfaceConfig): void {
    this.selectedConfig.set(config);
    this.viewMode.set('detail');
    this.navigateToDetail(config.id);
  }

  /**
   * Returns to the list view.
   */
  backToList(): void {
    this.viewMode.set('list');
    this.selectedConfig.set(null);
    this.goToListUrl();
  }

  /** Reflects the detail sub-view in the URL query params for deep linking. */
  private navigateToDetail(id: number): void {
    this.router.navigate([], { relativeTo: this.route, queryParams: { view: 'detail', id }, queryParamsHandling: '' });
  }

  /** Navigates back to the plain list URL (clears the sub-view query params). */
  private goToListUrl(): void {
    this.router.navigate([], { relativeTo: this.route, queryParams: this.listUrl.toParams() });
  }

  /**
   * Exports the current filtered data as CSV.
   */
  exportCsv(): void {
    if (this.totalElements() === 0) {
      this.notificationService.showError('notification.export.empty');
      return;
    }
    const col = this.sortColumn();
    const dir = this.sortDirection();
    const criteria: InterfaceConfigCriteria = {};
    if (this.filterName().trim()) criteria.name = this.filterName().trim();
    if (this.filterProtocol()) criteria.protocol = this.filterProtocol();
    if (this.filterStatus()) criteria.status = this.filterStatus() as InterfaceStatus;
    const progressId = this.notificationService.showProgress('notification.export.progress');
    this.interfaceService
      .exportConfigurationsCsv(criteria, col && dir ? `${col},${dir}` : undefined, this.csvExportService.exportOptions())
      .subscribe({
        next: (blob) => {
          this.csvExportService.download(blob, 'interface-configurations');
          this.notificationService.updateToSuccess(progressId, 'notification.export.success');
        },
        error: () => {
          this.notificationService.updateToError(progressId, 'notification.export.error');
        },
      });
  }
}
