import { Component, ChangeDetectionStrategy, inject, signal, computed, OnInit, DestroyRef } from '@angular/core';
import { TpModalComponent } from '../../../../shared/components/modal';
import { toObservable, takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { debounceTime, distinctUntilChanged, skip, Observable } from 'rxjs';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Router, ActivatedRoute, Params } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';

import { AuthService } from '../../../../core/services/auth.service';
import { NotificationService } from '../../../../core/services/notification.service';
import { CsvExportService } from '../../../../core/services/csv-export.service';
import { DateService } from '../../../../core/services/date.service';
import { ProfileService } from '../../../../core/services/profile.service';
import { LocalDatePipe } from '../../../../shared/pipes/local-date.pipe';
import { TpDataTableComponent, TpColumnDirective, ColumnDef, SortEvent, SortDirection } from '../../../../shared/components/data-table';
import { ListUrlState, DEFAULT_PAGE_SIZES, sortableColumns, urlFilter, urlText } from '../../../../shared/utils/list-url-state';
import { Profile, ProfileCriteria } from '../../models/profile.model';
import { ProfileFormComponent } from '../profile-form/profile-form.component';
import { TpDetailButtonComponent } from '../../../../shared/components/detail-button';
import { TpEditButtonComponent } from '../../../../shared/components/edit-button';
import { TpDeleteButtonComponent } from '../../../../shared/components/delete-button';
import { TpCreateButtonComponent } from '../../../../shared/components/create-button';
import { TpFilterButtonComponent } from '../../../../shared/components/filter-button';
import { TpClearButtonComponent } from '../../../../shared/components/clear-button';
import { TpExportButtonComponent } from '../../../../shared/components/export-button';

type ViewMode = 'list' | 'detail' | 'create' | 'edit';

/**
 * Profiles management component.
 * Coordinates list (paginated, filterable, CSV export), detail and form views
 * for security profiles. Detail and form views are delegated to child components.
 */
