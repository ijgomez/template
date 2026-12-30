import { TestBed, ComponentFixture } from '@angular/core/testing';
import { provideTranslateService } from '@ngx-translate/core';
import { Subject, of } from 'rxjs';
import { JmxTreeComponent, JMX_SEARCH_DEBOUNCE_MS } from './jmx-tree.component';
import { JmxViewerService } from '../../../../../../core/services/jmx-viewer.service';
import { JmxDomain, JmxMBeanSummary } from '../../../../../../core/models/jmx-viewer.model';

/** Tree of the JMX viewer: load, expansion, search, empty result and keyboard (requirements 3.5, 3.6, 8.2, 8.3). */
describe('JmxTreeComponent', () => {
  const domains: JmxDomain[] = [
    { name: 'java.lang', mbeanCount: 2 },
    { name: 'jdk.management', mbeanCount: 1 },
  ];
  const javaLang: JmxMBeanSummary[] = [
    { objectName: 'java.lang:type=Memory', domain: 'java.lang' },
    { objectName: 'java.lang:type=Threading', domain: 'java.lang' },
  ];
  let service: { findDomains: ReturnType<typeof vi.fn>; findMBeans: ReturnType<typeof vi.fn> };
  let fixture: ComponentFixture<JmxTreeComponent>;
  let el: HTMLElement;

  const items = () => Array.from(el.querySelectorAll<HTMLElement>('[role="treeitem"]'));
  const flush = async () => {
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
  };
  const sleep = (ms: number) => new Promise<void>((resolve) => setTimeout(resolve, ms));

  async function create() {
    fixture = TestBed.createComponent(JmxTreeComponent);
    el = fixture.nativeElement;
    await flush();
  }

  beforeEach(() => {
    service = {
      findDomains: vi.fn().mockReturnValue(of(domains)),
      findMBeans: vi.fn((domain?: string, search?: string) =>
        of(search ? javaLang.filter((m) => m.objectName.includes(search)) : domain === 'java.lang' ? javaLang : []),
      ),
    };
    TestBed.configureTestingModule({
      imports: [JmxTreeComponent],
      providers: [provideTranslateService({ lang: 'en', fallbackLang: 'en' }), { provide: JmxViewerService, useValue: service }],
    });
  });

  it('loads the domains on open and shows their MBean count', async () => {
    await create();
    expect(service.findDomains).toHaveBeenCalledTimes(1);
    expect(el.querySelector('[role="tree"]')).not.toBeNull();
    expect(items().map((i) => i.textContent!.replace(/\s+/g, ' ').trim())).toEqual(['▸ java.lang 2', '▸ jdk.management 1']);
    expect(service.findMBeans).not.toHaveBeenCalled();
  });

  it('requests the MBeans of a domain when it is expanded and selects one', async () => {
    await create();
    const selected: string[] = [];
    fixture.componentInstance.mbeanSelected.subscribe((n) => selected.push(n));
    el.querySelector<HTMLElement>('[data-testid="jmx-domain-java.lang"]')!.click();
    await flush();
    expect(service.findMBeans).toHaveBeenCalledWith('java.lang');
    expect(el.querySelector('[data-testid="jmx-domain-java.lang"]')!.getAttribute('aria-expanded')).toBe('true');
    expect(el.querySelector('[data-testid="jmx-mbean-0"]')!.textContent!.trim()).toBe('type=Memory');
    el.querySelector<HTMLElement>('[data-testid="jmx-mbean-1"]')!.click();
    await flush();
    expect(selected).toEqual(['java.lang:type=Threading']);
    expect(el.querySelector('[data-testid="jmx-mbean-1"]')!.getAttribute('aria-selected')).toBe('true');
  });

  it('searches after the debounce and groups the result by domain', async () => {
    await create();
    const input = el.querySelector<HTMLInputElement>('[data-testid="jmx-search"]')!;
    input.value = 'Memory';
    input.dispatchEvent(new Event('input'));
    await sleep(JMX_SEARCH_DEBOUNCE_MS / 2);
    expect(service.findMBeans).not.toHaveBeenCalled();
    await sleep(JMX_SEARCH_DEBOUNCE_MS);
    await flush();
    expect(service.findMBeans).toHaveBeenCalledWith(undefined, 'Memory');
    expect(items().map((i) => i.dataset['key'])).toEqual(['d:java.lang', 'm:java.lang:type=Memory']);
  });

  it('shows the empty message when the search has no results', async () => {
    await create();
    const input = el.querySelector<HTMLInputElement>('[data-testid="jmx-search"]')!;
    input.value = 'zzz';
    input.dispatchEvent(new Event('input'));
    await sleep(JMX_SEARCH_DEBOUNCE_MS + 100);
    await flush();
    expect(el.querySelector('[data-testid="jmx-empty"]')!.textContent).toContain('jmxViewer.tree.empty');
    expect(el.querySelector('[role="tree"]')).toBeNull();
  });

  it('emits loadFailed when the domains cannot be loaded', async () => {
    const error = new Error('boom');
    const pending = new Subject<JmxDomain[]>();
    service.findDomains.mockReturnValue(pending);
    await create();
    const failures: unknown[] = [];
    fixture.componentInstance.loadFailed.subscribe((e) => failures.push(e));
    pending.error(error);
    await flush();
    expect(failures).toEqual([error]);
  });

  describe('keyboard', () => {
    const press = (target: Element, key: string) =>
      target.dispatchEvent(new KeyboardEvent('keydown', { key, bubbles: true, cancelable: true }));

    it('uses a roving tabindex and moves focus with the arrow keys', async () => {
      await create();
      expect(items().map((i) => i.tabIndex)).toEqual([0, -1]);
      press(items()[0], 'ArrowDown');
      await flush();
      expect(document.activeElement).toBe(items()[1]);
      expect(items().map((i) => i.tabIndex)).toEqual([-1, 0]);
      press(items()[1], 'ArrowUp');
      await flush();
      expect(document.activeElement).toBe(items()[0]);
    });

    it('expands with ArrowRight, collapses with ArrowLeft and jumps with Home/End', async () => {
      await create();
      press(items()[0], 'ArrowRight');
      await flush();
      expect(items()).toHaveLength(4);
      press(items()[0], 'End');
      await flush();
      expect(document.activeElement).toBe(items()[3]);
      press(items()[3], 'Home');
      await flush();
      expect(document.activeElement).toBe(items()[0]);
      press(items()[0], 'ArrowLeft');
      await flush();
      expect(items()).toHaveLength(2);
    });

    it('selects an MBean with Enter and returns to its domain with ArrowLeft', async () => {
      await create();
      const selected: string[] = [];
      fixture.componentInstance.mbeanSelected.subscribe((n) => selected.push(n));
      press(items()[0], 'Enter');
      await flush();
      press(items()[1], 'Enter');
      expect(selected).toEqual(['java.lang:type=Memory']);
      press(items()[1], 'ArrowLeft');
      await flush();
      expect(document.activeElement).toBe(items()[0]);
    });
  });

  it('keeps the tree usable with a pending request (aria-busy)', async () => {
    const pending = new Subject<JmxDomain[]>();
    service.findDomains.mockReturnValue(pending);
    await create();
    expect(fixture.componentInstance.loading()).toBe(true);
    pending.next(domains);
    await flush();
    expect(fixture.componentInstance.loading()).toBe(false);
    expect(items()).toHaveLength(2);
  });
});
