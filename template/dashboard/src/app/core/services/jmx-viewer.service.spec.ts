import { TestBed } from '@angular/core/testing';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideHttpClient } from '@angular/common/http';
import { JmxViewerService } from './jmx-viewer.service';
import { environment } from '../../../environments/environment';

describe('JmxViewerService', () => {
  let service: JmxViewerService;
  let httpMock: HttpTestingController;
  const baseUrl = `${environment.apiUrl}/administration/jmx`;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(JmxViewerService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('should GET /domains', () => {
    const domains = [{ name: 'java.lang', mbeanCount: 22 }];
    service.findDomains().subscribe((r) => expect(r).toEqual(domains));
    const req = httpMock.expectOne(`${baseUrl}/domains`);
    expect(req.request.method).toBe('GET');
    req.flush(domains);
  });

  it('should GET /mbeans without params when none are given', () => {
    service.findMBeans().subscribe();
    const req = httpMock.expectOne((r) => r.url === `${baseUrl}/mbeans`);
    expect(req.request.params.keys()).toEqual([]);
    req.flush([]);
  });

  it('should GET /mbeans with domain and search', () => {
    service.findMBeans('java.lang', 'mem').subscribe();
    const req = httpMock.expectOne((r) => r.url === `${baseUrl}/mbeans`);
    expect(req.request.params.get('domain')).toBe('java.lang');
    expect(req.request.params.get('search')).toBe('mem');
    req.flush([]);
  });

  it('should send only domain when search is not given', () => {
    service.findMBeans('java.lang').subscribe();
    const req = httpMock.expectOne((r) => r.url === `${baseUrl}/mbeans`);
    expect(req.request.method).toBe('GET');
    expect(req.request.params.get('domain')).toBe('java.lang');
    expect(req.request.params.has('search')).toBe(false);
    req.flush([]);
  });

  it('should send only search when domain is not given', () => {
    service.findMBeans(undefined, 'mem').subscribe();
    const req = httpMock.expectOne((r) => r.url === `${baseUrl}/mbeans`);
    expect(req.request.params.has('domain')).toBe(false);
    expect(req.request.params.get('search')).toBe('mem');
    req.flush([]);
  });

  it('should omit empty domain and search params', () => {
    service.findMBeans('', '').subscribe();
    const req = httpMock.expectOne((r) => r.url === `${baseUrl}/mbeans`);
    expect(req.request.params.keys()).toEqual([]);
    req.flush([]);
  });

  it('should keep special characters of an ObjectName in the name param', () => {
    const name = 'Catalina:type=ThreadPool,name="http-nio-8080"';
    service.findMBean(name).subscribe();
    const req = httpMock.expectOne((r) => r.url === `${baseUrl}/mbean`);
    expect(req.request.params.get('name')).toBe(name);
    expect(req.request.urlWithParams).toContain('name=');
    req.flush({ objectName: name, className: 'x', description: null, attributes: [], operations: [] });
  });

  it('should propagate HTTP errors from findMBean', () => {
    let status: number | undefined;
    service.findMBean('x:type=Gone').subscribe({ error: (e) => (status = e.status) });
    const req = httpMock.expectOne((r) => r.url === `${baseUrl}/mbean`);
    req.flush({ message: 'not found' }, { status: 404, statusText: 'Not Found' });
    expect(status).toBe(404);
  });

  it('should GET /mbean with the encoded name param', () => {
    const name = 'java.lang:type=Memory';
    service.findMBean(name).subscribe();
    const req = httpMock.expectOne((r) => r.url === `${baseUrl}/mbean`);
    expect(req.request.method).toBe('GET');
    expect(req.request.params.get('name')).toBe(name);
    req.flush({ objectName: name, className: 'x', description: null, attributes: [], operations: [] });
  });
});
