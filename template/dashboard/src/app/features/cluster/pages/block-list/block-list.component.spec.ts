import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { provideTranslateService } from '@ngx-translate/core';
import { of, throwError } from 'rxjs';

import { BlockListComponent } from './block-list.component';
import { ClusterService } from '../../../../core/services/cluster.service';
import { NotificationService } from '../../../../core/services/notification.service';
import { CsvExportService } from '../../../../core/services/csv-export.service';
import { DateService } from '../../../../core/services/date.service';
import { ClusterBlock } from '../../../../core/models/cluster.model';

function block(id: number, overrides: Partial<ClusterBlock> = {}): ClusterBlock {
  return {
    id,
    name: `block-${id}`,
    startDate: '2026-01-01T10:00:00Z',
    avgTime: 10,
    minTime: 5,
    maxTime: 20,
    total: 3,
    createdAt: '2026-01-01T10:00:00Z',
    lastModifiedAt: '2026-01-01T10:00:00Z',
    ...overrides,
  };
}

/** Unit tests for the cluster blocks list (filters, pagination, sort, URL state, CSV export). */
describe('BlockListComponent', () => {
  let fixture: ComponentFixture<BlockListComponent>;
  let component: BlockListComponent;
  let clusterService: {
    findBlocksByCriteria: ReturnType<typeof vi.fn>;
    exportBlocksCsv: ReturnType<typeof vi.fn>;
  };
  let notification: {
    showProgress: ReturnType<typeof vi.fn>;
    dismiss: ReturnType<typeof vi.fn>;
    updateToError: ReturnType<typeof vi.fn>;
    updateToSuccess: ReturnType<typeof vi.fn>;
    showError: ReturnType<typeof vi.fn>;
  };
  let csvExport: { exportOptions: ReturnType<typeof vi.fn>; download: ReturnType<typeof vi.fn> };

  const page = { content: [block(1), block(2)], page: { totalElements: 25 } };

  beforeEach(async () => {
    clusterService = {
      findBlocksByCriteria: vi.fn().mockReturnValue(of(page)),
      exportBlocksCsv: vi.fn().mockReturnValue(of(new Blob(['x']))),
    };
    notification = {
      showProgress: vi.fn().mockReturnValue('ntf-1'),
      dismiss: vi.fn(),
      updateToError: vi.fn(),
      updateToSuccess: vi.fn(),
      showError: vi.fn(),
    };
    csvExport = { exportOptions: vi.fn().mockReturnValue({ lang: 'es', timeZone: 'Europe/Madrid' }), download: vi.fn() };

    await TestBed.configureTestingModule({
      imports: [BlockListComponent],
      providers: [
        provideRouter([]),
        provideTranslateService({ lang: 'en', fallbackLang: 'en' }),
        { provide: ClusterService, useValue: clusterService },
        { provide: NotificationService, useValue: notification },
        { provide: CsvExportService, useValue: csvExport },
        { provide: DateService, useValue: { toLocalString: (v: string) => `local:${v}` } },
      ],
    })
      .overrideComponent(BlockListComponent, { set: { template: '' } })
      .compileComponents();

    fixture = TestBed.createComponent(BlockListComponent);
    component = fixture.componentInstance;
    fixture.detectChanges(); // ngOnInit -> loadBlocks + queryParams subscription
  });

  it('should load the first page on init', () => {
    expect(clusterService.findBlocksByCriteria).toHaveBeenCalledWith({}, 0, 10, '');
    expect(component.blocks().length).toBe(2);
    expect(component.totalElements()).toBe(25);
    expect(component.totalPages()).toBe(3);
    expect(component.showingFrom()).toBe(1);
    expect(component.showingTo()).toBe(10);
    expect(notification.dismiss).toHaveBeenCalledWith('ntf-1');
  });

  it('should report a load error', () => {
    clusterService.findBlocksByCriteria.mockReturnValue(throwError(() => new Error('boom')));
    component.loadBlocks();
    expect(component.isLoading()).toBe(false);
    expect(notification.updateToError).toHaveBeenCalledWith('ntf-1', 'notification.error');
  });

  describe('filters, sort and pagination', () => {
    it('applyFilters should search by name from page 0', () => {
      component.currentPage.set(2);
      component.filterName.set('heart');
      component.applyFilters();
      expect(component.currentPage()).toBe(0);
      expect(clusterService.findBlocksByCriteria).toHaveBeenLastCalledWith({ name: 'heart' }, 0, 10, '');
    });

    it('clearFilters should reset the filter and reload', () => {
      component.filterName.set('heart');
      component.clearFilters();
      expect(component.filterName()).toBe('');
      expect(clusterService.findBlocksByCriteria).toHaveBeenLastCalledWith({}, 0, 10, '');
    });

    it('onSort should send the sort and go back to page 0', () => {
      component.currentPage.set(1);
      component.onSort({ column: 'total', direction: 'desc' });
      expect(component.sortParam()).toBe('total,desc');
      expect(component.currentPage()).toBe(0);
      component.onSort({ column: 'total', direction: '' });
      expect(component.sortParam()).toBe('');
    });

    it('goToPage should ignore pages out of range', () => {
      component.goToPage(1);
      expect(component.currentPage()).toBe(1);
      component.goToPage(9);
      expect(component.currentPage()).toBe(1);
    });

    it('changePageSize should reload from page 0', () => {
      component.currentPage.set(2);
      component.changePageSize(20);
      expect(component.pageSize()).toBe(20);
      expect(clusterService.findBlocksByCriteria).toHaveBeenLastCalledWith({}, 0, 20, '');
    });
  });

  describe('list state in the URL', () => {
    it('should write filter, page and sort to the URL without adding history', () => {
      const spy = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
      component.filterName.set('heart');
      component.applyFilters();
      component.onSort({ column: 'name', direction: 'asc' });
      component.goToPage(1);
      expect(spy).toHaveBeenLastCalledWith([], expect.objectContaining({
        queryParams: { name: 'heart', page: '2', sort: 'name,asc' },
        replaceUrl: true,
      }));
    });

    it('should restore the list state on back/forward with one reload', async () => {
      clusterService.findBlocksByCriteria.mockClear();
      await TestBed.inject(Router).navigate([], { queryParams: { name: 'nodes', size: '50', sort: 'avgTime,desc' } });
      expect(component.filterName()).toBe('nodes');
      expect(component.pageSize()).toBe(50);
      expect(component.sortColumn()).toBe('avgTime');
      expect(component.sortDirection()).toBe('desc');
      expect(clusterService.findBlocksByCriteria).toHaveBeenCalledTimes(1);
      expect(clusterService.findBlocksByCriteria).toHaveBeenCalledWith({ name: 'nodes' }, 0, 50, 'avgTime,desc');
    });

    it('should ignore an unknown sort column from the URL', async () => {
      await TestBed.inject(Router).navigate([], { queryParams: { sort: 'secret,asc' } });
      expect(component.sortParam()).toBe('');
    });
  });

  describe('exportCsv', () => {
    it('should request the server-generated CSV with the filters, sort, language and time zone, and download it', () => {
      component.exportCsv();
      expect(clusterService.exportBlocksCsv).toHaveBeenCalledWith({}, '', { lang: 'es', timeZone: 'Europe/Madrid' });
      expect(csvExport.download).toHaveBeenCalledWith(expect.any(Blob), 'cluster_blocks');
      expect(notification.updateToSuccess).toHaveBeenCalledWith('ntf-1', 'notification.export.success');
    });

    it('should report when there is nothing to export', () => {
      component.totalElements.set(0);
      component.exportCsv();
      expect(clusterService.exportBlocksCsv).not.toHaveBeenCalled();
      expect(notification.showError).toHaveBeenCalledWith('notification.export.empty');
    });

    it('should report an export error', () => {
      clusterService.exportBlocksCsv.mockReturnValue(throwError(() => new Error('boom')));
      component.exportCsv();
      expect(notification.updateToError).toHaveBeenCalledWith('ntf-1', 'notification.export.error');
      expect(csvExport.download).not.toHaveBeenCalled();
    });
  });
});
