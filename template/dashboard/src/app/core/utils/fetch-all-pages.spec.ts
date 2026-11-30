import { of } from 'rxjs';
import { Page } from '../models/page.model';
import { EXPORT_PAGE_SIZE, fetchAllPages } from './fetch-all-pages';

describe('fetchAllPages', () => {
  const makePage = (content: number[], number: number, totalPages: number): Page<number> => ({
    content,
    page: { size: 2, number, totalElements: 5, totalPages },
  });

  it('should request a single page when totalPages is 1', () => {
    const fetchPage = vi.fn(() => of(makePage([1, 2], 0, 1)));
    let result: number[] = [];

    fetchAllPages(fetchPage).subscribe((rows) => (result = rows));

    expect(result).toEqual([1, 2]);
    expect(fetchPage).toHaveBeenCalledTimes(1);
    expect(fetchPage).toHaveBeenCalledWith(0, EXPORT_PAGE_SIZE);
  });

  it('should request every page sequentially and concatenate the content in order', () => {
    const pages = [makePage([1, 2], 0, 3), makePage([3, 4], 1, 3), makePage([5], 2, 3)];
    const fetchPage = vi.fn((page: number) => of(pages[page]));
    let result: number[] = [];

    fetchAllPages(fetchPage, 2).subscribe((rows) => (result = rows));

    expect(result).toEqual([1, 2, 3, 4, 5]);
    expect(fetchPage.mock.calls.map((c) => c[0])).toEqual([0, 1, 2]);
  });

  it('should return an empty array when there are no rows', () => {
    const fetchPage = vi.fn(() => of(makePage([], 0, 0)));
    let result: number[] | undefined;

    fetchAllPages(fetchPage).subscribe((rows) => (result = rows));

    expect(result).toEqual([]);
  });
});
