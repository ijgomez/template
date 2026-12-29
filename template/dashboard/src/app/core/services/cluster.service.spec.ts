import { TestBed } from '@angular/core/testing';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideHttpClient } from '@angular/common/http';

import { ClusterService } from './cluster.service';
import { ClusterNode, ClusterBlock, ClusterJob, ClusterTask } from '../models/cluster.model';
import { Page } from '../models/page.model';
import { environment } from '../../../environments/environment';

describe('ClusterService', () => {
  let service: ClusterService;
  let httpMock: HttpTestingController;

  const nodesUrl = `${environment.apiUrl}/administration/cluster/nodes`;
  const blocksUrl = `${environment.apiUrl}/administration/cluster/blocks`;
  const tasksUrl = `${environment.apiUrl}/administration/cluster/tasks`;

  const mockJob: ClusterJob = {
    clusterNodeId: 1,
    clusterTaskId: 10,
    priority: 1,
    enabled: true,
  };

  const mockTask: ClusterTask = {
    id: 10,
    name: 'TASK_A',
    description: 'A task',
    nodes: 2,
    minNodes: 1,
  };

  const mockNode: ClusterNode = {
    id: 1,
    hostname: 'node-1',
    ip: '10.0.0.1',
    status: 'ACTIVE',
    master: true,
    freeMemory: 500,
    totalMemory: 1000,
    usedMemory: 500,
    startedAt: '2026-01-01T00:00:00Z',
    lastModifiedAt: '2026-01-02T00:00:00Z',
  };

  const mockBlock: ClusterBlock = {
    id: 1,
    name: 'JOB_LOCK',
    startDate: '2026-01-01T00:00:00Z',
    avgTime: 10,
    minTime: 5,
    maxTime: 20,
    total: 100,
    createdAt: '2026-01-01T00:00:00Z',
    lastModifiedAt: '2026-01-02T00:00:00Z',
  };

  const mockBlockPage: Page<ClusterBlock> = {
    content: [mockBlock],
    page: { size: 20, number: 0, totalElements: 1, totalPages: 1 },
  };

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(ClusterService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('should be created', () => {
    expect(service).toBeTruthy();
  });

  describe('nodes', () => {
    it('findAllNodes should GET the nodes URL', () => {
      service.findAllNodes().subscribe((nodes) => {
        expect(nodes).toEqual([mockNode]);
      });

      const req = httpMock.expectOne(nodesUrl);
      expect(req.request.method).toBe('GET');
      req.flush([mockNode]);
    });

    it('findNodeById should GET a single node', () => {
      service.findNodeById(1).subscribe((node) => {
        expect(node).toEqual(mockNode);
      });

      const req = httpMock.expectOne(`${nodesUrl}/1`);
      expect(req.request.method).toBe('GET');
      req.flush(mockNode);
    });

    it('setMaster should PATCH the node with the master flag', () => {
      service.setMaster(1, true).subscribe((node) => {
        expect(node).toEqual(mockNode);
      });

      const req = httpMock.expectOne(`${nodesUrl}/1`);
      expect(req.request.method).toBe('PATCH');
      expect(req.request.body).toEqual({ master: true });
      req.flush(mockNode);
    });
  });

  describe('jobs', () => {
    it('findJobsByNode should GET the jobs of a node', () => {
      service.findJobsByNode(1).subscribe((jobs) => {
        expect(jobs).toEqual([mockJob]);
      });

      const req = httpMock.expectOne(`${nodesUrl}/1/jobs`);
      expect(req.request.method).toBe('GET');
      req.flush([mockJob]);
    });

    it('assignJob should POST the job to the node jobs URL', () => {
      service.assignJob(1, mockJob).subscribe((job) => {
        expect(job).toEqual(mockJob);
      });

      const req = httpMock.expectOne(`${nodesUrl}/1/jobs`);
      expect(req.request.method).toBe('POST');
      expect(req.request.body).toEqual(mockJob);
      req.flush(mockJob);
    });

    it('updateJob should PUT the job to the node job URL', () => {
      service.updateJob(1, 10, mockJob).subscribe((job) => {
        expect(job).toEqual(mockJob);
      });

      const req = httpMock.expectOne(`${nodesUrl}/1/jobs/10`);
      expect(req.request.method).toBe('PUT');
      expect(req.request.body).toEqual(mockJob);
      req.flush(mockJob);
    });

    it('deleteJob should DELETE the node job URL', () => {
      service.deleteJob(1, 10).subscribe((result) => {
        expect(result).toBeNull();
      });

      const req = httpMock.expectOne(`${nodesUrl}/1/jobs/10`);
      expect(req.request.method).toBe('DELETE');
      req.flush(null);
    });
  });

  describe('tasks', () => {
    it('findAllTasks should GET the tasks catalogue URL', () => {
      service.findAllTasks().subscribe((tasks) => {
        expect(tasks).toEqual([mockTask]);
      });

      const req = httpMock.expectOne(tasksUrl);
      expect(req.request.method).toBe('GET');
      expect(req.request.url).toBe(`${environment.apiUrl}/administration/cluster/tasks`);
      req.flush([mockTask]);
    });
  });

  describe('blocks', () => {
    it('findBlocksByCriteria should GET with pagination only when criteria is empty', () => {
      service.findBlocksByCriteria({}, 0, 20).subscribe((page) => {
        expect(page).toEqual(mockBlockPage);
      });

      const req = httpMock.expectOne((r) => r.url === blocksUrl);
      expect(req.request.method).toBe('GET');
      expect(req.request.params.get('page')).toBe('0');
      expect(req.request.params.get('size')).toBe('20');
      expect(req.request.params.get('name')).toBeNull();
      req.flush(mockBlockPage);
    });

    it('findBlocksByCriteria should include sort and name filter when provided', () => {
      service.findBlocksByCriteria({ name: 'JOB' }, 1, 10, 'name,asc').subscribe();

      const req = httpMock.expectOne((r) => r.url === blocksUrl);
      expect(req.request.params.get('page')).toBe('1');
      expect(req.request.params.get('size')).toBe('10');
      expect(req.request.params.get('sort')).toBe('name,asc');
      expect(req.request.params.get('name')).toBe('JOB');
      req.flush(mockBlockPage);
    });


    it('countBlocksByCriteria should GET the count endpoint with name filter', () => {
      service.countBlocksByCriteria({ name: 'JOB' }).subscribe((count) => {
        expect(count).toBe(5);
      });

      const req = httpMock.expectOne((r) => r.url === `${blocksUrl}/count`);
      expect(req.request.method).toBe('GET');
      expect(req.request.params.get('name')).toBe('JOB');
      req.flush(5);
    });

    it('findBlockById should GET a single block', () => {
      service.findBlockById(1).subscribe((block) => {
        expect(block).toEqual(mockBlock);
      });

      const req = httpMock.expectOne(`${blocksUrl}/1`);
      expect(req.request.method).toBe('GET');
      req.flush(mockBlock);
    });
  });

  describe('exportNodesCsv', () => {
    it('should GET the nodes export endpoint with the filters, sort, language and time zone', () => {
      let result: Blob | undefined;

      service
        .exportNodesCsv({ hostname: ' alp ', status: 'ACTIVE', master: 'true' }, 'hostname,desc', { lang: 'en', timeZone: 'UTC' })
        .subscribe((blob) => {
          result = blob;
        });

      const req = httpMock.expectOne((r) => r.url === `${nodesUrl}/export`);
      expect(req.request.method).toBe('GET');
      expect(req.request.responseType).toBe('blob');
      expect(req.request.params.get('hostname')).toBe('alp');
      expect(req.request.params.get('status')).toBe('ACTIVE');
      expect(req.request.params.get('master')).toBe('true');
      expect(req.request.params.get('sort')).toBe('hostname,desc');
      expect(req.request.params.get('lang')).toBe('en');
      expect(req.request.params.get('timeZone')).toBe('UTC');
      req.flush(new Blob(['x']));
      expect(result).toBeInstanceOf(Blob);
    });
  });
});
