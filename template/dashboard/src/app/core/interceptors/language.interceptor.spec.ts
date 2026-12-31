import { TestBed } from '@angular/core/testing';
import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { environment } from '../../../environments/environment';
import { I18nService } from '../services/i18n.service';
import { languageInterceptor } from './language.interceptor';

describe('languageInterceptor', () => {
  let http: HttpClient;
  let httpMock: HttpTestingController;
  const i18nMock = { getCurrentLanguage: vi.fn() };

  beforeEach(() => {
    i18nMock.getCurrentLanguage.mockReturnValue('es');
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([languageInterceptor])),
        provideHttpClientTesting(),
        { provide: I18nService, useValue: i18nMock },
      ],
    });
    http = TestBed.inject(HttpClient);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => httpMock.verify());

  it('should send the selected language as Accept-Language on API requests', () => {
    http.get(`${environment.apiUrl}/audit`).subscribe();

    const req = httpMock.expectOne(`${environment.apiUrl}/audit`);
    expect(req.request.headers.get('Accept-Language')).toBe('es');
    req.flush({});
  });

  it('should not add the header to requests outside the API', () => {
    http.get('./assets/i18n/es.json').subscribe();

    const req = httpMock.expectOne('./assets/i18n/es.json');
    expect(req.request.headers.has('Accept-Language')).toBe(false);
    req.flush({});
  });

  it('should keep an Accept-Language header set by the caller', () => {
    http.get(`${environment.apiUrl}/audit`, { headers: { 'Accept-Language': 'en' } }).subscribe();

    const req = httpMock.expectOne(`${environment.apiUrl}/audit`);
    expect(req.request.headers.get('Accept-Language')).toBe('en');
    req.flush({});
  });
});