@Component({
  selector: 'app-profile-list',
  standalone: true,
  imports: [CommonModule, FormsModule, TranslatePipe, LocalDatePipe, TpDataTableComponent, TpColumnDirective, ProfileFormComponent, TpDetailButtonComponent, TpEditButtonComponent, TpCreateButtonComponent, TpDeleteButtonComponent, TpFilterButtonComponent, TpClearButtonComponent, TpExportButtonComponent, TpModalComponent],
  templateUrl: './profile-list.component.html',
  styleUrls: ['./profile-list.component.scss'],
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ProfileListComponent implements OnInit {
  private readonly profileService = inject(ProfileService);
  private readonly authService = inject(AuthService);
  private readonly notificationService = inject(NotificationService);
  private readonly csvExportService = inject(CsvExportService);
  private readonly translateService = inject(TranslateService);
  private readonly dateService = inject(DateService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  private readonly destroyRef = inject(DestroyRef);

  // View state
  readonly viewMode = signal<ViewMode>('list');
  readonly isLoading = signal(false);

  // List data
  readonly profiles = signal<Profile[]>([]);
  readonly totalElements = signal(0);
  readonly currentPage = signal(0);
  readonly pageSize = signal(10);
  readonly totalPages = computed(() => Math.ceil(this.totalElements() / this.pageSize()));

  // Table columns
  readonly columns: ColumnDef[] = [
    { key: 'name', header: 'profiles.fields.name', sortable: true, resizable: true, reorderable: true },
    { key: 'description', header: 'profiles.fields.description', sortable: true, resizable: true, reorderable: true, width: '40%' },
    { key: 'actions', header: 'profiles.fields.actions', sortable: true, resizable: true, reorderable: true, cssClass: 'text-center' },
    { key: 'createdAt', header: 'profiles.fields.createdAt', sortable: true, resizable: true, reorderable: true, width: '152px', cssClass: 'text-nowrap' },
  ];

  // Sort state
  readonly sortParam = signal('');

  // Filter
  readonly filterName = signal('');

  // Row selection
  readonly selectedRow = signal<Profile | null>(null);

  // Detail / Form state
  readonly formProfile = signal<Profile>({ id: null, name: '', description: '', actions: [] });
  readonly formActionIds = signal<number[]>([]);
  readonly formReportIds = signal<number[]>([]);
  readonly formMode = signal<'create' | 'edit' | 'view'>('create');

  // Delete confirmation
  readonly showDeleteConfirm = signal(false);
  readonly profileToDelete = signal<Profile | null>(null);

  // Action-based permissions
  readonly canWrite = computed(() => this.authService.hasAction('PROFILE_WRITE'));

  /** Sort indicator passed to the table, so a sort restored from the URL is shown. */
  readonly sortColumn = computed(() => this.sortParam().split(',')[0] ?? '');
  readonly sortDirection = computed(() => (this.sortParam().split(',')[1] ?? '') as SortDirection);

  /**
   * List state ↔ URL: ?name=&page=&size=&sort=. The `actions` column is sorted
   * client-side over the current page (see onSort), so it is not kept in the URL.
   */
  private readonly listUrl = new ListUrlState({
    filters: { name: urlFilter(this.filterName, urlText()) },
    page: this.currentPage,
    pageSize: { signal: this.pageSize, options: DEFAULT_PAGE_SIZES, default: 10 },
    sort: { value: this.sortParam, columns: sortableColumns(this.columns).filter((key) => key !== 'actions') },
    isListView: () => this.viewMode() === 'list',
  });

  constructor() {
    // Automatically apply the filter as the user types, debounced to avoid
    // flooding the backend on every keystroke (mirrors the auto-search UX).
    toObservable(this.filterName)
      .pipe(skip(1), debounceTime(300), distinctUntilChanged(), takeUntilDestroyed())
      // Skip when the filter was already loaded (clearFilter, URL restore).
      .subscribe(() => {
        if (this.listUrl.filtersPending()) {
          this.applyFilter();
        }
      });
  }

  ngOnInit(): void {
    // Initial deep link: restore filter, page, size and sort before the first load.
    if (!this.route.snapshot.queryParams['view']) {
      this.listUrl.restoreInitial(this.route.snapshot.queryParams);
    }
    this.loadProfiles();
    this.route.queryParams
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((params) => this.restoreViewFromParams(params));
  }

  /**
   * Restores the view from URL query params (deep links, back/forward, reload):
   * `?view=create`, `?view=detail&id=<id>`, `?view=edit&id=<id>`, or list.
   */
  private restoreViewFromParams(params: Params): void {
    const view = params['view'] as ViewMode | undefined;
    const id = params['id'] ? Number(params['id']) : null;

    if (view === 'create') {
      if (this.viewMode() !== 'create') {
        this.formProfile.set({ id: null, name: '', description: '', actions: [] });
        this.formActionIds.set([]);
        this.formReportIds.set([]);
        this.formMode.set('create');
        this.viewMode.set('create');
      }
      return;
    }

    if ((view === 'detail' || view === 'edit') && id !== null) {
      const known = this.profiles().find((p) => p.id === id) ?? (this.formProfile().id === id ? this.formProfile() : null);
      const apply = (profile: Profile) => {
        this.formProfile.set({ ...profile });
        this.formActionIds.set(profile.actionIds ?? profile.actions?.map((a) => a.id) ?? []);
        this.formReportIds.set(profile.reportIds ?? []);
        this.formMode.set(view === 'edit' ? 'edit' : 'view');
        this.viewMode.set(view === 'edit' ? 'edit' : 'detail');
      };
      if (known) {
        apply(known);
      } else {
        this.profileService.findById(id).subscribe({
          next: (profile) => apply(profile),
          error: () => this.goToListUrl(),
        });
      }
      return;
    }

    this.viewMode.set('list');
    // Back/forward or a new deep link may carry another list state.
    if (this.listUrl.restore(params)) {
      this.loadProfiles();
    }
  }

  // ─── List Actions ──────────────────────────────────────────

  loadProfiles(): void {
    this.isLoading.set(true);
    const criteria: ProfileCriteria = {};
    this.listUrl.markApplied();
    if (this.filterName()) {
      criteria.name = this.filterName();
    }

    this.profileService.findByCriteria(criteria, this.currentPage(), this.pageSize(), this.sortParam()).subscribe({
      next: (page) => {
        this.profiles.set(page.content);
        this.totalElements.set(page.page.totalElements);
        this.isLoading.set(false);
      },
      error: () => {
        this.isLoading.set(false);
        this.notificationService.showError('notification.error');
      },
    });
  }

  applyFilter(): void {
    this.currentPage.set(0);
    this.loadProfiles();
    this.listUrl.sync();
  }

  clearFilter(): void {
    this.filterName.set('');
    this.currentPage.set(0);
    this.loadProfiles();
    this.listUrl.sync();
  }

  onSort(event: SortEvent): void {
    // The "actions" column shows the count of assigned actions, which is not a
    // sortable JPA property on the Profile entity. Sort it client-side over the
    // current page instead of sending an invalid sort param to the backend.
    if (event.column === 'actions') {
      this.sortActionsClientSide(event.direction);
      return;
    }

    this.sortParam.set(event.direction ? `${event.column},${event.direction}` : '');
    this.currentPage.set(0);
    this.loadProfiles();
    this.listUrl.sync();
  }

  /**
   * Sorts the currently loaded profiles by their action count on the client.
   * Used for the "actions" column, which is a computed count with no
   * server-side ordering support. A null direction restores the server order.
   */
  private sortActionsClientSide(direction: SortDirection): void {
    if (!direction) {
      this.loadProfiles();
      return;
    }

    const factor = direction === 'asc' ? 1 : -1;
    const sorted = [...this.profiles()].sort(
      (a, b) => factor * (this.actionCount(a) - this.actionCount(b))
    );
    this.profiles.set(sorted);
  }

  /** Returns the number of actions assigned to a profile. */
  private actionCount(profile: Profile): number {
    return (profile.actions ?? profile.actionIds ?? []).length;
  }

  goToPage(page: number): void {
    if (page >= 0 && page < this.totalPages()) {
      this.currentPage.set(page);
      this.loadProfiles();
    }
    this.listUrl.sync();
  }

  changePageSize(size: number): void {
    this.pageSize.set(size);
    this.currentPage.set(0);
    this.loadProfiles();
    this.listUrl.sync();
  }

  selectRow(profile: Profile): void {
    this.selectedRow.set(this.selectedRow()?.id === profile.id ? null : profile);
  }

  viewSelectedProfile(): void {
    const row = this.selectedRow();
    if (row) {
      this.showDetail(row);
    }
  }

  editSelectedProfile(): void {
    const row = this.selectedRow();
    if (row) {
      this.showEditForm(row);
    }
  }

  deleteSelectedProfile(): void {
    const row = this.selectedRow();
    if (row) {
      this.confirmDelete(row);
    }
  }

  /**
   * Exports the full filtered list to CSV, ignoring the current pagination.
   * Fetches all rows matching the active filter from the backend.
   */
  exportCsv(): void {
    const criteria: ProfileCriteria = {};
    if (this.filterName()) {
      criteria.name = this.filterName();
    }

    this.profileService.findAllByCriteria(criteria, this.sortParam()).subscribe({
      next: (data) => {
        if (data.length === 0) {
          this.notificationService.showError('notification.export.empty');
          return;
        }

        const headers = [
          this.translateService.instant('profiles.fields.name'),
          this.translateService.instant('profiles.fields.description'),
          this.translateService.instant('profiles.fields.actions'),
          this.translateService.instant('profiles.fields.createdAt'),
        ];

        const rows = data.map((p) => [
          p.name,
          p.description ?? '',
          p.actions?.map((a) => a.code).join('; ') ?? '',
          p.createdAt ? this.dateService.toLocalString(p.createdAt) : '',
        ]);

        this.csvExportService.export(headers, rows, 'profiles');
        this.notificationService.showSuccess('notification.export.success');
      },
      error: () => {
        this.notificationService.showError('notification.export.error');
      },
    });
  }

  // ─── Navigation ────────────────────────────────────────────

  showDetail(profile: Profile): void {
    this.formProfile.set({ ...profile });
    const ids = profile.actionIds ?? profile.actions?.map((a) => a.id) ?? [];
    this.formActionIds.set(ids);
    this.formReportIds.set(profile.reportIds ?? []);
    this.formMode.set('view');
    this.viewMode.set('detail');
    this.navigateToView('detail', profile.id);
  }

  showCreateForm(): void {
    this.formProfile.set({ id: null, name: '', description: '', actions: [] });
    this.formActionIds.set([]);
    this.formReportIds.set([]);
    this.formMode.set('create');
    this.viewMode.set('create');
    this.navigateToView('create', null);
  }

  showEditForm(profile: Profile): void {
    this.formProfile.set({ ...profile });
    const ids = profile.actionIds ?? profile.actions?.map((a) => a.id) ?? [];
    this.formActionIds.set(ids);
    this.formReportIds.set(profile.reportIds ?? []);
    this.formMode.set('edit');
    this.viewMode.set('edit');
    this.navigateToView('edit', profile.id);
  }

  backToList(): void {
    this.viewMode.set('list');
    this.goToListUrl();
    this.loadProfiles();
  }

  /** Reflects the current sub-view in the URL query params for deep linking. */
  private navigateToView(view: Exclude<ViewMode, 'list'>, id: number | null | undefined): void {
    const queryParams: Params = id == null ? { view } : { view, id };
    this.router.navigate([], { relativeTo: this.route, queryParams, queryParamsHandling: '' });
  }

  /** Navigates back to the plain list URL (clears the sub-view query params). */
  private goToListUrl(): void {
    this.router.navigate([], { relativeTo: this.route, queryParams: this.listUrl.toParams() });
  }

  // ─── CRUD Actions ──────────────────────────────────────────

  saveProfile(event: { profile: Profile; actionIds: number[]; reportIds: number[] }): void {
    const { profile, actionIds, reportIds } = event;

    const payload = {
      id: profile.id,
      name: profile.name,
      description: profile.description ?? null,
      actionIds,
      reportIds,
    };

    const isEdit = this.formMode() === 'edit';

    let operation: Observable<Profile>;
    if (isEdit) {
      const profileId = profile.id;
      if (profileId === null) {
        return;
      }
      operation = this.profileService.update(profileId, payload as any);
    } else {
      operation = this.profileService.create(payload as any);
    }

    const progressId = this.notificationService.showProgress(
      isEdit ? 'notification.update.progress' : 'notification.create.progress'
    );

    operation.subscribe({
      next: () => {
        this.notificationService.updateToSuccess(
          progressId,
          isEdit ? 'notification.update.success' : 'notification.create.success'
        );
        this.backToList();
      },
      error: () => {
        this.notificationService.updateToError(
          progressId,
          isEdit ? 'notification.update.error' : 'notification.create.error'
        );
      },
    });
  }

  confirmDelete(profile: Profile): void {
    this.profileToDelete.set(profile);
    this.showDeleteConfirm.set(true);
  }

  cancelDelete(): void {
    this.showDeleteConfirm.set(false);
    this.profileToDelete.set(null);
  }

  executeDelete(): void {
    const profile = this.profileToDelete();
    if (!profile?.id) return;

    this.showDeleteConfirm.set(false);
    const progressId = this.notificationService.showProgress('notification.delete.progress');

    this.profileService.delete(profile.id).subscribe({
      next: () => {
        this.notificationService.updateToSuccess(progressId, 'notification.delete.success');
        this.profileToDelete.set(null);
        this.loadProfiles();
      },
      error: () => {
        this.notificationService.updateToError(progressId, 'notification.delete.error');
        this.profileToDelete.set(null);
      },
    });
  }
}
