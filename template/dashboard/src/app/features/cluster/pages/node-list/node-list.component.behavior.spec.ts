import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { provideTranslateService } from '@ngx-translate/core';
import { Observable, of, throwError } from 'rxjs';

import { NodeListComponent } from './node-list.component';
import { ClusterNode } from '../../../../core/models/cluster.model';
import { ClusterService } from '../../../../core/services/cluster.service';
import { AuthService } from '../../../../core/services/auth.service';
import { NotificationService } from '../../../../core/services/notification.service';
import { CsvExportService } from '../../../../core/services/csv-export.service';
import { DateService } from '../../../../core/services/date.service';

/** Builds a ClusterNode with sensible defaults. */
function buildNode(overrides: Partial<ClusterNode> = {}): ClusterNode {
  return {
    id: 1,
    hostname: 'node-01',
    ip: '10.0.0.1',
    status: 'ACTIVE',
    master: true,
    freeMemory: 500,
    totalMemory: 1_073_741_824,
    usedMemory: 536_870_912,
    startedAt: '2026-01-01T00:00:00Z',
    lastModifiedAt: '2026-01-02T00:00:00Z',
    ...overrides,
  };
}

/** Returns the hostnames of the given nodes, in order. */
function hostnames(list: ClusterNode[]): string[] {
  return list.map((n) => n.hostname);
}
/** Adds the extended-info fields (processors, file system, JVM and environment) to a node. */
function withExtendedInfo(n: ClusterNode): ClusterNode {
  return {
    ...n,
    processors: 8,
    fsTotalSpace: 500_000_000_000,
    fsFreeSpace: 200_000_000_000,
    fsUsableSpace: 150_000_000_000,
    jvmProperties: { 'java.version': '21' },
    environmentProperties: { PATH: '/usr/bin' },
  };
}
/**
 * Behavior tests for NodeListComponent covering the filters, pagination,
 * sorting, master designation flow, CSV export and the rendered toolbar,
 * dialog and form views. Services are stubbed; the real template is rendered.
 */
