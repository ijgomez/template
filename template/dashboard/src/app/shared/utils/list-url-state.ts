import { WritableSignal, inject } from '@angular/core';
import { ActivatedRoute, Params, Router } from '@angular/router';

/**
 * Two-way mapping between list screen state (filters, page, page size, sort) and
 * the URL query params, so a list can be reloaded, shared and navigated with the
 * browser back/forward buttons. Pattern: template-docs/03-technical/frontend/list-filters.md §7.
 *
 * Rules:
 * - Default values are not written: an unfiltered list on page 1 has a clean URL.
 * - `page` is 1-based in the URL (the components and the API are 0-based).
 * - Invalid values are ignored and fall back to the default.
 * - URL writes use `replaceUrl`, so filter changes do not flood the history.
 */

/** Reads and writes one filter value as a query param. */
export interface UrlParamCodec<T> {
  /** Value for a raw query param; invalid or missing values give the default. */
  read(raw: unknown): T;
  /** Query param value, or `null` for the default (omitted from the URL). */
  write(value: T): string | null;
}

/** Free text; default `''`. */
export function urlText(): UrlParamCodec<string> {
  return {
    read: (raw) => (raw == null ? '' : String(raw)),
    write: (value) => (value ? value : null),
  };
}

/** Positive integer id (e.g. a profile id); default `null`. */
export function urlPositiveInt(): UrlParamCodec<number | null> {
  return {
    read: (raw) => {
      const value = Number(raw);
      return raw != null && raw !== '' && Number.isInteger(value) && value > 0 ? value : null;
    },
    write: (value) => (value == null ? null : String(value)),
  };
}

/** Tri-state boolean (`true` / `false` / all); default `null`. */
export function urlBoolean(): UrlParamCodec<boolean | null> {
  return {
    read: (raw) => (raw === 'true' ? true : raw === 'false' ? false : null),
    write: (value) => (value == null ? null : String(value)),
  };
}

/** One of a fixed set of values (select filters); default `''`. */
export function urlOneOf<T extends string>(allowed: readonly T[]): UrlParamCodec<T | ''> {
  return {
    read: (raw) => (allowed.includes(raw as T) ? (raw as T) : ''),
    write: (value) => (value ? value : null),
  };
}

/** Calendar day `YYYY-MM-DD` (as emitted by `<input type="date">`); default `''`. */
export function urlDate(): UrlParamCodec<string> {
  return {
    read: (raw) => {
      const value = raw == null ? '' : String(raw);
      const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(value);
      if (!match) {
        return '';
      }
      const [year, month, day] = [Number(match[1]), Number(match[2]), Number(match[3])];
      const date = new Date(Date.UTC(year, month - 1, day));
      const real = date.getUTCFullYear() === year && date.getUTCMonth() === month - 1 && date.getUTCDate() === day;
      return real ? value : '';
    },
    write: (value) => (value ? value : null),
  };
}

/** A filter signal bound to its query param codec. */
export interface UrlFilter<T> {
  signal: WritableSignal<T>;
  codec: UrlParamCodec<T>;
}

/** Helper to declare a filter with type inference. */
export function urlFilter<T>(signal: WritableSignal<T>, codec: UrlParamCodec<T>): UrlFilter<T> {
  return { signal, codec };
}

/** Sort kept as one `column,asc|desc` string (server-side lists). */
export interface UrlSortParam {
  value: WritableSignal<string>;
  /** Sortable column keys; any other column in the URL is ignored (the API would answer 400). */
  columns: readonly string[];
}

/** Sort kept as separate column and direction signals (client-side lists). */
export interface UrlSortPair {
  column: WritableSignal<string>;
  direction: WritableSignal<'asc' | 'desc' | ''>;
  columns: readonly string[];
}

export interface ListUrlStateConfig {
  /** Filters by query param name. */
  // eslint-disable-next-line @typescript-eslint/no-explicit-any
  filters: Record<string, UrlFilter<any>>;
  /** 0-based current page. */
  page?: WritableSignal<number>;
  /** Page size, its allowed values and its default. */
  pageSize?: { signal: WritableSignal<number>; options: readonly number[]; default: number };
  sort?: UrlSortParam | UrlSortPair;
  /** URL writes are skipped while this returns false (detail/form sub-views). Default: always list. */
  isListView?: () => boolean;
}

/** Page sizes offered by `tp-data-table` by default. */
export const DEFAULT_PAGE_SIZES: readonly number[] = [5, 10, 20, 50];

/** Stable string form of a set of query params (values compared as strings). */
export function paramsKey(params: Params): string {
  return Object.keys(params)
    .filter((key) => params[key] != null)
    .sort((a, b) => a.localeCompare(b))
    .map((key) => `${key}=${String(params[key])}`)
    .join('&');
}

/**
 * Binds list state signals to the URL. Create it in a field initializer (it uses `inject`).
 *
 * Typical use in a list component:
 * - `ngOnInit`: when there is no sub-view param, `restoreInitial(params)` before the first load.
 * - list branch of the `queryParams` subscription: `if (restore(params)) reload()`.
 * - after every filter / page / size / sort change: `sync()`.
 * - in the load method: `markApplied()`; in the debounced auto-search: `if (filtersPending()) applyFilters()`.
 * - back to the list from a sub-view: navigate with `toParams()`.
 */
