import { Component, ChangeDetectionStrategy, inject, signal, computed, OnInit, DestroyRef } from '@angular/core';
import { TpModalComponent } from '../../../../shared/components/modal';
import { ListUrlState, DEFAULT_PAGE_SIZES, sortableColumns, urlBoolean, urlFilter, urlPositiveInt, urlText } from '../../../../shared/utils/list-url-state';
import { toObservable, takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { debounceTime, distinctUntilChanged, skip } from 'rxjs';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Router, ActivatedRoute, Params } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';

import { UserService } from '../../../../core/services/user.service';
import { AuthService } from '../../../../core/services/auth.service';
import { NotificationService } from '../../../../core/services/notification.service';
import { CsvExportService } from '../../../../core/services/csv-export.service';
import { DateService } from '../../../../core/services/date.service';
import { LocalDatePipe } from '../../../../shared/pipes/local-date.pipe';
import { TpDataTableComponent, TpColumnDirective, ColumnDef, SortEvent, SortDirection } from '../../../../shared/components/data-table';
import { UserDTO, UserCriteria } from '../../../../core/models/user.model';
import { UserFormComponent } from '../user-form/user-form.component';
import { TpProfileSelectComponent } from '../../../../shared/components/profile-select';
import { TpDetailButtonComponent } from '../../../../shared/components/detail-button';
import { TpEditButtonComponent } from '../../../../shared/components/edit-button';
import { TpDeleteButtonComponent } from '../../../../shared/components/delete-button';
import { TpCreateButtonComponent } from '../../../../shared/components/create-button';
import { TpFilterButtonComponent } from '../../../../shared/components/filter-button';
import { TpClearButtonComponent } from '../../../../shared/components/clear-button';
import { TpExportButtonComponent } from '../../../../shared/components/export-button';

type ViewMode = 'list' | 'detail' | 'create' | 'edit';

