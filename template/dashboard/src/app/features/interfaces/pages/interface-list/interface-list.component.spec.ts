import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { provideTranslateService } from '@ngx-translate/core';
import { Observable, of, throwError } from 'rxjs';

import { InterfaceListComponent } from './interface-list.component';
import { InterfaceService } from '../../../../core/services/interface.service';
import { AuthService } from '../../../../core/services/auth.service';
import { NotificationService } from '../../../../core/services/notification.service';
import { CsvExportService } from '../../../../core/services/csv-export.service';
import { DateService } from '../../../../core/services/date.service';

/**
 * Unit tests for InterfaceListComponent focused on component logic (initial
 * view state, data load on init and filter reset) with all services stubbed.
 * The template is replaced by an empty one to avoid rendering the full view.
 */
describe('InterfaceListComponent', () => {
  let component: InterfaceListComponent;

  const interfaceService = {
    findAllConfigurations: (..._a: unknown[]): Observable<unknown> => of([]),
    findLogsByCriteria: (..._a: unknown[]): Observable<unknown> => of({ content: [], page: { totalElements: 0 } }),
    exportLogsCsv: (..._a: unknown[]): Observable<unknown> => of(new Blob(['x'])),
  };
  const notificationService = {
    showProgress: (..._a: unknown[]) => 'ntf-1',
    updateToSuccess: (..._a: unknown[]) => undefined,
    updateToError: (..._a: unknown[]) => undefined,
    dismiss: (..._a: unknown[]) => undefined,
    showError: (..._a: unknown[]) => 'e',
  };
  const csvExportService = { exportOptions: (..._a: unknown[]) => ({ lang: 'en', timeZone: 'UTC' }), download: (..._a: unknown[]) => undefined };
  const dateService = { toLocalString: (v: string) => `local:${v}` };
  const authService = {};

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [InterfaceListComponent],
      providers: [
        provideRouter([]),
        provideTranslateService({ lang: 'en', fallbackLang: 'en' }),
        { provide: InterfaceService, useValue: interfaceService },
        { provide: NotificationService, useValue: notificationService },
        { provide: DateService, useValue: dateService },
        { provide: CsvExportService, useValue: csvExportService },
        { provide: AuthService, useValue: authService },
      ],
    })
      .overrideComponent(InterfaceListComponent, { set: { template: '' } })
      .compileComponents();

    const fixture = TestBed.createComponent(InterfaceListComponent);
    component = fixture.componentInstance;
  });

  it('should create', () => {
    expect(component).toBeTruthy();
  });

  describe('ngOnInit', () => {
    it('should load without throwing, clear loading and start in list view', () => {
      // Act
      component.ngOnInit();

      // Assert
      expect(component.isLoading()).toBe(false);
      expect(component.viewMode()).toBe('list');
    });
  });

  describe('clearFilters', () => {
    it('should reset all filter signals and the current page', () => {
      // Arrange
      component.filterDateFrom.set('2026-01-01');
      component.filterDateTo.set('2026-01-31');
      component.filterOperationType.set('POST');
      component.filterInterfaceName.set('FTP');
      component.filterStatus.set('ERROR');
      component.currentPage.set(2);

      // Act
      component.clearFilters();

      // Assert
      expect(component.filterDateFrom()).toBe('');
      expect(component.filterDateTo()).toBe('');
      expect(component.filterOperationType()).toBe('');
      expect(component.filterInterfaceName()).toBe('');
      expect(component.filterStatus()).toBe('');
      expect(component.currentPage()).toBe(0);
    });
  });

  describe('applyFilters with invalid date range', () => {
    it('should not reload when dateFrom is after dateTo', () => {
      // Arrange
      component.filterDateFrom.set('2026-02-01');
      component.filterDateTo.set('2026-01-01');
      component.currentPage.set(3);

      // Act
      component.applyFilters();

      // Assert
      expect(component.hasInvalidDateRange()).toBe(true);
      expect(component.currentPage()).toBe(3);
    });
  });

  describe('deep linking (URL sub-view state)', () => {
    const log = { id: 7, interfaceName: 'Gateway', status: 'SUCCESS' } as unknown as Parameters<InterfaceListComponent['viewDetail']>[0];

    it('viewDetail should switch to detail mode and sync the URL with view=detail and the log id', () => {
      const spy = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
      component.viewDetail(log);
      expect(component.viewMode()).toBe('detail');
      expect(spy).toHaveBeenCalledWith([], expect.objectContaining({ queryParams: { view: 'detail', id: 7 } }));
    });

    it('backToList should clear the sub-view query params', () => {
      const spy = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
      component.backToList();
      expect(component.viewMode()).toBe('list');
      expect(spy).toHaveBeenCalledWith([], expect.objectContaining({ queryParams: {} }));
    });
  });

  describe('loadLogs', () => {
    const logPage = {
      content: [
        { id: 1, timestamp: '2026-01-01T10:00:00Z', operationType: 'GET', interfaceName: 'Gateway', status: 'SUCCESS' },
        { id: 2, timestamp: '2026-01-02T10:00:00Z', operationType: 'POST', interfaceName: 'Billing', status: 'ERROR' },
      ],
      page: { totalElements: 25 },
    };

    afterEach(() => {
      vi.restoreAllMocks();
    });

    it('should store the page content and totals and dismiss the progress', () => {
      vi.spyOn(interfaceService, 'findLogsByCriteria').mockReturnValue(of(logPage));
      const dismiss = vi.spyOn(notificationService, 'dismiss');

      component.loadLogs();

      expect(component.logs()).toHaveLength(2);
      expect(component.totalElements()).toBe(25);
      expect(component.totalPages()).toBe(3);
      expect(component.isLoading()).toBe(false);
      expect(dismiss).toHaveBeenCalledWith('ntf-1');
    });

    it('should notify an error and stop loading when the backend fails', () => {
      vi.spyOn(interfaceService, 'findLogsByCriteria').mockReturnValue(throwError(() => new Error('boom')));
      const updateToError = vi.spyOn(notificationService, 'updateToError');

      component.loadLogs();

      expect(component.isLoading()).toBe(false);
      expect(updateToError).toHaveBeenCalledWith('ntf-1', 'notification.error');
    });

    it('should send only the active filters as criteria', () => {
      const spy = vi.spyOn(interfaceService, 'findLogsByCriteria').mockReturnValue(of(logPage));
      component.filterOperationType.set('POST');
      component.filterInterfaceName.set('Billing');
      component.filterStatus.set('ERROR');
      component.filterDateFrom.set('2026-01-01');
      component.filterDateTo.set('2026-01-31');

      component.loadLogs();

      expect(spy.mock.calls[0][0]).toEqual({
        dateFrom: '2026-01-01',
        dateTo: '2026-01-31',
        operationType: 'POST',
        interfaceName: 'Billing',
        status: 'ERROR',
      });
    });

    it('should show the pagination helpers for the loaded page', () => {
      vi.spyOn(interfaceService, 'findLogsByCriteria').mockReturnValue(of(logPage));
      component.loadLogs();
      component.currentPage.set(1);

      expect(component.showingFrom()).toBe(11);
      expect(component.showingTo()).toBe(20);
    });

    it('should report zero for showingFrom when there are no results', () => {
      expect(component.showingFrom()).toBe(0);
      expect(component.showingTo()).toBe(0);
    });
  });

  describe('applyFilters with a valid range', () => {
    afterEach(() => {
      vi.restoreAllMocks();
    });

    it('should reset the page and reload', () => {
      const spy = vi.spyOn(interfaceService, 'findLogsByCriteria');
      component.currentPage.set(3);

      component.applyFilters();

      expect(component.currentPage()).toBe(0);
      expect(spy).toHaveBeenCalledTimes(1);
    });

    it('should not call the backend when the range is invalid', () => {
      const spy = vi.spyOn(interfaceService, 'findLogsByCriteria');
      component.filterDateFrom.set('2026-02-01');
      component.filterDateTo.set('2026-01-01');

      component.applyFilters();

      expect(spy).not.toHaveBeenCalled();
      expect(component.isFilterDisabled()).toBe(true);
    });
  });

  describe('pagination and sorting', () => {
    afterEach(() => {
      vi.restoreAllMocks();
    });

    it('goToPage should load a valid page', () => {
      const spy = vi.spyOn(interfaceService, 'findLogsByCriteria');
      component.totalElements.set(30);

      component.goToPage(2);

      expect(component.currentPage()).toBe(2);
      expect(spy).toHaveBeenCalledTimes(1);
    });

    it('goToPage should ignore out-of-range pages', () => {
      const spy = vi.spyOn(interfaceService, 'findLogsByCriteria');
      component.totalElements.set(30);

      component.goToPage(-1);
      component.goToPage(3);

      expect(component.currentPage()).toBe(0);
      expect(spy).not.toHaveBeenCalled();
    });

    it('changePageSize should convert the size, reset the page and reload', () => {
      const spy = vi.spyOn(interfaceService, 'findLogsByCriteria');
      component.currentPage.set(2);

      component.changePageSize('50');

      expect(component.pageSize()).toBe(50);
      expect(component.currentPage()).toBe(0);
      expect(spy).toHaveBeenCalledTimes(1);
    });

    it('onSort should build the sort param and reload from page 0', () => {
      const spy = vi.spyOn(interfaceService, 'findLogsByCriteria');
      component.currentPage.set(2);

      component.onSort({ column: 'status', direction: 'desc' });

      expect(component.sortParam()).toBe('status,desc');
      expect(component.currentPage()).toBe(0);
      expect(spy).toHaveBeenCalledTimes(1);
    });

    it('onSort should clear the sort param when direction is empty', () => {
      component.sortParam.set('status,desc');

      component.onSort({ column: 'status', direction: '' });

      expect(component.sortParam()).toBe('');
    });
  });

  describe('selectRow', () => {
    const log = { id: 3, interfaceName: 'Gateway' } as unknown as Parameters<InterfaceListComponent['selectRow']>[0];

    it('should select a row and toggle it off when selected again', () => {
      component.selectRow(log);
      expect(component.selectedLog()).toEqual(log);

      component.selectRow(log);
      expect(component.selectedLog()).toBeNull();
    });
  });

  describe('restoring the view from the URL', () => {
    afterEach(() => {
      vi.restoreAllMocks();
    });

    it('should open the detail when the log is in the loaded page', async () => {
      vi.spyOn(interfaceService, 'findLogsByCriteria').mockReturnValue(
        of({ content: [{ id: 7, interfaceName: 'Gateway', status: 'SUCCESS' }], page: { totalElements: 1 } }),
      );
      await TestBed.inject(Router).navigate([], { queryParams: { view: 'detail', id: 7 } });

      component.ngOnInit();

      expect(component.viewMode()).toBe('detail');
      expect(component.selectedLog()?.id).toBe(7);
    });

    it('should fall back to the list URL when the log is not in the loaded page', async () => {
      await TestBed.inject(Router).navigate([], { queryParams: { view: 'detail', id: 99 } });
      const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);

      component.ngOnInit();

      expect(component.viewMode()).toBe('list');
      expect(navigate).toHaveBeenCalledWith([], expect.objectContaining({ queryParams: {} }));
    });
  });

  describe('exportCsv', () => {
    afterEach(() => {
      vi.restoreAllMocks();
    });

    it('should download the server-generated CSV and notify success', () => {
      component.totalElements.set(2);
      const exportSpy = vi.spyOn(interfaceService, 'exportLogsCsv');
      const download = vi.spyOn(csvExportService, 'download');
      const success = vi.spyOn(notificationService, 'updateToSuccess');

      component.exportCsv();

      expect(exportSpy).toHaveBeenCalledWith({}, '', { lang: 'en', timeZone: 'UTC' });
      expect(download).toHaveBeenCalledWith(expect.any(Blob), 'interfaces_monitor');
      expect(success).toHaveBeenCalledWith('ntf-1', 'notification.export.success');
    });

    it('should notify an error when there is nothing to export', () => {
      component.totalElements.set(0);
      const exportSpy = vi.spyOn(interfaceService, 'exportLogsCsv');
      const showError = vi.spyOn(notificationService, 'showError');

      component.exportCsv();

      expect(exportSpy).not.toHaveBeenCalled();
      expect(showError).toHaveBeenCalledWith('notification.export.empty');
    });

    it('should notify an error when the backend fails', () => {
      component.totalElements.set(2);
      vi.spyOn(interfaceService, 'exportLogsCsv').mockReturnValue(throwError(() => new Error('boom')));
      const updateToError = vi.spyOn(notificationService, 'updateToError');

      component.exportCsv();

      expect(updateToError).toHaveBeenCalledWith('ntf-1', 'notification.export.error');
    });
  });

  describe('list state in the URL', () => {
    it('should restore filters, page size and sort from the URL on init', async () => {
      await TestBed.inject(Router).navigate([], {
        queryParams: { dateFrom: '2026-03-01', operationType: 'POST', status: 'ERROR', interfaceName: 'crm', size: '20', sort: 'status,asc' },
      });
      component.ngOnInit();
      expect(component.filterDateFrom()).toBe('2026-03-01');
      expect(component.filterOperationType()).toBe('POST');
      expect(component.filterStatus()).toBe('ERROR');
      expect(component.filterInterfaceName()).toBe('crm');
      expect(component.pageSize()).toBe(20);
      expect(component.sortColumn()).toBe('status');
    });

    it('should drop an inverted date range coming from the URL', async () => {
      await TestBed.inject(Router).navigate([], { queryParams: { dateFrom: '2026-03-02', dateTo: '2026-03-01' } });
      component.ngOnInit();
      expect(component.filterDateFrom()).toBe('');
      expect(component.filterDateTo()).toBe('');
    });

    it('should write the filters to the URL without adding history', () => {
      const spy = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
      component.filterStatus.set('SUCCESS');
      component.applyFilters();
      expect(spy).toHaveBeenLastCalledWith([], expect.objectContaining({
        queryParams: { status: 'SUCCESS' },
        replaceUrl: true,
      }));
    });
  });});
