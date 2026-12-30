import { Component, ChangeDetectionStrategy, inject, signal, computed, OnInit, DestroyRef, Renderer2, HostListener } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Router, RouterOutlet, RouterLink, RouterLinkActive, NavigationEnd, ActivatedRoute } from '@angular/router';
import { Title } from '@angular/platform-browser';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { filter, fromEvent, of, Subject, Subscription, takeUntil } from 'rxjs';

import packageJson from '../../../../package.json';
import { environment } from '../../../environments/environment';

import { AuthService } from '../services/auth.service';
import { ReportService } from '../services/report.service';
import { Report } from '../models/report.model';
import { GlobalSearchComponent } from './global-search/global-search.component';

/**
 * Represents a navigation menu item in the sidebar.
 */
export interface NavItem {
  /** Translation key for the menu label. */
  labelKey: string;
  /** Bootstrap icon class (without 'bi-' prefix). */
  icon: string;
  /** Router link path (leaf items). */
  route?: string;
  /** Child items (expandable section). */
  children?: NavItem[];
  /** Action codes that grant visibility — item shows if user has at least one. */
  actions?: string[];
  /** If true, labelKey is displayed as-is (not translated). Used for dynamic data like report names. */
  isRawLabel?: boolean;
}

/**
 * Represents a breadcrumb segment.
 */
export interface BreadcrumbSegment {
  label: string;
  path: string;
  /** Whether the label is a translation key (true) or a literal string (false). */
  translatable: boolean;
}

/**
 * Main layout component that wraps authenticated pages.
 * Provides a fixed header (56px), collapsible sidebar (260px/64px), scrollable content area, and footer.
 * Follows the layout specification defined in template-docs/03-technical/frontend/layout.md.
 *
 * Requirements: 6.1, 6.3, 6.8
 */
