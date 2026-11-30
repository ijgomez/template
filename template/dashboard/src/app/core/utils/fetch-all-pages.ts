import { EMPTY, Observable } from 'rxjs';
import { expand, reduce } from 'rxjs/operators';
import { Page } from '../models/page.model';

/**
 * Page size used when fetching the full filtered list for exports.
 * Must not exceed the backend `max-page-size` (100), otherwise it is silently clamped.
 */
export const EXPORT_PAGE_SIZE = 100;

/**
 * Fetches every page of a paginated endpoint sequentially and returns all rows concatenated.
 * Used for exports so the result reflects all filtered rows regardless of the backend max page size.
 *
 * @param fetchPage function that requests one page (zero-indexed) of the given size
 * @param size      page size to request (defaults to {@link EXPORT_PAGE_SIZE})
 */
export function fetchAllPages<T>(
  fetchPage: (page: number, size: number) => Observable<Page<T>>,
  size: number = EXPORT_PAGE_SIZE,
): Observable<T[]> {
  return fetchPage(0, size).pipe(
    expand((current, index) => (index + 1 < current.page.totalPages ? fetchPage(index + 1, size) : EMPTY)),
    reduce((all, current) => all.concat(current.content), [] as T[]),
  );
}