export class ListUrlState {
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);

  /** Params written by the last sync(), to recognise the echo of that navigation. */
  private lastSyncedKey: string | null = null;
  /** Filter values used by the last load. */
  private appliedFiltersKey: string;

  constructor(private readonly config: ListUrlStateConfig) {
    this.appliedFiltersKey = this.filtersKey();
  }

  /** Query params describing the current list state (defaults omitted). */
  toParams(): Params {
    const params: Params = this.filterParams();
    const page = this.config.page?.();
    if (page != null && page > 0) {
      params['page'] = String(page + 1);
    }
    const size = this.config.pageSize;
    if (size && size.signal() !== size.default) {
      params['size'] = String(size.signal());
    }
    const sort = this.sortValue();
    if (sort) {
      params['sort'] = sort;
    }
    return params;
  }

  /**
   * Applies the list state encoded in `params`; missing params mean the default.
   * Returns true when anything changed (the caller should reload).
   */
  apply(params: Params): boolean {
    let changed = false;
    for (const [key, filter] of Object.entries(this.config.filters)) {
      const value = filter.codec.read(params[key]);
      if (value !== filter.signal()) {
        filter.signal.set(value);
        changed = true;
      }
    }
    if (this.config.page) {
      const raw = Number(params['page']);
      const page = Number.isInteger(raw) && raw > 1 ? raw - 1 : 0;
      if (page !== this.config.page()) {
        this.config.page.set(page);
        changed = true;
      }
    }
    const size = this.config.pageSize;
    if (size) {
      const raw = Number(params['size']);
      const value = size.options.includes(raw) ? raw : size.default;
      if (value !== size.signal()) {
        size.signal.set(value);
        changed = true;
      }
    }
    if (this.config.sort) {
      const sort = this.validSort(params['sort']);
      if (sort !== this.sortValue()) {
        this.setSort(sort);
        changed = true;
      }
    }
    return changed || this.filtersPending();
  }

  /**
   * Initial deep link (call in ngOnInit when there is no sub-view param): applies the
   * state and, if the URL carried invalid or default values, rewrites it clean.
   */
  restoreInitial(params: Params): void {
    this.apply(params);
    if (paramsKey(params) !== paramsKey(this.toParams())) {
      this.sync();
    }
  }

  /**
   * Back/forward or a new deep link while on the list view. Ignores the echo of our own
   * sync() (re-applying it would revert what the user typed meanwhile).
   * Returns true when the state changed and the list must be reloaded.
   */
  restore(params: Params): boolean {
    if (paramsKey(params) === this.lastSyncedKey) {
      return false;
    }
    return this.apply(params);
  }

  /** Writes the list state to the URL without adding a history entry (list view only). */
  sync(): void {
    if (this.config.isListView && !this.config.isListView()) {
      return;
    }
    const queryParams = this.toParams();
    this.lastSyncedKey = paramsKey(queryParams);
    this.router.navigate([], { relativeTo: this.route, queryParams, replaceUrl: true });
  }

  /** Records the current filters as applied (call where the list is loaded with them). */
  markApplied(): void {
    this.appliedFiltersKey = this.filtersKey();
  }

  /** True when the filter signals differ from the filters of the last load. */
  filtersPending(): boolean {
    return this.filtersKey() !== this.appliedFiltersKey;
  }

  private filterParams(): Params {
    const params: Params = {};
    for (const [key, filter] of Object.entries(this.config.filters)) {
      const value = filter.codec.write(filter.signal());
      if (value !== null) {
        params[key] = value;
      }
    }
    return params;
  }

  private filtersKey(): string {
    return paramsKey(this.filterParams());
  }

  private sortValue(): string {
    const sort = this.config.sort;
    if (!sort) {
      return '';
    }
    if ('value' in sort) {
      return sort.value();
    }
    return sort.column() && sort.direction() ? `${sort.column()},${sort.direction()}` : '';
  }

  private setSort(value: string): void {
    const sort = this.config.sort;
    if (!sort) {
      return;
    }
    if ('value' in sort) {
      sort.value.set(value);
      return;
    }
    // `value` comes from validSort(): '' or `column,asc|desc`.
    const [column, direction] = value ? value.split(',') : ['', ''];
    sort.column.set(column);
    sort.direction.set(direction as 'asc' | 'desc' | '');
  }

  private validSort(raw: unknown): string {
    const [column, direction] = (raw == null ? '' : String(raw)).split(',');
    const sortable = this.config.sort?.columns.includes(column) ?? false;
    return sortable && (direction === 'asc' || direction === 'desc') ? `${column},${direction}` : '';
  }
}

/** Sortable column keys of a `tp-data-table` column definition. */
export function sortableColumns(columns: readonly { key: string; sortable?: boolean }[]): string[] {
  return columns.filter((c) => c.sortable).map((c) => c.key);
}
