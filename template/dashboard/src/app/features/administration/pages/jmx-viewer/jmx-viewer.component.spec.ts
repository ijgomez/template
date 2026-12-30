import { HttpErrorResponse } from '@angular/common/http';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideTranslateService } from '@ngx-translate/core';
import { Subject, of, throwError } from 'rxjs';
import { JmxViewerComponent } from './jmx-viewer.component';
import { JmxMBeanDetail } from '../../../../core/models/jmx-viewer.model';
import { JmxViewerService } from '../../../../core/services/jmx-viewer.service';
import { NotificationService } from '../../../../core/services/notification.service';

/** JMX viewer screen: refresh, progress and error handling (requirements 4.4, 5.6, 8.4). */
describe('JmxViewerComponent', () => {
  const detail = (value: number): JmxMBeanDetail => ({
    objectName: 'java.lang:type=Memory',
    className: 'MemoryImpl',
    description: null,
    attributes: [{ name: 'Count', type: 'int', readable: true, writable: false, value, masked: false, truncated: false, error: null }],
    operations: [],
  });
  let service: { findDomains: ReturnType<typeof vi.fn>; findMBeans: ReturnType<typeof vi.fn>; findMBean: ReturnType<typeof vi.fn> };
  let notifications: { showError: ReturnType<typeof vi.fn> };
  let fixture: ComponentFixture<JmxViewerComponent>;
  let el: HTMLElement;

  const flush = async () => {
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
  };
  const q = (id: string) => el.querySelector(`[data-testid="${id}"]`) as HTMLElement | null;

  async function create() {
    fixture = TestBed.createComponent(JmxViewerComponent);
    el = fixture.nativeElement;
    await flush();
  }
  async function selectMemory() {
    q('jmx-domain-java.lang')!.click();
    await flush();
    q('jmx-mbean-0')!.click();
    await flush();
  }

  beforeEach(() => {
    service = {
      findDomains: vi.fn().mockReturnValue(of([{ name: 'java.lang', mbeanCount: 1 }])),
      findMBeans: vi.fn().mockReturnValue(of([{ objectName: 'java.lang:type=Memory', domain: 'java.lang' }])),
      findMBean: vi.fn().mockReturnValue(of(detail(1))),
    };
    notifications = { showError: vi.fn() };
    TestBed.configureTestingModule({
      imports: [JmxViewerComponent],
      providers: [
        provideTranslateService({ lang: 'en', fallbackLang: 'en' }),
        { provide: JmxViewerService, useValue: service },
        { provide: NotificationService, useValue: notifications },
      ],
    });
  });

  it('shows the select hint until an MBean is selected, then its detail', async () => {
    await create();
    expect(q('jmx-select-hint')).not.toBeNull();
    await selectMemory();
    expect(service.findMBean).toHaveBeenCalledWith('java.lang:type=Memory');
    expect(q('jmx-detail-object-name')!.textContent).toBe('java.lang:type=Memory');
    expect(q('jmx-select-hint')).toBeNull();
  });

  it('refresh reloads the attributes of the selected MBean', async () => {
    await create();
    await selectMemory();
    service.findMBean.mockReturnValue(of(detail(2)));
    q('jmx-refresh')!.click();
    await flush();
    expect(service.findMBean).toHaveBeenCalledTimes(2);
    expect(q('jmx-attribute-Count')!.textContent).toContain('2');
  });

  it('refresh reloads the tree when nothing is selected', async () => {
    await create();
    q('jmx-refresh')!.click();
    await flush();
    expect(service.findDomains).toHaveBeenCalledTimes(2);
    expect(service.findMBean).not.toHaveBeenCalled();
  });

  it('shows progress and disables refresh while the detail loads', async () => {
    await create();
    expect(q('jmx-progress')).toBeNull();
    const pending = new Subject<JmxMBeanDetail>();
    service.findMBean.mockReturnValue(pending);
    await selectMemory();
    expect(q('jmx-progress')).not.toBeNull();
    expect((q('jmx-refresh') as HTMLButtonElement).disabled).toBe(true);
    pending.next(detail(3));
    pending.complete();
    await flush();
    expect(q('jmx-progress')).toBeNull();
    expect((q('jmx-refresh') as HTMLButtonElement).disabled).toBe(false);
  });

  it('shows an inline message when the MBean is gone (404) without notifying', async () => {
    await create();
    service.findMBean.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 404 })));
    await selectMemory();
    expect(q('jmx-error')!.textContent).toContain('jmxViewer.detail.notFound');
    expect(notifications.showError).not.toHaveBeenCalled();
  });

  it('notifies other errors through the notification service', async () => {
    await create();
    service.findMBean.mockReturnValue(
      throwError(() => new HttpErrorResponse({ status: 500, error: { message: 'Internal failure' } })),
    );
    await selectMemory();
    expect(notifications.showError).toHaveBeenCalledWith('notification.error', 'Internal failure');
    expect(q('jmx-error')).toBeNull();
  });

  it('notifies tree load errors', async () => {
    const pending = new Subject<never>();
    service.findDomains.mockReturnValue(pending);
    await create();
    pending.error(new HttpErrorResponse({ status: 503 }));
    await flush();
    expect(notifications.showError).toHaveBeenCalledWith('notification.error', undefined);
  });
});
