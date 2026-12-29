import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { provideTranslateService } from '@ngx-translate/core';
import { of } from 'rxjs';

import { NodeListComponent } from './node-list.component';
import { ClusterNode } from '../../../../core/models/cluster.model';
import { ClusterService } from '../../../../core/services/cluster.service';
import { AuthService } from '../../../../core/services/auth.service';
import { NotificationService } from '../../../../core/services/notification.service';
import { CsvExportService } from '../../../../core/services/csv-export.service';

/** Builds a ClusterNode with sensible defaults. */
function buildNode(overrides: Partial<ClusterNode> = {}): ClusterNode {
  return {
    id: 1,
    hostname: 'node-01',
    ip: '10.0.0.1',
    status: 'ACTIVE',
    master: true,
    freeMemory: 500,
    totalMemory: 1000,
    usedMemory: 500,
    startedAt: '2026-01-01T00:00:00Z',
    lastModifiedAt: '2026-01-02T00:00:00Z',
    ...overrides,
  };
}

describe('NodeListComponent', () => {
  let component: NodeListComponent;
  let fixture: ComponentFixture<NodeListComponent>;

  /** Loads the given nodes into the component and renders the list. */
  function setup(nodes: ClusterNode[] = [buildNode()]) {
    const clusterService = {
      findAllNodes: vi.fn().mockReturnValue(of(nodes)),
      setMaster: vi.fn().mockReturnValue(of(void 0)),
    };
    const notificationService = {
      showProgress: vi.fn().mockReturnValue('ntf-1'),
      updateToSuccess: vi.fn(),
      updateToError: vi.fn(),
      dismiss: vi.fn(),
      showError: vi.fn(),
    };
    const authService = { hasAction: vi.fn().mockReturnValue(true) };
    const csvExportService = { exportOptions: vi.fn().mockReturnValue({ lang: 'en', timeZone: 'UTC' }), download: vi.fn() };

    TestBed.configureTestingModule({
      imports: [NodeListComponent],
      providers: [
        provideRouter([]),
        provideTranslateService({ lang: 'en', fallbackLang: 'en' }),
        { provide: ClusterService, useValue: clusterService },
        { provide: NotificationService, useValue: notificationService },
        { provide: AuthService, useValue: authService },
        { provide: CsvExportService, useValue: csvExportService },
      ],
    });

    fixture = TestBed.createComponent(NodeListComponent);
    component = fixture.componentInstance;
    fixture.detectChanges(); // ngOnInit -> loadNodes
  }

  it('should create and load the nodes', () => {
    setup([buildNode(), buildNode({ id: 2, hostname: 'node-02', status: 'INACTIVE', master: false })]);
    expect(component).toBeTruthy();
    expect(component.allNodes().length).toBe(2);
  });

  it('should filter nodes by status', () => {
    setup([
      buildNode({ id: 1, status: 'ACTIVE' }),
      buildNode({ id: 2, hostname: 'node-02', status: 'INACTIVE', master: false }),
    ]);

    component.filterStatus.set('INACTIVE');
    const filtered = component.filteredNodes();
    expect(filtered.length).toBe(1);
    expect(filtered[0].status).toBe('INACTIVE');
  });

  describe('status badge (accessibility: not color-only)', () => {
    it('should render a success icon for an ACTIVE node', () => {
      setup([buildNode({ status: 'ACTIVE' })]);
      const icon = fixture.nativeElement.querySelector('.badge .bi.bi-check-circle-fill');
      expect(icon).toBeTruthy();
      // The icon is decorative; the text already conveys the status.
      expect(icon.getAttribute('aria-hidden')).toBe('true');
    });

    it('should render an error icon for an INACTIVE node', () => {
      setup([buildNode({ status: 'INACTIVE', master: false })]);
      const icon = fixture.nativeElement.querySelector('.badge .bi.bi-x-circle-fill');
      expect(icon).toBeTruthy();
    });
  });

  describe('extended info fields (processors, fs*, jvm/env properties)', () => {
    const extendedFields: Partial<ClusterNode> = {
      processors: 8,
      fsTotalSpace: 500_000_000_000,
      fsFreeSpace: 200_000_000_000,
      fsUsableSpace: 150_000_000_000,
      jvmProperties: { 'java.version': '21' },
      environmentProperties: { PATH: '/usr/bin' },
    };

    const rowsText = (): string[] =>
      Array.from(fixture.nativeElement.querySelectorAll('tbody tr')).map((tr) =>
        ((tr as HTMLElement).textContent ?? '').replace(/\s+/g, ' ').trim(),
      );

    it('should render identical rows with and without the new fields and log no console errors', () => {
      const consoleError = vi.spyOn(console, 'error').mockImplementation(() => undefined);
      const base = [buildNode({ id: 1 }), buildNode({ id: 2, hostname: 'node-02', master: false })];
      setup(base);
      const rowsWithout = rowsText();

      component.allNodes.set(base.map((n) => ({ ...n, ...extendedFields })));
      fixture.detectChanges();
      const rowsWith = rowsText();

      // Null values must also render the same rows.
      component.allNodes.set(
        base.map((n) => ({
          ...n,
          processors: null,
          fsTotalSpace: null,
          fsFreeSpace: null,
          fsUsableSpace: null,
          jvmProperties: null,
          environmentProperties: null,
        })),
      );
      fixture.detectChanges();
      const rowsNull = rowsText();

      expect(rowsWithout.length).toBe(2);
      expect(rowsWith).toEqual(rowsWithout);
      expect(rowsNull).toEqual(rowsWithout);
      expect(consoleError).not.toHaveBeenCalled();
      consoleError.mockRestore();
    });
  });

  describe('deep linking (URL sub-view state)', () => {
    it('openForm should switch to form mode and sync the URL with view=form and the node id', () => {
      setup([buildNode({ id: 5 })]);
      const spy = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
      component.openForm(buildNode({ id: 5 }));
      expect(component.viewMode()).toBe('form');
      expect(spy).toHaveBeenCalledWith([], expect.objectContaining({ queryParams: { view: 'form', id: 5 } }));
    });

    it('backToList should clear the sub-view query params', () => {
      setup();
      const spy = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
      component.backToList();
      expect(component.viewMode()).toBe('list');
      expect(spy).toHaveBeenCalledWith([], expect.objectContaining({ queryParams: {} }));
    });
  });

  describe('list state in the URL', () => {
    it('should restore the filters and sort, but not the page, on back/forward', async () => {
      setup([buildNode(), buildNode({ id: 2, hostname: 'node-02', status: 'INACTIVE', master: false })]);
      await TestBed.inject(Router).navigate([], { queryParams: { hostname: 'node', status: 'INACTIVE', master: 'maybe', sort: 'hostname,desc', page: '3' } });
      expect(component.filterHostname()).toBe('node');
      expect(component.filterStatus()).toBe('INACTIVE');
      expect(component.filterMaster()).toBe('');
      expect(component.sortColumn()).toBe('hostname');
      expect(component.sortDirection()).toBe('desc');
      expect(component.currentPage()).toBe(0);
      expect(component.filteredNodes().map((n) => n.id)).toEqual([2]);
    });

    it('should write the sort and filters to the URL without adding history', () => {
      setup();
      const spy = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
      component.filterMaster.set('true');
      component.onSort({ column: 'ip', direction: 'asc' });
      expect(spy).toHaveBeenLastCalledWith([], expect.objectContaining({
        queryParams: { master: 'true', sort: 'ip,asc' },
        replaceUrl: true,
      }));
    });
  });});