@Component({
  selector: 'app-user-list',
  standalone: true,
  imports: [CommonModule, FormsModule, TranslatePipe, LocalDatePipe, TpDataTableComponent, TpColumnDirective, UserFormComponent, TpProfileSelectComponent, TpDetailButtonComponent, TpEditButtonComponent, TpCreateButtonComponent, TpDeleteButtonComponent, TpFilterButtonComponent, TpClearButtonComponent, TpExportButtonComponent, TpModalComponent],
  templateUrl: './user-list.component.html',
  styleUrl: './user-list.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class UserListComponent implements OnInit {
  private readonly userService = inject(UserService);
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

  // List state
  readonly users = signal<UserDTO[]>([]);
  readonly totalElements = signal(0);
  readonly totalPages = signal(0);
  readonly currentPage = signal(0);
  readonly pageSize = signal(10);

  // Table columns
  readonly columns: ColumnDef[] = [
    { key: 'username', header: 'users.fields.username', sortable: true, resizable: true, reorderable: true },
    { key: 'firstName', header: 'users.fields.firstName', sortable: true, resizable: true, reorderable: true },
    { key: 'lastName', header: 'users.fields.lastName', sortable: true, resizable: true, reorderable: true },
    { key: 'email', header: 'users.fields.email', sortable: true, resizable: true, reorderable: true },
    { key: 'profileName', header: 'users.fields.profile', sortable: true, resizable: true, reorderable: true },
    { key: 'locked', header: 'users.fields.locked', resizable: true, reorderable: true },
    { key: 'lastAccess', header: 'users.fields.lastAccess', sortable: true, resizable: true, reorderable: true, width: '152px', cssClass: 'text-nowrap' },
  ];

  // Sort state
  readonly sortParam = signal('');
  /** Sort indicator passed to the table, so a sort restored from the URL is shown. */
  readonly sortColumn = computed(() => this.sortParam().split(',')[0] ?? '');
  readonly sortDirection = computed(() => (this.sortParam().split(',')[1] ?? '') as SortDirection);

  // Filter state
  readonly criteria = signal<UserCriteria>({});
  readonly filterUsername = signal('');
  readonly filterFirstName = signal('');
  readonly filterProfileId = signal<number | null>(null);
  /** Lock-state filter: null (all), true (locked only), false (unlocked only). */
  readonly filterLocked = signal<boolean | null>(null);

  // Detail / Form state
  readonly selectedRow = signal<UserDTO | null>(null);
  readonly formUser = signal<UserDTO>(this.emptyUser());
  readonly formMode = signal<'create' | 'edit' | 'view'>('create');

  // Permissions
  readonly canWrite = computed(() => this.authService.hasAction('USER_WRITE'));

  // Delete confirmation
  readonly showDeleteConfirm = signal(false);
  readonly userToDelete = signal<UserDTO | null>(null);

  /** List state ↔ URL: ?username=&firstName=&profileId=&locked=&page=&size=&sort= */
  private readonly listUrl = new ListUrlState({
    filters: {
      username: urlFilter(this.filterUsername, urlText()),
      firstName: urlFilter(this.filterFirstName, urlText()),
      profileId: urlFilter(this.filterProfileId, urlPositiveInt()),
      locked: urlFilter(this.filterLocked, urlBoolean()),
    },
    page: this.currentPage,
    pageSize: { signal: this.pageSize, options: DEFAULT_PAGE_SIZES, default: 10 },
    sort: { value: this.sortParam, columns: sortableColumns(this.columns) },
    isListView: () => this.viewMode() === 'list',
  });

  /** Snapshot of the active filter values. Drives automatic (debounced) search. */
  private readonly filterState = computed(() => ({
    username: this.filterUsername(),
    firstName: this.filterFirstName(),
    profileId: this.filterProfileId(),
    locked: this.filterLocked(),
  }));

  constructor() {
    // Automatically apply filters as the user types or picks a profile,
    // debounced to avoid flooding the backend on every keystroke.
    toObservable(this.filterState)
      .pipe(
        skip(1),
        debounceTime(300),
        distinctUntilChanged((a, b) =>
          a.username === b.username && a.firstName === b.firstName
          && a.profileId === b.profileId && a.locked === b.locked),
        takeUntilDestroyed(),
      )
      // Skip when the filters already match the applied criteria: clearFilters() and
      // URL restores apply the criteria themselves, so searching again would duplicate it.
      .subscribe(() => {
        if (this.listUrl.filtersPending()) {
          this.applyFilters();
        }
      });
  }

  ngOnInit(): void {
    // Initial deep link (list URL with filters, page, size or sort; e.g. global
    // search "Ver todos"): restore the list state before the first load.
    const initialParams = this.route.snapshot.queryParams;
    if (!initialParams['view']) {
      this.listUrl.restoreInitial(initialParams);
      this.setCriteriaFromFilters();
    }
    this.loadUsers();
    // React to query-param changes (deep links, browser back/forward, reload).
    this.route.queryParams
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((params) => this.restoreViewFromParams(params));
  }

  /**
   * Restores the view (list / detail / create / edit) from the URL query params,
   * enabling deep linking, shareable URLs and working browser back/forward.
   * - `?view=create`         → create form
   * - `?view=detail&id=<id>` → read-only detail of that user
   * - `?view=edit&id=<id>`   → edit form of that user
   * - (none)                 → list
   */
  private restoreViewFromParams(params: Params): void {
    const view = params['view'] as ViewMode | undefined;
    const id = params['id'] ? Number(params['id']) : null;

    if (view === 'create') {
      // No id needed for creation.
      if (this.viewMode() !== 'create') {
        this.formUser.set(this.emptyUser());
        this.formMode.set('create');
        this.viewMode.set('create');
      }
      return;
    }

    if ((view === 'detail' || view === 'edit') && id !== null) {
      // Reuse the row if already loaded; otherwise fetch it (deep link / reload).
      const known = this.users().find((u) => u.id === id) ?? (this.formUser().id === id ? this.formUser() : null);
      const apply = (user: UserDTO) => {
        this.formUser.set({ ...user });
        this.formMode.set(view === 'edit' ? 'edit' : 'view');
        this.viewMode.set(view === 'edit' ? 'edit' : 'detail');
      };
      if (known) {
        apply(known);
      } else {
        this.userService.findById(id).subscribe({
          next: (user) => apply(user),
          error: () => this.goToListUrl(),
        });
      }
      return;
    }

    // Default: list view. Back/forward or a new deep link may carry another list state.
    this.viewMode.set('list');
    if (this.listUrl.restore(params)) {
      this.setCriteriaFromFilters();
      this.loadUsersWithProgress();
    }
  }

  /** Criteria derived from the current filter signals. */
  private buildCriteria(): UserCriteria {
    return {
      username: this.filterUsername() || undefined,
      firstName: this.filterFirstName() || undefined,
      profileId: this.filterProfileId() ?? undefined,
      locked: this.filterLocked() ?? undefined,
    };
  }

  /** Applies the filter signals as the search criteria (the next load uses them). */
  private setCriteriaFromFilters(): void {
    this.criteria.set(this.buildCriteria());
    this.listUrl.markApplied();
  }

  // ─── List Actions ──────────────────────────────────────────

  loadUsers(): void {
    this.isLoading.set(true);
    this.userService.findByCriteria(this.criteria(), this.currentPage(), this.pageSize(), this.sortParam()).subscribe({
      next: (page) => {
        this.users.set(page.content);
        this.totalElements.set(page.page.totalElements);
        this.totalPages.set(page.page.totalPages);
        this.isLoading.set(false);
      },
      error: () => {
        this.isLoading.set(false);
      },
    });
  }

  /**
   * Loads users with a progress notification shown during the operation.
   * Used for user-initiated actions like pagination and filtering.
   */
  private loadUsersWithProgress(): void {
    this.isLoading.set(true);
    const notifId = this.notificationService.showProgress('notification.pagination.progress');
    this.userService.findByCriteria(this.criteria(), this.currentPage(), this.pageSize(), this.sortParam()).subscribe({
      next: (page) => {
        this.users.set(page.content);
        this.totalElements.set(page.page.totalElements);
        this.totalPages.set(page.page.totalPages);
        this.isLoading.set(false);
        this.notificationService.dismiss(notifId);
      },
      error: () => {
        this.isLoading.set(false);
        this.notificationService.updateToError(notifId, 'notification.error');
      },
    });
  }

  applyFilters(): void {
    this.setCriteriaFromFilters();
    this.currentPage.set(0);
    this.loadUsersWithProgress();
    this.listUrl.sync();
  }

  clearFilters(): void {
    this.filterUsername.set('');
    this.filterFirstName.set('');
    this.filterProfileId.set(null);
    this.filterLocked.set(null);
    this.setCriteriaFromFilters();
    this.currentPage.set(0);
    this.loadUsersWithProgress();
    this.listUrl.sync();
  }

  goToPage(page: number): void {
    if (page >= 0 && page < this.totalPages()) {
      this.currentPage.set(page);
      this.loadUsersWithProgress();
      this.listUrl.sync();
    }
  }

  changePageSize(size: number): void {
    this.pageSize.set(size);
    this.currentPage.set(0);
    this.loadUsersWithProgress();
    this.listUrl.sync();
  }

  onSort(event: SortEvent): void {
    this.sortParam.set(event.direction ? `${event.column},${event.direction}` : '');
    this.currentPage.set(0);
    this.loadUsersWithProgress();
    this.listUrl.sync();
  }

  selectRow(user: UserDTO): void {
    this.selectedRow.set(this.selectedRow()?.id === user.id ? null : user);
  }

  viewSelectedUser(): void {
    const user = this.selectedRow();
    if (user) {
      this.showDetail(user);
    }
  }

  editSelectedUser(): void {
    const user = this.selectedRow();
    if (user) {
      this.showEditForm(user);
    }
  }

  deleteSelectedUser(): void {
    const user = this.selectedRow();
    if (user) {
      this.confirmDelete(user);
    }
  }

  /**
   * Exports the full filtered list to CSV, ignoring the current pagination.
   * Fetches all rows matching the active criteria from the backend.
   */
  exportCsv(): void {
    const notifId = this.notificationService.showProgress('notification.export.progress');

    this.userService.findAllByCriteria(this.criteria(), this.sortParam()).subscribe({
      next: (data) => {
        if (data.length === 0) {
          this.notificationService.updateToError(notifId, 'notification.export.empty');
          return;
        }

        const headers = [
          this.translateService.instant('users.fields.username'),
          this.translateService.instant('users.fields.firstName'),
          this.translateService.instant('users.fields.lastName'),
          this.translateService.instant('users.fields.email'),
          this.translateService.instant('users.fields.profile'),
          this.translateService.instant('users.fields.locked'),
          this.translateService.instant('users.fields.lastAccess'),
        ];

        const rows = data.map(u => [
          u.username,
          u.firstName ?? '',
          u.lastName ?? '',
          u.email ?? '',
          u.profileName ?? '',
          this.translateService.instant(u.locked ? 'common.yes' : 'common.no'),
          u.lastAccess ? this.dateService.toLocalString(u.lastAccess) : '',
        ]);

        this.csvExportService.export(headers, rows, 'users');
        this.notificationService.updateToSuccess(notifId, 'notification.export.success');
      },
      error: () => {
        this.notificationService.updateToError(notifId, 'notification.export.error');
      },
    });
  }

  // ─── Navigation ────────────────────────────────────────────

  showDetail(user: UserDTO): void {
    this.formUser.set({ ...user });
    this.formMode.set('view');
    this.viewMode.set('detail');
    this.navigateToView('detail', user.id);
  }

  showCreateForm(): void {
    this.formUser.set(this.emptyUser());
    this.formMode.set('create');
    this.viewMode.set('create');
    this.navigateToView('create', null);
  }

  showEditForm(user: UserDTO): void {
    this.formUser.set({ ...user });
    this.formMode.set('edit');
    this.viewMode.set('edit');
    this.navigateToView('edit', user.id);
  }

  backToList(): void {
    this.viewMode.set('list');
    this.goToListUrl();
  }

  /**
   * Updates the URL query params to reflect the current sub-view, so the state is
   * deep-linkable and the browser back/forward buttons work. The actual view state
   * is applied by the queryParams subscription (single source of truth).
   */
  private navigateToView(view: Exclude<ViewMode, 'list'>, id: number | null | undefined): void {
    const queryParams: Params = id == null ? { view } : { view, id };
    this.router.navigate([], { relativeTo: this.route, queryParams, queryParamsHandling: '' });
  }

  /** Navigates back to the list URL: clears the sub-view params and keeps the list state. */
  private goToListUrl(): void {
    this.router.navigate([], { relativeTo: this.route, queryParams: this.listUrl.toParams() });
  }

  // ─── CRUD Actions ──────────────────────────────────────────

  saveUser(user: UserDTO): void {
    if (this.formMode() === 'create') {
      const notifId = this.notificationService.showProgress('notification.create.progress');
      this.userService.create(user).subscribe({
        next: () => {
          this.notificationService.updateToSuccess(notifId, 'notification.create.success');
          this.backToList();
          this.loadUsers();
        },
        error: () => {
          this.notificationService.updateToError(notifId, 'notification.create.error');
        },
      });
    } else {
      if (user.id === null) {
        return;
      }
      const notifId = this.notificationService.showProgress('notification.update.progress');
      this.userService.update(user.id, user).subscribe({
        next: () => {
          this.notificationService.updateToSuccess(notifId, 'notification.update.success');
          this.backToList();
          this.loadUsers();
        },
        error: () => {
          this.notificationService.updateToError(notifId, 'notification.update.error');
        },
      });
    }
  }

  confirmDelete(user: UserDTO): void {
    this.userToDelete.set(user);
    this.showDeleteConfirm.set(true);
  }

  cancelDelete(): void {
    this.showDeleteConfirm.set(false);
    this.userToDelete.set(null);
  }

  executeDelete(): void {
    const user = this.userToDelete();
    if (!user?.id) {
      return;
    }
    this.showDeleteConfirm.set(false);
    const notifId = this.notificationService.showProgress('notification.delete.progress');
    this.userService.delete(user.id).subscribe({
      next: () => {
        this.notificationService.updateToSuccess(notifId, 'notification.delete.success');
        this.userToDelete.set(null);
        this.loadUsers();
      },
      error: () => {
        this.notificationService.updateToError(notifId, 'notification.delete.error');
        this.userToDelete.set(null);
      },
    });
  }

  // ─── Form Helpers ──────────────────────────────────────────




  // ─── Private ───────────────────────────────────────────────

  private emptyUser(): UserDTO {
    return {
      id: null,
      username: '',
      password: '',
      firstName: null,
      lastName: null,
      email: null,
      profileId: null,
      lastAccess: null,
      createdAt: null,
      lastModifiedAt: null,
      locked: false,
    };
  }
}