@Component({
  selector: 'app-layout',
  standalone: true,
  imports: [RouterOutlet, RouterLink, RouterLinkActive, TranslatePipe, GlobalSearchComponent],
  templateUrl: './layout.component.html',
  styleUrl: './layout.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class LayoutComponent implements OnInit {
  private readonly authService = inject(AuthService);
  private readonly reportService = inject(ReportService);
  private readonly router = inject(Router);
  private readonly titleService = inject(Title);
  private readonly translateService = inject(TranslateService);
  private titleSubscription?: Subscription;
  private readonly activatedRoute = inject(ActivatedRoute);
  private readonly destroyRef = inject(DestroyRef);
  private readonly renderer = inject(Renderer2);

  /** Subject to signal end of a resize drag operation. */
  private readonly resizeStop$ = new Subject<void>();

  private static readonly APP_TITLE = 'Template';
  private static readonly STORAGE_KEY = 'tp-sidebar-collapsed';
  private static readonly WIDTH_STORAGE_KEY = 'tp-sidebar-width';
  private static readonly DEFAULT_WIDTH = 260;
  private static readonly MIN_WIDTH = 180;
  private static readonly MAX_WIDTH = 480;

  /** Breadcrumb segments built from current URL. */
  readonly breadcrumbs = signal<BreadcrumbSegment[]>([]);

  /** Whether the sidebar is collapsed. */
  readonly sidebarCollapsed = signal(false);

  /** Custom sidebar width in pixels (user-resizable). */
  readonly sidebarWidth = signal(LayoutComponent.DEFAULT_WIDTH);

  /** Whether a resize drag is in progress. */
  readonly resizing = signal(false);

  /** Whether the mobile menu overlay is open (< 992px). */
  readonly mobileMenuOpen = signal(false);

  /** Tracks which expandable sections are open by their labelKey. */
  readonly expandedSections = signal<Set<string>>(new Set());

  /** Top offset (px) of the flyout submenu shown when the sidebar is collapsed. */
  readonly flyoutTop = signal(0);

  /** Current year for the footer copyright. */
  readonly currentYear = new Date().getFullYear();

  /** Application version embedded from package.json at build time. */
  readonly appVersion = packageJson.version;

  /** Configured owner displayed in the footer. */
  readonly applicationOwner = environment.applicationOwner;

  /** Configured environment identifier displayed in the footer. */
  readonly environmentName = environment.environmentName;

  /** Username for display in the header. */
  readonly username = computed(() => this.authService.getCurrentUser()?.username ?? '');

  /** Whether the user can access the system configuration (parameters). */
  readonly canConfigure = computed(
    () => this.authService.hasAction('SYSTEM_PARAMETER_READ') || this.authService.hasAction('SYSTEM_PARAMETER_WRITE'),
  );

  /** Full name computed from user profile (first + last). */
  readonly fullName = computed(() => {
    const user = this.authService.getCurrentUser();
    return user?.username ?? '';
  });

  /** User initials for the avatar. */
  readonly userInitials = computed(() => {
    const name = this.fullName();
    if (!name) return '';
    const parts = name.split(' ');
    if (parts.length >= 2) {
      return (parts[0][0] + parts[1][0]).toUpperCase();
    }
    return name.substring(0, 2).toUpperCase();
  });

  /** User's assigned reports loaded dynamically for sidebar. */
  readonly userReports = signal<Report[]>([]);

  /** Dynamic nav items computed with user reports as children of "Informes". */
  readonly computedNavItems = computed<NavItem[]>(() => {
    const reports = this.userReports();
    const reportsItem = this.buildReportsNavItem(reports);

    return [
      {
        labelKey: 'menu.dashboard',
        icon: 'speedometer2',
        route: '/dashboard',
        actions: ['DASHBOARD_READ'],
      },
      ...(reportsItem ? [reportsItem] : []),
      {
        labelKey: 'menu.interfaces',
        icon: 'diagram-3',
        actions: ['INTERFACES_READ'],
        children: [
          {
            labelKey: 'menu.interfaces.interfaceList',
            icon: 'activity',
            route: '/interfaces/monitor',
            actions: ['INTERFACES_READ'],
          },
          {
            labelKey: 'menu.interfaces.configuration',
            icon: 'gear',
            route: '/interfaces/configuration',
            actions: ['INTERFACES_READ'],
          },
        ],
      },
      {
        labelKey: 'menu.administration',
        icon: 'shield-lock',
        actions: [
          'USER_READ', 'USER_WRITE',
          'PROFILE_READ', 'PROFILE_WRITE',
          'ACTION_READ',
          'SYSTEM_PARAMETER_READ', 'SYSTEM_PARAMETER_WRITE',
          'SYSTEM_LOG_READ',
          'CLUSTER_NODE_READ', 'CLUSTER_NODE_WRITE',
          'CLUSTER_LOCK_READ',
          'SQL_EDITOR_EXECUTE',
          'JMX_VIEWER_READ',
        ],
        children: [
          {
            labelKey: 'menu.administration.security',
            icon: 'people',
            actions: ['USER_READ', 'USER_WRITE', 'PROFILE_READ', 'PROFILE_WRITE', 'ACTION_READ'],
            children: [
              {
                labelKey: 'menu.administration.security.users',
                icon: 'person',
                route: '/administration/security/users',
                actions: ['USER_READ', 'USER_WRITE'],
              },
              {
                labelKey: 'menu.administration.security.profiles',
                icon: 'person-badge',
                route: '/administration/security/profiles',
                actions: ['PROFILE_READ', 'PROFILE_WRITE'],
              },
              {
                labelKey: 'menu.administration.security.actions',
                icon: 'key',
                route: '/administration/security/actions',
                actions: ['ACTION_READ'],
              },
            ],
          },
          {
            labelKey: 'menu.administration.parameters',
            icon: 'sliders',
            route: '/administration/parameters',
            actions: ['SYSTEM_PARAMETER_READ', 'SYSTEM_PARAMETER_WRITE'],
          },
          {
            labelKey: 'menu.administration.audit',
            icon: 'journal-text',
            route: '/administration/audit',
            actions: ['SYSTEM_LOG_READ'],
          },
          {
            labelKey: 'menu.administration.cluster',
            icon: 'hdd-network',
            actions: ['CLUSTER_NODE_READ', 'CLUSTER_NODE_WRITE', 'CLUSTER_LOCK_READ'],
            children: [
              {
                labelKey: 'menu.administration.cluster.nodes',
                icon: 'hdd-rack',
                route: '/administration/cluster/nodes',
                actions: ['CLUSTER_NODE_READ', 'CLUSTER_NODE_WRITE'],
              },
              {
                labelKey: 'menu.administration.cluster.blocks',
                icon: 'lock',
                route: '/administration/cluster/blocks',
                actions: ['CLUSTER_LOCK_READ'],
              },
            ],
          },
          {
            labelKey: 'menu.administration.sqlEditor',
            icon: 'terminal',
            route: '/administration/sql-editor',
            actions: ['SQL_EDITOR_EXECUTE'],
          },
          {
            labelKey: 'menu.administration.jmxViewer',
            icon: 'diagram-3',
            route: '/administration/jmx-viewer',
            actions: ['JMX_VIEWER_READ'],
          },
        ],
      },
    ];
  });

  /**
   * Builds the "Informes" menu entry from the user's reports:
   * - no reports: no entry;
   * - a single category: the reports listed directly;
   * - several categories: categories first, each with its reports.
   */
  private buildReportsNavItem(reports: Report[]): NavItem | null {
    if (reports.length === 0) {
      return null;
    }
    const toLeaf = (r: Report): NavItem => ({
      labelKey: r.name,
      icon: 'file-earmark-text',
      route: `/reports/${r.id}`,
      actions: ['REPORT_READ'],
      isRawLabel: true,
    });

    const groups = new Map<string, Report[]>();
    for (const report of reports) {
      const category = report.categoryName ?? '';
      groups.set(category, [...(groups.get(category) ?? []), report]);
    }

    const children: NavItem[] =
      groups.size <= 1
        ? reports.map(toLeaf)
        : [...groups.entries()]
            .sort(([a], [b]) => a.localeCompare(b))
            .map(([category, items]) => ({
              labelKey: category,
              icon: 'folder',
              actions: ['REPORT_READ'],
              isRawLabel: true,
              children: items.map(toLeaf),
            }));

    return {
      labelKey: 'menu.reports',
      icon: 'file-earmark-bar-graph',
      actions: ['REPORT_READ'],
      children,
    };
  }

  ngOnInit(): void {
    const saved = localStorage.getItem(LayoutComponent.STORAGE_KEY);
    if (saved === 'true') {
      this.sidebarCollapsed.set(true);
    }

    // Restore persisted sidebar width
    const savedWidth = localStorage.getItem(LayoutComponent.WIDTH_STORAGE_KEY);
    if (savedWidth) {
      const width = Number.parseInt(savedWidth, 10);
      if (!Number.isNaN(width) && width >= LayoutComponent.MIN_WIDTH && width <= LayoutComponent.MAX_WIDTH) {
        this.sidebarWidth.set(width);
      }
    }

    // Load user's assigned reports for sidebar navigation
    if (this.authService.hasAction('REPORT_READ')) {
      this.reportService.findUserReports().subscribe({
        next: (reports) => this.userReports.set(reports),
        error: () => { /* Sidebar will show "Informes" without children */ },
      });
    }

    this.destroyRef.onDestroy(() => this.titleSubscription?.unsubscribe());
    // Build breadcrumbs on navigation
    this.updateBreadcrumbs();
    this.router.events.pipe(
      filter((event) => event instanceof NavigationEnd),
    ).subscribe(() => this.updateBreadcrumbs());
  }

  /** Mapping from URL segments to translation keys. */
  private readonly segmentLabels: Record<string, string> = {
    dashboard: 'menu.dashboard',
    reports: 'menu.reports',
    interfaces: 'menu.interfaces',
    monitor: 'menu.interfaces.interfaceList',
    configuration: 'menu.interfaces.configuration',
    administration: 'menu.administration',
    security: 'menu.administration.security',
    users: 'menu.administration.security.users',
    profiles: 'menu.administration.security.profiles',
    actions: 'menu.administration.security.actions',
    parameters: 'menu.administration.parameters',
    audit: 'menu.administration.audit',
    cluster: 'menu.administration.cluster',
    nodes: 'menu.administration.cluster.nodes',
    blocks: 'menu.administration.cluster.blocks',
    'user-me': 'profile.title',
    forbidden: 'forbidden.title',
  };

  /** Labels for the in-place form views opened through the `view` query param. */
  private readonly viewLabels: Record<string, string> = {
    create: 'button.create',
    edit: 'button.edit',
    detail: 'common.detail',
  };

  private updateBreadcrumbs(): void {
    const url = this.router.url.split('?')[0];
    this.currentUrl.set(url);
    const segments = url.split('/').filter((s) => s.length > 0);
    const crumbs: BreadcrumbSegment[] = [];
    let path = '';

    for (let i = 0; i < segments.length; i++) {
      const segment = segments[i];
      path += '/' + segment;

      const translationKey = this.segmentLabels[segment];
      if (translationKey) {
        crumbs.push({ label: translationKey, path, translatable: true });
      } else if (segments[i - 1] === 'reports' && /^\d+$/.test(segment)) {
        const report = this.userReports().find((r) => r.id === Number(segment));
        crumbs.push({ label: report?.name ?? segment, path, translatable: false });
      } else {
        crumbs.push({ label: segment, path, translatable: true });
      }
    }

    // List screens open their form in place (?view=create|edit|detail): reflect it as the last crumb.
    const view = new URLSearchParams(this.router.url.split('?')[1]?.split('#')[0] ?? '').get('view');
    const viewKey = view !== null && Object.hasOwn(this.viewLabels, view) ? this.viewLabels[view] : null;
    if (viewKey && crumbs.length > 0) {
      crumbs.push({ label: viewKey, path: this.router.url, translatable: true });
    }
    this.breadcrumbs.set(crumbs);
    this.updateDocumentTitle(crumbs);
  }

  /**
   * Sets `document.title` to "<current page> · <app name>" so tabs, history and
   * screen readers can tell pages apart. Follows language changes via `stream`.
   */
  private updateDocumentTitle(crumbs: BreadcrumbSegment[]): void {
    this.titleSubscription?.unsubscribe();
    const current = crumbs.at(-1);
    if (!current) {
      this.titleService.setTitle(LayoutComponent.APP_TITLE);
      return;
    }
    const label$ = current.translatable ? this.translateService.stream(current.label) : of(current.label);
    this.titleSubscription = label$.subscribe((label) =>
      this.titleService.setTitle(`${label} · ${LayoutComponent.APP_TITLE}`),
    );
  }

  /** Toggle the sidebar collapse state and persist it. */
  toggleSidebar(): void {
    this.sidebarCollapsed.update((collapsed) => !collapsed);
    localStorage.setItem(LayoutComponent.STORAGE_KEY, String(this.sidebarCollapsed()));
  }

  /** Toggle the mobile menu overlay. */
  toggleMobileMenu(): void {
    this.mobileMenuOpen.update((open) => !open);
  }

  /** Close the mobile menu overlay. */
  closeMobileMenu(): void {
    this.mobileMenuOpen.set(false);
  }

  /**
   * Toggle an expandable section open/closed. When the sidebar is collapsed the
   * submenu is shown as a flyout dropdown; passing the click event of a top-level
   * toggle positions the flyout next to its button.
   */
  toggleSection(labelKey: string, event?: Event): void {
    if (this.sidebarCollapsed() && event?.currentTarget instanceof HTMLElement) {
      this.flyoutTop.set(Math.round(event.currentTarget.getBoundingClientRect().top));
    }
    this.expandedSections.update((sections) => {
      const updated = new Set(sections);
      if (updated.has(labelKey)) {
        updated.delete(labelKey);
        return updated;
      }
      // Opening: close everything except the ancestors of this section (accordion).
      const ancestors = this.findAncestorKeys((nav) => nav.labelKey === labelKey);
      return new Set([...ancestors, labelKey]);
    });
  }

  /** Returns the labelKeys of the ancestors of the first nav item matching the predicate. */
  private findAncestorKeys(match: (nav: NavItem) => boolean): string[] {
    const findPath = (items: NavItem[], path: string[]): string[] | null => {
      for (const nav of items) {
        if (match(nav)) {
          return path;
        }
        const found = nav.children ? findPath(nav.children, [...path, nav.labelKey]) : null;
        if (found) {
          return found;
        }
      }
      return null;
    };
    return findPath(this.computedNavItems(), []) ?? [];
  }

  /**
   * Handles a click on a leaf item: closes every open section that is not an
   * ancestor of the clicked leaf, and closes the mobile menu.
   */
  onLeafClick(leaf: NavItem): void {
    // In collapsed mode the flyout must close after navigating.
    this.expandedSections.set(
      this.sidebarCollapsed() ? new Set() : new Set(this.findAncestorKeys((nav) => nav === leaf)),
    );
    this.closeMobileMenu();
  }

  /** Closes the collapsed-sidebar flyout when clicking outside the sidebar. */
  @HostListener('document:click', ['$event'])
  onDocumentClick(event: Event): void {
    if (!this.sidebarCollapsed() || this.expandedSections().size === 0) {
      return;
    }
    const target = event.target;
    if (!(target instanceof Element) || !target.closest('.tp-sidebar')) {
      this.expandedSections.set(new Set());
    }
  }

  /** Closes the collapsed-sidebar flyout with the Escape key. */
  @HostListener('document:keydown.escape')
  onEscape(): void {
    if (this.sidebarCollapsed() && this.expandedSections().size > 0) {
      this.expandedSections.set(new Set());
    }
  }

  /** Check if a section is expanded. */
  isSectionExpanded(labelKey: string): boolean {
    return this.expandedSections().has(labelKey);
  }

  /** URL of the currently active route (without query string), tracked for the collapsed-branch indicator. */
  readonly currentUrl = signal<string>('');

  /**
   * Whether the given nav item has a descendant (at any depth) whose route
   * matches the current URL. Used to mark the parent branch when the sidebar is
   * collapsed and only icons are visible, so the active section is still
   * discoverable.
   */
  hasActiveChild(item: NavItem): boolean {
    const url = this.currentUrl();
    if (!url || !item.children) {
      return false;
    }
    const matches = (nav: NavItem): boolean => {
      if (nav.route && (url === nav.route || url.startsWith(nav.route + '/'))) {
        return true;
      }
      return (nav.children ?? []).some(matches);
    };
    return item.children.some(matches);
  }

  /** Check if a nav item is visible based on user actions. */
  isItemVisible(item: NavItem): boolean {
    if (!item.actions || item.actions.length === 0) {
      return true;
    }
    return item.actions.some((action) => this.authService.hasAction(action));
  }

  /** Logout the current user and redirect to login. */
  logout(): void {
    this.authService.logout().subscribe({
      next: () => { void this.router.navigate(['/login']); },
      error: () => { void this.router.navigate(['/login']); },
    });
  }

  // ─── Sidebar Resize ──────────────────────────────────────────

  /**
   * Starts a sidebar resize drag operation on mousedown on the resize handle.
   * Listens to mousemove/mouseup on document to update width in real-time.
   */
  onSidebarResizeStart(event: MouseEvent): void {
    if (this.sidebarCollapsed()) return;

    event.preventDefault();
    this.resizing.set(true);

    const startX = event.clientX;
    const startWidth = this.sidebarWidth();

    this.renderer.addClass(document.body, 'tp-sidebar-resizing');

    fromEvent<MouseEvent>(document, 'mousemove')
      .pipe(takeUntil(this.resizeStop$), takeUntilDestroyed(this.destroyRef))
      .subscribe((moveEvent) => {
        const diff = moveEvent.clientX - startX;
        const newWidth = Math.max(
          LayoutComponent.MIN_WIDTH,
          Math.min(LayoutComponent.MAX_WIDTH, startWidth + diff),
        );
        this.sidebarWidth.set(newWidth);
      });

    fromEvent<MouseEvent>(document, 'mouseup')
      .pipe(takeUntil(this.resizeStop$), takeUntilDestroyed(this.destroyRef))
      .subscribe(() => {
        this.resizeStop$.next();
        this.resizing.set(false);
        this.renderer.removeClass(document.body, 'tp-sidebar-resizing');
        localStorage.setItem(LayoutComponent.WIDTH_STORAGE_KEY, String(this.sidebarWidth()));
      });
  }

  /** Resets the sidebar width to default on double-click on the resize handle. */
  onSidebarResizeReset(): void {
    this.sidebarWidth.set(LayoutComponent.DEFAULT_WIDTH);
    localStorage.setItem(LayoutComponent.WIDTH_STORAGE_KEY, String(LayoutComponent.DEFAULT_WIDTH));
  }
}