describe('NodeListComponent (behavior)', () => {
  let fixture: ComponentFixture<NodeListComponent>;
  let component: NodeListComponent;
  let canWrite: boolean;
  let nodes: ClusterNode[];

  const clusterService = {
    findNodeById: vi.fn().mockReturnValue(throwError(() => new Error('not stubbed'))),
    findAllNodes: (): Observable<ClusterNode[]> => of(nodes),
    exportNodesCsv: (..._a: unknown[]): Observable<Blob> => of(new Blob(['x'])),
    setMaster: (..._a: unknown[]): Observable<unknown> => of(void 0),
    // Needed by the node-jobs component rendered inside the node form.
    findAllTasks: (..._a: unknown[]): Observable<unknown> => of([]),
    findJobsByNode: (..._a: unknown[]): Observable<unknown> => of([]),
  };
  const notificationService = {
    showProgress: (..._a: unknown[]) => 'ntf-1',
    updateToSuccess: (..._a: unknown[]) => undefined,
    updateToError: (..._a: unknown[]) => undefined,
    dismiss: (..._a: unknown[]) => undefined,
    showError: (..._a: unknown[]) => 'e',
  };
  const authService = { hasAction: () => canWrite };
  const csvExportService = { exportOptions: (..._a: unknown[]) => ({ lang: 'en', timeZone: 'UTC' }), download: (..._a: unknown[]) => undefined };
  const dateService = { toLocalString: (v: string) => `local:${v}`, toLocal: (v: string) => `local:${v}` };

  const el = (): HTMLElement => fixture.nativeElement as HTMLElement;
  const byTestId = (id: string): HTMLElement | null => el().querySelector(`[data-testid="${id}"]`);

  const render = async (): Promise<void> => {
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
  };

  const create = async (): Promise<void> => {
    fixture = TestBed.createComponent(NodeListComponent);
    component = fixture.componentInstance;
    await render();
  };

  beforeEach(async () => {
    canWrite = true;
    nodes = [
      buildNode({ id: 1, hostname: 'alpha', status: 'ACTIVE', master: true }),
      buildNode({ id: 2, hostname: 'bravo', status: 'ACTIVE', master: false }),
      buildNode({ id: 3, hostname: 'charlie', status: 'INACTIVE', master: false, totalMemory: 0, usedMemory: 0 }),
    ];

    await TestBed.configureTestingModule({
      imports: [NodeListComponent],
      providers: [
        provideRouter([]),
        provideTranslateService({ lang: 'en', fallbackLang: 'en' }),
        { provide: ClusterService, useValue: clusterService },
        { provide: NotificationService, useValue: notificationService },
        { provide: AuthService, useValue: authService },
        { provide: CsvExportService, useValue: csvExportService },
        { provide: DateService, useValue: dateService },
      ],
    }).compileComponents();

    vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
  });

  afterEach(() => {
    vi.restoreAllMocks();
  });

  describe('loading', () => {
    it('should stop loading and notify an error when the backend fails', async () => {
      vi.spyOn(clusterService, 'findAllNodes').mockReturnValue(throwError(() => new Error('boom')));
      const updateToError = vi.spyOn(notificationService, 'updateToError');

      await create();

      expect(component.isLoading()).toBe(false);
      expect(component.allNodes()).toEqual([]);
      expect(updateToError).toHaveBeenCalledWith('ntf-1', 'notification.error');
    });
  });

  describe('rendered list', () => {
    it('should render the filters, the toolbar and the table', async () => {
      await create();

      expect(byTestId('nodes-filter-form')).toBeTruthy();
      expect(byTestId('filter-hostname')).toBeTruthy();
      expect(byTestId('filter-status')).toBeTruthy();
      expect(byTestId('filter-master')).toBeTruthy();
      expect(byTestId('btn-export')).toBeTruthy();
      expect(byTestId('cluster-nodes-table')).toBeTruthy();
    });

    it('should render the master badge, the placeholder dash and the memory columns', async () => {
      await create();

      const text = el().textContent ?? '';
      expect(text).toContain('cluster.nodes.fields.master');
      expect(text).toContain('alpha');
      expect(text).toContain('0.50\u00a0GB');
      expect(text).toContain('1.00\u00a0GB');
      expect(text).toContain('50.0%');
      expect(text).toContain('0.0%');
    });

    it('should show the write actions only with CLUSTER_NODE_WRITE', async () => {
      await create();
      expect(byTestId('btn-edit')).toBeTruthy();
      expect(byTestId('btn-set-master')).toBeTruthy();
    });

    it('should hide the write actions without CLUSTER_NODE_WRITE', async () => {
      canWrite = false;
      await create();

      expect(byTestId('btn-edit')).toBeNull();
      expect(byTestId('btn-set-master')).toBeNull();
    });

    it('should disable set-master for the master node and for inactive nodes', async () => {
      await create();
      const button = byTestId('btn-set-master') as HTMLButtonElement;
      expect(button.disabled).toBe(true);

      component.selectRow(nodes[0]);
      await render();
      expect(button.disabled).toBe(true);

      component.selectRow(nodes[2]);
      await render();
      expect(button.disabled).toBe(true);

      component.selectRow(nodes[1]);
      await render();
      expect(button.disabled).toBe(false);
    });
  });

  describe('extended info fields (with and without)', () => {
    const rowsText = (): string[] =>
      Array.from(el().querySelectorAll('tbody tr')).map((tr) =>
        (tr.textContent ?? '').replace(/\s+/g, ' ').trim(),
      );

    it('should render identical rows, CSV export and filters with and without the new fields, with no console errors', async () => {
      const consoleError = vi.spyOn(console, 'error').mockImplementation(() => undefined);
      const exportSpy = vi.spyOn(clusterService, 'exportNodesCsv');
      await create();
      const rowsWithout = rowsText();
      component.exportCsv();

      component.allNodes.set(
        nodes.map(withExtendedInfo),
      );
      await render();
      const rowsWith = rowsText();
      component.exportCsv();

      expect(rowsWithout.length).toBe(3);
      expect(rowsWith).toEqual(rowsWithout);
      expect(exportSpy.mock.calls[1]).toEqual(exportSpy.mock.calls[0]);

      component.filterHostname.set('bra');
      await render();
      expect(hostnames(component.filteredNodes())).toEqual(['bravo']);
      expect(consoleError).not.toHaveBeenCalled();
    });
  });

  describe('filters', () => {
    beforeEach(async () => {
      await create();
    });

    it('should filter by hostname typed in the input', async () => {
      const input = byTestId('filter-hostname') as HTMLInputElement;

      input.value = 'BRA';
      input.dispatchEvent(new Event('input'));
      await render();

      expect(hostnames(component.filteredNodes())).toEqual(['bravo']);
    });

    it('should filter by master flag', () => {
      component.filterMaster.set('true');
      expect(hostnames(component.filteredNodes())).toEqual(['alpha']);

      component.filterMaster.set('false');
      expect(hostnames(component.filteredNodes())).toEqual(['bravo', 'charlie']);
    });

    it('should update the status and master signals from the selects', async () => {
      const status = byTestId('filter-status') as HTMLSelectElement;
      const master = byTestId('filter-master') as HTMLSelectElement;

      status.value = 'INACTIVE';
      status.dispatchEvent(new Event('change'));
      master.value = 'false';
      master.dispatchEvent(new Event('change'));

      expect(component.filterStatus()).toBe('INACTIVE');
      expect(component.filterMaster()).toBe('false');
    });

    it('applyFilters should reset the page and the selection', () => {
      component.currentPage.set(2);
      component.selectRow(nodes[0]);

      component.applyFilters();

      expect(component.currentPage()).toBe(0);
      expect(component.selectedRow()).toBeNull();
    });

    it('applyFilters should reload the nodes even when no filter is set', () => {
      const spy = vi.spyOn(clusterService, 'findAllNodes');
      expect(component.filterHostname()).toBe('');
      expect(component.filterStatus()).toBe('');
      expect(component.filterMaster()).toBe('');
      (byTestId('btn-filter-search') as HTMLButtonElement).click();
      expect(spy).toHaveBeenCalledTimes(1);
      expect(component.filteredNodes()).toHaveLength(nodes.length);
      spy.mockRestore();
    });

    it('should apply the filters on submit', () => {
      component.currentPage.set(2);

      (byTestId('nodes-filter-form') as HTMLFormElement).dispatchEvent(new Event('submit'));

      expect(component.currentPage()).toBe(0);
    });

    it('clearFilters should reset every filter', () => {
      component.filterHostname.set('a');
      component.filterStatus.set('ACTIVE');
      component.filterMaster.set('true');

      byTestId('btn-filter-clear')!.click();

      expect(component.filterHostname()).toBe('');
      expect(component.filterStatus()).toBe('');
      expect(component.filterMaster()).toBe('');
    });
  });

  describe('pagination and sorting', () => {
    beforeEach(async () => {
      await create();
    });

    it('should expose the pagination helpers', () => {
      expect(component.totalElements()).toBe(3);
      expect(component.totalPages()).toBe(1);
      expect(component.showingFrom()).toBe(1);
      expect(component.showingTo()).toBe(3);
    });

    it('should report zero for showingFrom with no results', () => {
      component.filterHostname.set('zzz');

      expect(component.showingFrom()).toBe(0);
      expect(component.totalPages()).toBe(1);
    });

    it('changePageSize should paginate the rows', () => {
      component.changePageSize(2);

      expect(component.pageSize()).toBe(2);
      expect(component.totalPages()).toBe(2);
      expect(component.paginatedNodes()).toHaveLength(2);
    });

    it('goToPage should move to a valid page and ignore invalid ones', () => {
      component.changePageSize(2);

      component.goToPage(1);
      expect(component.currentPage()).toBe(1);
      expect(component.paginatedNodes()).toHaveLength(1);

      component.goToPage(5);
      component.goToPage(-1);
      expect(component.currentPage()).toBe(1);
    });

    it('onSort should sort ascending and descending and reset the page', () => {
      component.currentPage.set(1);

      component.onSort({ column: 'hostname', direction: 'desc' });
      expect(hostnames(component.filteredNodes())).toEqual(['charlie', 'bravo', 'alpha']);
      expect(component.currentPage()).toBe(0);

      component.onSort({ column: 'hostname', direction: 'asc' });
      expect(hostnames(component.filteredNodes())).toEqual(['alpha', 'bravo', 'charlie']);
    });

    describe('memory columns', () => {
      const GB = 1_073_741_824;

      beforeEach(() => {
        // alpha: used 3, total 4, free 25% | bravo: used 1, total 8, free 87.5% | charlie: used 2, total 2, free 0%
        component.allNodes.set([
          buildNode({ id: 1, hostname: 'alpha', usedMemory: 3 * GB, totalMemory: 4 * GB }),
          buildNode({ id: 2, hostname: 'bravo', usedMemory: 1 * GB, totalMemory: 8 * GB }),
          buildNode({ id: 3, hostname: 'charlie', usedMemory: 2 * GB, totalMemory: 2 * GB }),
        ]);
      });

      it.each([
        ['usedMemoryGb', 'asc', ['bravo', 'charlie', 'alpha']],
        ['usedMemoryGb', 'desc', ['alpha', 'charlie', 'bravo']],
        ['totalMemoryGb', 'asc', ['charlie', 'alpha', 'bravo']],
        ['totalMemoryGb', 'desc', ['bravo', 'alpha', 'charlie']],
        ['freeMemoryPercent', 'asc', ['charlie', 'alpha', 'bravo']],
        ['freeMemoryPercent', 'desc', ['bravo', 'alpha', 'charlie']],
      ])('onSort by %s %s should order numerically', (column, direction, expected) => {
        component.onSort({ column, direction } as Parameters<typeof component.onSort>[0]);

        expect(hostnames(component.filteredNodes())).toEqual(expected);
      });

      it('should sort a node with zero total memory as 0% free', () => {
        component.allNodes.update((list) => [
          ...list,
          buildNode({ id: 4, hostname: 'delta', usedMemory: 0, totalMemory: 0 }),
        ]);

        component.onSort({ column: 'freeMemoryPercent', direction: 'asc' });

        // delta and charlie are both 0% free; alpha (25%) and bravo (87.5%) follow.
        expect(hostnames(component.filteredNodes()).slice(2)).toEqual(['alpha', 'bravo']);
      });
    });

    it('onSort without direction should keep the original order', () => {
      component.onSort({ column: 'hostname', direction: '' });

      expect(hostnames(component.filteredNodes())).toEqual(['alpha', 'bravo', 'charlie']);
    });
  });

  describe('selection and navigation', () => {
    beforeEach(async () => {
      await create();
    });

    it('selectRow should select and toggle off the same row', () => {
      component.selectRow(nodes[0]);
      expect(component.selectedRow()).toEqual(nodes[0]);

      component.selectRow(nodes[0]);
      expect(component.selectedRow()).toBeNull();
    });

    it('viewSelected and editSelected should open the form for the selected node', () => {
      component.selectRow(nodes[1]);
      component.viewSelected();
      expect(component.viewMode()).toBe('form');
      expect(component.selectedNode()).toEqual(nodes[1]);

      component.backToList();
      // backToList keeps the row selected, so editing reuses the same selection.
      component.editSelected();
      expect(component.viewMode()).toBe('form');
    });

    it('viewSelected should do nothing without a selection', () => {
      component.viewSelected();

      expect(component.viewMode()).toBe('list');
    });

    it('should render the node form and go back to the list', async () => {
      component.openForm(nodes[0]);
      await render();

      expect(el().querySelector('app-node-form')).toBeTruthy();
      expect(byTestId('cluster-nodes-table')).toBeNull();

      component.backToList();
      await render();

      expect(byTestId('cluster-nodes-table')).toBeTruthy();
    });
  });

  describe('restoring the view from the URL', () => {
    it('should open the form when the node is loaded', async () => {
      // Use the real router so the URL actually changes.
      vi.restoreAllMocks();
      await TestBed.inject(Router).navigate([], { queryParams: { view: 'form', id: 2 } });

      await create();

      expect(component.viewMode()).toBe('form');
      expect(component.selectedNode()?.id).toBe(2);
    });

    it('should fall back to the list URL when the node does not exist', async () => {
      vi.restoreAllMocks();
      await TestBed.inject(Router).navigate([], { queryParams: { view: 'form', id: 99 } });
      const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);

      await create();

      expect(component.viewMode()).toBe('list');
      expect(navigate).toHaveBeenCalledWith([], expect.objectContaining({ queryParams: {} }));
    });
  });

  describe('master designation', () => {
    beforeEach(async () => {
      await create();
    });

    it('designateMasterSelected should open the confirmation for a non-master node', async () => {
      component.selectRow(nodes[1]);
      await render();

      byTestId('btn-set-master')!.click();
      await render();

      expect(component.showConfirmDialog()).toBe(true);
      expect(component.confirmNodeHostname()).toBe('bravo');
      expect(byTestId('cluster-nodes-confirm-dialog')).toBeTruthy();
    });

    it('designateMasterSelected should ignore the current master and empty selections', () => {
      component.designateMasterSelected();
      component.selectRow(nodes[0]);
      component.designateMasterSelected();

      expect(component.showConfirmDialog()).toBe(false);
    });

    it('should close the dialog from the cancel and close buttons', async () => {
      component.confirmSetMaster(nodes[1]);
      await render();
      byTestId('cluster-nodes-confirm-cancel')!.click();
      await render();
      expect(byTestId('cluster-nodes-confirm-dialog')).toBeNull();
      expect(component.confirmNodeId()).toBeNull();

      component.confirmSetMaster(nodes[1]);
      await render();
      byTestId('cluster-nodes-confirm-close')!.click();
      await render();
      expect(component.showConfirmDialog()).toBe(false);
    });

    it('should set the master and reload on confirm', async () => {
      const setMaster = vi.spyOn(clusterService, 'setMaster');
      const success = vi.spyOn(notificationService, 'updateToSuccess');
      const reload = vi.spyOn(clusterService, 'findAllNodes');
      component.selectRow(nodes[1]);
      component.confirmSetMaster(nodes[1]);
      await render();

      byTestId('cluster-nodes-confirm-ok')!.click();
      await render();

      expect(setMaster).toHaveBeenCalledWith(2, true);
      expect(success).toHaveBeenCalledWith('ntf-1', 'notification.save.success');
      expect(reload).toHaveBeenCalledTimes(1);
      expect(component.selectedRow()).toBeNull();
      expect(component.showConfirmDialog()).toBe(false);
    });

    it('should notify an error and keep the list when set-master fails', async () => {
      vi.spyOn(clusterService, 'setMaster').mockReturnValue(throwError(() => new Error('boom')));
      const updateToError = vi.spyOn(notificationService, 'updateToError');
      component.confirmSetMaster(nodes[1]);

      component.executeSetMaster();

      expect(updateToError).toHaveBeenCalledWith('ntf-1', 'notification.save.error');
      expect(component.confirmNodeId()).toBeNull();
    });

    it('executeSetMaster should do nothing without a pending node', () => {
      const setMaster = vi.spyOn(clusterService, 'setMaster');

      component.executeSetMaster();

      expect(setMaster).not.toHaveBeenCalled();
    });
  });

  describe('exportCsv', () => {
    beforeEach(async () => {
      await create();
    });

    it('should request the server-generated CSV with the filters, sort, language and time zone', () => {
      const spy = vi.spyOn(clusterService, 'exportNodesCsv');
      const download = vi.spyOn(csvExportService, 'download');
      component.filterHostname.set('alp');
      component.filterMaster.set('true');

      byTestId('btn-export')!.click();

      expect(spy).toHaveBeenCalledTimes(1);
      expect(spy).toHaveBeenCalledWith(
        { hostname: 'alp', status: '', master: 'true' },
        undefined,
        { lang: 'en', timeZone: 'UTC' },
      );
      expect(download).toHaveBeenCalledWith(expect.any(Blob), 'cluster-nodes');
    });

    it('should not export when there is nothing to export', () => {
      const spy = vi.spyOn(clusterService, 'exportNodesCsv');
      component.filterHostname.set('zzz');
      component.exportCsv();
      expect(spy).not.toHaveBeenCalled();
    });
  });
});
