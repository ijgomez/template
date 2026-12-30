import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { JmxDomain, JmxMBeanDetail, JmxMBeanSummary } from '../models/jmx-viewer.model';

/**
 * Client for the read-only JMX viewer API: domains, MBeans and MBean detail.
 */
@Injectable({ providedIn: 'root' })
export class JmxViewerService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = `${environment.apiUrl}/administration/jmx`;

  /** Retrieves the JMX domains with their MBean count, ordered by name. */
  findDomains(): Observable<JmxDomain[]> {
    return this.http.get<JmxDomain[]>(`${this.baseUrl}/domains`);
  }

  /** Retrieves MBeans, optionally filtered by domain and/or search text. */
  findMBeans(domain?: string, search?: string): Observable<JmxMBeanSummary[]> {
    let params = new HttpParams();
    if (domain) {
      params = params.set('domain', domain);
    }
    if (search) {
      params = params.set('search', search);
    }
    return this.http.get<JmxMBeanSummary[]>(`${this.baseUrl}/mbeans`, { params });
  }

  /** Retrieves the detail of one MBean by its exact ObjectName. */
  findMBean(name: string): Observable<JmxMBeanDetail> {
    const params = new HttpParams().set('name', name);
    return this.http.get<JmxMBeanDetail>(`${this.baseUrl}/mbean`, { params });
  }
}
