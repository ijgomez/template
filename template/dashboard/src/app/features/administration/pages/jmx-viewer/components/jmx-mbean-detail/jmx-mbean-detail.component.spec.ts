import { TestBed } from '@angular/core/testing';
import { provideTranslateService } from '@ngx-translate/core';
import { JmxMBeanDetailComponent } from './jmx-mbean-detail.component';
import { JmxMBeanDetail } from '../../../../../../core/models/jmx-viewer.model';

/** Detail of an MBean: attributes table, read-only operations, null, masked and truncated values (requirements 4.4, 4.5, 4.8, 5.6). */
describe('JmxMBeanDetailComponent', () => {
  const detail: JmxMBeanDetail = {
    objectName: 'java.lang:type=Memory',
    className: 'sun.management.MemoryImpl',
    description: 'Memory bean',
    attributes: [
      { name: 'Verbose', type: 'boolean', readable: true, writable: true, value: false, masked: false, truncated: false, error: null },
      { name: 'Nothing', type: 'java.lang.String', readable: true, writable: false, value: null, masked: false, truncated: false, error: null },
      { name: 'Password', type: 'java.lang.String', readable: true, writable: false, value: '******', masked: true, truncated: false, error: null },
      { name: 'Big', type: 'java.lang.String', readable: true, writable: false, value: 'abc', masked: false, truncated: true, error: null },
      { name: 'Heap', type: 'CompositeData', readable: true, writable: false, value: { used: 10, tags: ['a', 'b'] }, masked: false, truncated: false, error: null },
      { name: 'Broken', type: 'long', readable: true, writable: false, value: null, masked: false, truncated: false, error: 'UnsupportedOperationException' },
      { name: 'WriteOnly', type: 'int', readable: false, writable: true, value: null, masked: false, truncated: false, error: null },
    ],
    operations: [
      { name: 'gc', returnType: 'void', description: 'Runs the GC', parameters: [] },
      { name: 'dump', returnType: 'java.lang.String', description: null, parameters: [{ name: 'file', type: 'java.lang.String' }] },
    ],
  };

  function render(value: JmxMBeanDetail): HTMLElement {
    TestBed.configureTestingModule({
      imports: [JmxMBeanDetailComponent],
      providers: [provideTranslateService({ lang: 'en', fallbackLang: 'en' })],
    });
    const fixture = TestBed.createComponent(JmxMBeanDetailComponent);
    fixture.componentRef.setInput('detail', value);
    fixture.detectChanges();
    return fixture.nativeElement;
  }
  const q = (el: HTMLElement, id: string) => el.querySelector(`[data-testid="${id}"]`) as HTMLElement | null;

  it('shows the header and one table row per attribute', () => {
    const el = render(detail);
    expect(q(el, 'jmx-detail-object-name')!.textContent).toBe('java.lang:type=Memory');
    expect(q(el, 'jmx-detail-class-name')!.textContent).toBe('sun.management.MemoryImpl');
    expect(q(el, 'jmx-detail-description')!.textContent).toBe('Memory bean');
    expect(el.querySelectorAll('tbody tr')).toHaveLength(7);
    expect(q(el, 'jmx-attribute-Verbose')!.textContent).toContain('false');
  });

  it('uses the shared datatable look keeping caption, scope and table-responsive', () => {
    const el = render(detail);
    const table = q(el, 'jmx-attributes-table')!;
    expect(table.classList).toContain('tp-table');
    expect(table.classList).toContain('table-hover');
    expect(table.closest('.tp-card .table-responsive')).not.toBeNull();
    expect(table.querySelector('caption')).not.toBeNull();
    expect(table.querySelectorAll('thead th[scope="col"]')).toHaveLength(4);
    expect(table.querySelectorAll('tbody th[scope="row"]')).toHaveLength(7);
  });
  it('shows null, masked and truncated values distinctly', () => {
    const el = render(detail);
    expect(q(q(el, 'jmx-attribute-Nothing')!, 'jmx-value-null')!.textContent).toBe('null');
    const masked = q(q(el, 'jmx-attribute-Password')!, 'jmx-value-masked')!;
    expect(masked.textContent).toBe('******');
    expect(q(el, 'jmx-attribute-Password')!.textContent).not.toContain('secret');
    expect(q(q(el, 'jmx-attribute-Big')!, 'jmx-value-truncated')).not.toBeNull();
    expect(q(q(el, 'jmx-attribute-Verbose')!, 'jmx-value-truncated')).toBeNull();
  });

  it('renders structured values and per-attribute read errors', () => {
    const el = render(detail);
    const heap = q(el, 'jmx-attribute-Heap')!;
    expect(q(heap, 'jmx-value-map')!.textContent).toContain('used');
    expect(q(heap, 'jmx-value-list')!.textContent).toContain('b');
    expect(q(q(el, 'jmx-attribute-Broken')!, 'jmx-attribute-error')).not.toBeNull();
    expect(q(q(el, 'jmx-attribute-WriteOnly')!, 'jmx-attribute-unreadable')).not.toBeNull();
  });

  it('lists operations as text without any control to invoke them', () => {
    const el = render(detail);
    const ops = q(el, 'jmx-operations')!;
    expect(q(ops, 'jmx-operation-gc')!.textContent).toContain('void gc()');
    expect(q(ops, 'jmx-operation-dump')!.textContent).toContain('java.lang.String dump(java.lang.String file)');
    expect(ops.querySelectorAll('button, input, select, textarea, a, form')).toHaveLength(0);
  });

  it('shows empty messages without attributes or operations', () => {
    const el = render({ ...detail, description: null, attributes: [], operations: [] });
    expect(q(el, 'jmx-attributes-empty')).not.toBeNull();
    expect(q(el, 'jmx-operations-empty')).not.toBeNull();
    expect(q(el, 'jmx-detail-description')).toBeNull();
  });
});
