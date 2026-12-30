import { ChangeDetectionStrategy, Component, DestroyRef, ElementRef, computed, inject, output, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { TranslatePipe } from '@ngx-translate/core';
import { EMPTY, Subject, catchError, debounceTime, distinctUntilChanged, switchMap, tap } from 'rxjs';
import { JmxDomain, JmxMBeanSummary } from '../../../../../../core/models/jmx-viewer.model';
import { JmxViewerService } from '../../../../../../core/services/jmx-viewer.service';

/** Delay applied to the search text before querying the backend. */
export const JMX_SEARCH_DEBOUNCE_MS = 300;

/** Flat node rendered by the tree (domains and their visible MBeans). */
export interface JmxTreeNode {
  key: string;
  type: 'domain' | 'mbean';
  label: string;
  /** ARIA level: 1 for domains, 2 for MBeans. */
  level: 1 | 2;
  domain: string;
  /** Domain nodes only. */
  count?: number;
  expanded?: boolean;
  /** MBean nodes only: position among the visible MBeans. */
  mbeanIndex?: number;
  objectName?: string;
}

/**
 * Tree of JMX domains and MBeans. Domains are loaded on open with their MBean count;
 * expanding a domain requests its MBeans; a search text (debounced) requests
 * `mbeans?search=` and groups the result by domain.
 * Implements the ARIA tree pattern with a flat structure (aria-level) and arrow-key navigation.
 */
@Component({
  selector: 'app-jmx-tree',
  standalone: true,
  imports: [TranslatePipe],
  templateUrl: './jmx-tree.component.html',
  styleUrl: './jmx-tree.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class JmxTreeComponent {
  private readonly service = inject(JmxViewerService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);
  private readonly searchInput$ = new Subject<string>();

  /** Emits the ObjectName of the selected MBean. */
  readonly mbeanSelected = output<string>();
  /** Emits the HTTP error of a failed request so the parent can notify it. */
  readonly loadFailed = output<unknown>();
  /** Emits true while a request of the tree is in flight. */
  readonly loadingChange = output<boolean>();

  readonly domains = signal<JmxDomain[]>([]);
  readonly mbeansByDomain = signal<Record<string, JmxMBeanSummary[]>>({});
  readonly expandedDomains = signal<ReadonlySet<string>>(new Set());
  readonly search = signal('');
  readonly searchResults = signal<JmxMBeanSummary[] | null>(null);
  readonly selectedName = signal<string | null>(null);
  readonly activeKey = signal<string | null>(null);
  readonly loading = signal(false);

  private readonly searching = computed(() => this.search().trim().length > 0 && this.searchResults() !== null);

  /** True when a search was run and returned no MBeans. */
  readonly noResults = computed(() => this.searching() && this.searchResults()!.length === 0);

  readonly nodes = computed<JmxTreeNode[]>(() => {
    const nodes: JmxTreeNode[] = [];
    let index = 0;
    const pushMBeans = (domain: string, mbeans: JmxMBeanSummary[]): void => {
      for (const mbean of mbeans) {
        nodes.push({
          key: `m:${mbean.objectName}`,
          type: 'mbean',
          label: this.mbeanLabel(mbean),
          level: 2,
          domain,
          mbeanIndex: index++,
          objectName: mbean.objectName,
        });
      }
    };
    const results = this.searchResults();
    if (this.search().trim() && results !== null) {
      const groups = new Map<string, JmxMBeanSummary[]>();
      for (const mbean of results) {
        groups.set(mbean.domain, [...(groups.get(mbean.domain) ?? []), mbean]);
      }
      for (const [domain, mbeans] of groups) {
        nodes.push({ key: `d:${domain}`, type: 'domain', label: domain, level: 1, domain, count: mbeans.length, expanded: true });
        pushMBeans(domain, mbeans);
      }
      return nodes;
    }
    const expanded = this.expandedDomains();
    const loaded = this.mbeansByDomain();
    for (const domain of this.domains()) {
      const isExpanded = expanded.has(domain.name);
      nodes.push({
        key: `d:${domain.name}`,
        type: 'domain',
        label: domain.name,
        level: 1,
        domain: domain.name,
        count: domain.mbeanCount,
        expanded: isExpanded,
      });
      if (isExpanded) {
        pushMBeans(domain.name, loaded[domain.name] ?? []);
      }
    }
    return nodes;
  });

  /** Key of the node that takes the tab stop (roving tabindex). */
  readonly tabKey = computed(() => {
    const nodes = this.nodes();
    const active = this.activeKey();
    return nodes.some((n) => n.key === active) ? active : (nodes[0]?.key ?? null);
  });

  constructor() {
    this.searchInput$
      .pipe(
        debounceTime(JMX_SEARCH_DEBOUNCE_MS),
        distinctUntilChanged(),
        switchMap((text) => {
          const term = text.trim();
          if (!term) {
            this.searchResults.set(null);
            return EMPTY;
          }
          this.setLoading(true);
          return this.service.findMBeans(undefined, term).pipe(
            tap((results) => {
              this.searchResults.set(results);
              this.setLoading(false);
            }),
            catchError((error) => {
              this.setLoading(false);
              this.loadFailed.emit(error);
              return EMPTY;
            }),
          );
        }),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe();
    this.loadDomains();
  }

  /** Reloads domains and the MBeans of the expanded domains (or the search result). */
  refresh(): void {
    const text = this.search().trim();
    this.mbeansByDomain.set({});
    this.loadDomains(() => {
      for (const domain of this.expandedDomains()) {
        this.loadMBeans(domain);
      }
    });
    if (text) {
      this.setLoading(true);
      this.service.findMBeans(undefined, text).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
        next: (results) => {
          this.searchResults.set(results);
          this.setLoading(false);
        },
        error: (error) => {
          this.setLoading(false);
          this.loadFailed.emit(error);
        },
      });
    }
  }

  onSearchInput(event: Event): void {
    const text = (event.target as HTMLInputElement).value;
    this.search.set(text);
    if (!text.trim()) {
      this.searchResults.set(null);
    }
    this.searchInput$.next(text);
  }

  toggleDomain(domain: string): void {
    if (this.expandedDomains().has(domain)) {
      this.collapse(domain);
    } else {
      this.expand(domain);
    }
  }

  selectMBean(objectName: string): void {
    this.selectedName.set(objectName);
    this.activeKey.set(`m:${objectName}`);
    this.mbeanSelected.emit(objectName);
  }

  onNodeClick(node: JmxTreeNode): void {
    this.activeKey.set(node.key);
    this.activate(node);
  }

  onKeydown(event: KeyboardEvent, node: JmxTreeNode): void {
    const nodes = this.nodes();
    const position = nodes.findIndex((n) => n.key === node.key);
    let handled = true;
    switch (event.key) {
      case 'ArrowDown':
        this.focusNode(nodes[Math.min(position + 1, nodes.length - 1)]);
        break;
      case 'ArrowUp':
        this.focusNode(nodes[Math.max(position - 1, 0)]);
        break;
      case 'Home':
        this.focusNode(nodes[0]);
        break;
      case 'End':
        this.focusNode(nodes[nodes.length - 1]);
        break;
      case 'ArrowRight':
        if (node.type === 'domain') {
          if (!node.expanded) {
            this.expand(node.domain);
          } else if (nodes[position + 1]?.type === 'mbean') {
            this.focusNode(nodes[position + 1]);
          }
        }
        break;
      case 'ArrowLeft':
        if (node.type === 'domain') {
          if (node.expanded && !this.searching()) {
            this.collapse(node.domain);
          }
        } else {
          this.focusNode(nodes.find((n) => n.type === 'domain' && n.domain === node.domain));
        }
        break;
      case 'Enter':
      case ' ':
        this.activate(node);
        break;
      default:
        handled = false;
    }
    if (handled) {
      event.preventDefault();
    }
  }

  private activate(node: JmxTreeNode): void {
    if (node.type === 'domain') {
      if (!this.searching()) {
        this.toggleDomain(node.domain);
      }
    } else if (node.objectName) {
      this.selectMBean(node.objectName);
    }
  }

  private expand(domain: string): void {
    this.expandedDomains.update((set) => new Set(set).add(domain));
    if (!this.mbeansByDomain()[domain]) {
      this.loadMBeans(domain);
    }
  }

  private collapse(domain: string): void {
    this.expandedDomains.update((set) => {
      const next = new Set(set);
      next.delete(domain);
      return next;
    });
  }

  private loadDomains(after?: () => void): void {
    this.setLoading(true);
    this.service.findDomains().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (domains) => {
        this.domains.set(domains);
        this.setLoading(false);
        after?.();
      },
      error: (error) => {
        this.setLoading(false);
        this.loadFailed.emit(error);
      },
    });
  }

  private loadMBeans(domain: string): void {
    this.setLoading(true);
    this.service.findMBeans(domain).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (mbeans) => {
        this.mbeansByDomain.update((map) => ({ ...map, [domain]: mbeans }));
        this.setLoading(false);
      },
      error: (error) => {
        this.setLoading(false);
        this.expandedDomains.update((set) => {
          const next = new Set(set);
          next.delete(domain);
          return next;
        });
        this.loadFailed.emit(error);
      },
    });
  }

  private focusNode(node: JmxTreeNode | undefined): void {
    if (!node) {
      return;
    }
    this.activeKey.set(node.key);
    queueMicrotask(() => {
      const items = this.host.nativeElement.querySelectorAll<HTMLElement>('[role="treeitem"]');
      items.forEach((el) => {
        if (el.dataset['key'] === node.key) {
          el.focus();
        }
      });
    });
  }

  private setLoading(value: boolean): void {
    this.loading.set(value);
    this.loadingChange.emit(value);
  }

  /** Shows the MBean without its domain prefix (`java.lang:type=Memory` -> `type=Memory`). */
  private mbeanLabel(mbean: JmxMBeanSummary): string {
    const prefix = `${mbean.domain}:`;
    return mbean.objectName.startsWith(prefix) ? mbean.objectName.substring(prefix.length) : mbean.objectName;
  }
}
