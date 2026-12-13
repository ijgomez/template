import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { vi } from 'vitest';

import {
  ListUrlState,
  paramsKey,
  sortableColumns,
  urlBoolean,
  urlDate,
  urlFilter,
  urlOneOf,
  urlPositiveInt,
  urlText,
} from './list-url-state';

describe('list-url-state codecs', () => {
  it('urlText reads strings and omits the empty default', () => {
    expect(urlText().read('ab')).toBe('ab');
    expect(urlText().read(undefined)).toBe('');
    expect(urlText().write('')).toBeNull();
    expect(urlText().write('ab')).toBe('ab');
  });

  it('urlPositiveInt accepts positive integers only', () => {
    const codec = urlPositiveInt();
    expect(codec.read('3')).toBe(3);
    expect(codec.read('0')).toBeNull();
    expect(codec.read('-2')).toBeNull();
    expect(codec.read('1.5')).toBeNull();
    expect(codec.read('abc')).toBeNull();
    expect(codec.read(undefined)).toBeNull();
    expect(codec.write(null)).toBeNull();
    expect(codec.write(7)).toBe('7');
  });

  it('urlBoolean accepts true/false only', () => {
    const codec = urlBoolean();
    expect(codec.read('true')).toBe(true);
    expect(codec.read('false')).toBe(false);
    expect(codec.read('yes')).toBeNull();
    expect(codec.write(false)).toBe('false');
    expect(codec.write(null)).toBeNull();
  });

  it('urlOneOf accepts the allowed values only', () => {
    const codec = urlOneOf(['READ', 'WRITE'] as const);
    expect(codec.read('READ')).toBe('READ');
    expect(codec.read('DROP')).toBe('');
    expect(codec.write('')).toBeNull();
  });

  it('urlDate accepts real YYYY-MM-DD days only', () => {
    const codec = urlDate();
    expect(codec.read('2026-02-28')).toBe('2026-02-28');
    expect(codec.read('2026-02-30')).toBe('');
    expect(codec.read('28/02/2026')).toBe('');
    expect(codec.read(undefined)).toBe('');
  });

  it('paramsKey is independent of key order and skips null values', () => {
    expect(paramsKey({ b: 2, a: '1', c: null })).toBe(paramsKey({ a: 1, b: '2' }));
  });

  it('sortableColumns keeps the sortable keys', () => {
    expect(sortableColumns([{ key: 'a', sortable: true }, { key: 'b' }])).toEqual(['a']);
  });
});

describe('ListUrlState', () => {
  const name = signal('');
  const locked = signal<boolean | null>(null);
  const page = signal(0);
  const size = signal(10);
  const sort = signal('');
  const listView = signal(true);
  let state: ListUrlState;
  let router: Router;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideRouter([])] });
    router = TestBed.inject(Router);
    name.set('');
    locked.set(null);
    page.set(0);
    size.set(10);
    sort.set('');
    listView.set(true);
    state = TestBed.runInInjectionContext(() => new ListUrlState({
      filters: { name: urlFilter(name, urlText()), locked: urlFilter(locked, urlBoolean()) },
      page,
      pageSize: { signal: size, options: [5, 10, 20], default: 10 },
      sort: { value: sort, columns: ['name'] },
      isListView: () => listView(),
    }));
  });

  it('toParams omits defaults and writes page 1-based', () => {
    expect(state.toParams()).toEqual({});
    name.set('ab');
    locked.set(false);
    page.set(2);
    size.set(20);
    sort.set('name,desc');
    expect(state.toParams()).toEqual({ name: 'ab', locked: 'false', page: '3', size: '20', sort: 'name,desc' });
  });

  it('apply sets every signal and reports the change', () => {
    const changed = state.apply({ name: 'x', locked: 'true', page: '2', size: '5', sort: 'name,asc' });
    expect(changed).toBe(true);
    expect([name(), locked(), page(), size(), sort()]).toEqual(['x', true, 1, 5, 'name,asc']);
  });

  it('apply falls back to defaults for invalid values', () => {
    name.set('x');
    state.apply({ page: '-1', size: '7', sort: 'password,asc', locked: 'maybe' });
    expect([name(), locked(), page(), size(), sort()]).toEqual(['', null, 0, 10, '']);
  });

  it('apply reports no change when the URL matches the state', () => {
    state.apply({ name: 'x' });
    state.markApplied();
    expect(state.apply({ name: 'x' })).toBe(false);
  });

  it('sync replaces the URL with the list state', () => {
    const spy = vi.spyOn(router, 'navigate').mockResolvedValue(true);
    name.set('ab');
    state.sync();
    expect(spy).toHaveBeenCalledWith([], expect.objectContaining({ queryParams: { name: 'ab' }, replaceUrl: true }));
  });

  it('sync does nothing outside the list view', () => {
    const spy = vi.spyOn(router, 'navigate').mockResolvedValue(true);
    listView.set(false);
    state.sync();
    expect(spy).not.toHaveBeenCalled();
  });

  it('restore ignores the echo of its own sync', () => {
    vi.spyOn(router, 'navigate').mockResolvedValue(true);
    name.set('a');
    state.markApplied();
    state.sync();
    name.set('ab'); // the user keeps typing
    expect(state.restore({ name: 'a' })).toBe(false);
    expect(name()).toBe('ab');
  });

  it('restoreInitial rewrites a URL with invalid values and keeps the valid ones', () => {
    const spy = vi.spyOn(router, 'navigate').mockResolvedValue(true);
    state.restoreInitial({ name: 'x', size: '7' });
    expect(spy).toHaveBeenCalledWith([], expect.objectContaining({ queryParams: { name: 'x' }, replaceUrl: true }));
  });

  it('restoreInitial leaves a clean URL alone', () => {
    const spy = vi.spyOn(router, 'navigate').mockResolvedValue(true);
    state.restoreInitial({ name: 'x', page: '2' });
    expect(spy).not.toHaveBeenCalled();
  });

  it('filtersPending tracks filters changed since the last load', () => {
    expect(state.filtersPending()).toBe(false);
    name.set('a');
    expect(state.filtersPending()).toBe(true);
    state.markApplied();
    expect(state.filtersPending()).toBe(false);
  });

  it('supports separate column / direction sort signals', () => {
    const column = signal('');
    const direction = signal<'asc' | 'desc' | ''>('');
    const pair = TestBed.runInInjectionContext(() => new ListUrlState({
      filters: {},
      sort: { column, direction, columns: ['hostname'] },
    }));
    pair.apply({ sort: 'hostname,desc' });
    expect([column(), direction()]).toEqual(['hostname', 'desc']);
    expect(pair.toParams()).toEqual({ sort: 'hostname,desc' });
  });
});
