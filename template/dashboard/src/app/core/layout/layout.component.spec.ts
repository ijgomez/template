import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { provideTranslateService } from '@ngx-translate/core';
import { of } from 'rxjs';

import { LayoutComponent } from './layout.component';
import { AuthService } from '../services/auth.service';

describe('LayoutComponent', () => {
  let component: LayoutComponent;
  let fixture: ComponentFixture<LayoutComponent>;
  let authServiceMock: Partial<AuthService>;

  beforeEach(async () => {
    authServiceMock = {
      getCurrentUser: () => ({
        username: 'testuser',
        profile: 'ADMIN',
        actions: [
          'DASHBOARD_READ',
          'REPORT_READ',
          'REPORT_EXECUTE',
          'INTERFACES_READ',
          'USER_READ',
          'USER_WRITE',
          'PROFILE_READ',
          'PROFILE_WRITE',
          'ACTION_READ',
          'SYSTEM_PARAMETER_READ',
          'SYSTEM_PARAMETER_WRITE',
          'SYSTEM_LOG_READ',
          'CLUSTER_NODE_READ',
          'CLUSTER_NODE_WRITE',
          'CLUSTER_LOCK_READ',
        ],
        exp: Math.floor(Date.now() / 1000) + 3600,
        iat: Math.floor(Date.now() / 1000),
      }),
      logout: () => of(undefined as unknown as void),
      hasAction: (actionCode: string) => {
        const actions = [
          'DASHBOARD_READ',
          'REPORT_READ',
          'REPORT_EXECUTE',
          'INTERFACES_READ',
          'USER_READ',
          'USER_WRITE',
          'PROFILE_READ',
          'PROFILE_WRITE',
          'ACTION_READ',
          'SYSTEM_PARAMETER_READ',
          'SYSTEM_PARAMETER_WRITE',
          'SYSTEM_LOG_READ',
          'CLUSTER_NODE_READ',
          'CLUSTER_NODE_WRITE',
          'CLUSTER_LOCK_READ',
        ];
        return actions.includes(actionCode);
      },
    };

    await TestBed.configureTestingModule({
      imports: [LayoutComponent],
      providers: [
        provideRouter([]),
        provideTranslateService({ lang: 'en', fallbackLang: 'en' }),
        { provide: AuthService, useValue: authServiceMock },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(LayoutComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('should create', () => {
    expect(component).toBeTruthy();
  });

  describe('onLeafClick (accordion behaviour)', () => {
    it('should close unrelated open sections and keep ancestors of the clicked leaf open', () => {
      // Arrange
      const items = component.computedNavItems();
      const interfaces = items.find((i) => i.labelKey === 'menu.interfaces')!;
      const administration = items.find((i) => i.labelKey === 'menu.administration')!;
      const security = administration.children!.find((c) => c.labelKey === 'menu.administration.security')!;
      const usersLeaf = security.children![0];
      component.expandedSections.set(new Set([interfaces.labelKey, administration.labelKey, security.labelKey]));

      // Act
      component.onLeafClick(interfaces.children![0]);

      // Assert
      expect(component.isSectionExpanded(interfaces.labelKey)).toBe(true);
      expect(component.isSectionExpanded(administration.labelKey)).toBe(false);
      expect(component.isSectionExpanded(security.labelKey)).toBe(false);

      // Act
      component.expandedSections.set(new Set([interfaces.labelKey, administration.labelKey, security.labelKey]));
      component.onLeafClick(usersLeaf);

      // Assert
      expect(component.isSectionExpanded(interfaces.labelKey)).toBe(false);
      expect(component.isSectionExpanded(administration.labelKey)).toBe(true);
      expect(component.isSectionExpanded(security.labelKey)).toBe(true);
    });

    it('should close all sections when a top-level leaf is clicked', () => {
      const dashboard = component.computedNavItems().find((i) => i.labelKey === 'menu.dashboard')!;
      component.expandedSections.set(new Set(['menu.interfaces']));

      component.onLeafClick(dashboard);

      expect(component.expandedSections().size).toBe(0);
    });
  });

  describe('collapsed sidebar flyout', () => {
    it('should keep the sidebar collapsed and open the section as flyout', () => {
      component.sidebarCollapsed.set(true);

      component.toggleSection('menu.interfaces');

      expect(component.sidebarCollapsed()).toBe(true);
      expect(component.isSectionExpanded('menu.interfaces')).toBe(true);
    });

    it('should close the flyout on outside click and on Escape', () => {
      component.sidebarCollapsed.set(true);
      component.expandedSections.set(new Set(['menu.interfaces']));

      component.onDocumentClick({ target: document.body } as unknown as Event);
      expect(component.expandedSections().size).toBe(0);

      component.expandedSections.set(new Set(['menu.interfaces']));
      component.onEscape();
      expect(component.expandedSections().size).toBe(0);
    });

    it('should close the flyout after clicking a leaf', () => {
      component.sidebarCollapsed.set(true);
      const interfaces = component.computedNavItems().find((i) => i.labelKey === 'menu.interfaces')!;
      component.expandedSections.set(new Set([interfaces.labelKey]));

      component.onLeafClick(interfaces.children![0]);

      expect(component.expandedSections().size).toBe(0);
    });
  });

  describe('toggleSection (accordion behaviour)', () => {
    it('should close other branches when opening a section, keeping its ancestors open', () => {
      component.expandedSections.set(new Set(['menu.administration', 'menu.administration.security']));

      component.toggleSection('menu.interfaces');

      expect(component.isSectionExpanded('menu.interfaces')).toBe(true);
      expect(component.isSectionExpanded('menu.administration')).toBe(false);
      expect(component.isSectionExpanded('menu.administration.security')).toBe(false);

      component.toggleSection('menu.administration');
      component.toggleSection('menu.administration.cluster');

      expect(component.isSectionExpanded('menu.administration')).toBe(true);
      expect(component.isSectionExpanded('menu.administration.cluster')).toBe(true);
      expect(component.isSectionExpanded('menu.interfaces')).toBe(false);
    });
  });

  describe('hasActiveChild (collapsed branch indicator)', () => {
    const branch = {
      labelKey: 'menu.administration',
      icon: 'shield-lock',
      children: [
        {
          labelKey: 'menu.administration.security',
          icon: 'people',
          children: [
            { labelKey: 'menu.administration.security.users', icon: 'person', route: '/administration/security/users' },
          ],
        },
        { labelKey: 'menu.administration.audit', icon: 'journal-text', route: '/administration/audit' },
      ],
    };

    it('should return true when a deep descendant route matches the current URL', () => {
      component.currentUrl.set('/administration/security/users');
      expect(component.hasActiveChild(branch)).toBe(true);
    });

    it('should match a child route prefix (detail/sub-route)', () => {
      component.currentUrl.set('/administration/audit/123');
      expect(component.hasActiveChild(branch)).toBe(true);
    });

    it('should return false when no descendant route matches', () => {
      component.currentUrl.set('/dashboard');
      expect(component.hasActiveChild(branch)).toBe(false);
    });

    it('should return false for a leaf item without children', () => {
      component.currentUrl.set('/dashboard');
      expect(component.hasActiveChild({ labelKey: 'menu.dashboard', icon: 'x', route: '/dashboard' })).toBe(false);
    });
  });

  it('should display the username from AuthService', () => {
    expect(component.username()).toBe('testuser');
  });

  it('should initialize sidebar as expanded', () => {
    expect(component.sidebarCollapsed()).toBe(false);
  });

  it('should toggle sidebar collapsed state', () => {
    expect(component.sidebarCollapsed()).toBe(false);

    component.toggleSidebar();
    expect(component.sidebarCollapsed()).toBe(true);

    component.toggleSidebar();
    expect(component.sidebarCollapsed()).toBe(false);
  });

  it('should persist sidebar state in localStorage', () => {
    component.toggleSidebar();
    expect(localStorage.getItem('tp-sidebar-collapsed')).toBe('true');

    component.toggleSidebar();
    expect(localStorage.getItem('tp-sidebar-collapsed')).toBe('false');
  });

  it('should restore sidebar state from localStorage on init', () => {
    localStorage.setItem('tp-sidebar-collapsed', 'true');

    const newFixture = TestBed.createComponent(LayoutComponent);
    const newComponent = newFixture.componentInstance;
    newComponent.ngOnInit();

    expect(newComponent.sidebarCollapsed()).toBe(true);
  });

  it('should have the current year', () => {
    expect(component.currentYear).toBe(new Date().getFullYear());
  });

  it('should render the header with banner role', () => {
    const compiled = fixture.nativeElement as HTMLElement;
    const header = compiled.querySelector('[role="banner"]');
    expect(header).toBeTruthy();
  });

  it('should render the sidebar with a single navigation landmark', () => {
    const compiled = fixture.nativeElement as HTMLElement;
    const sidebar = compiled.querySelector('aside.tp-sidebar');
    expect(sidebar).toBeTruthy();
    expect(sidebar?.querySelectorAll('nav').length).toBe(1);
    expect(sidebar?.querySelector('nav.sidebar-nav')?.getAttribute('aria-label')).toBeTruthy();
  });

  it('should render the main content area', () => {
    const compiled = fixture.nativeElement as HTMLElement;
    const mainContent = compiled.querySelector('main#tp-main-content');
    expect(mainContent).toBeTruthy();
  });

  it('should render the footer with contentinfo role', () => {
    const compiled = fixture.nativeElement as HTMLElement;
    const footer = compiled.querySelector('[role="contentinfo"]');
    expect(footer).toBeTruthy();
  });

  it('should render the version from package.json in the footer', () => {
    const compiled = fixture.nativeElement as HTMLElement;
    const version = compiled.querySelector('[data-testid="footer-version"]');

    expect(version?.textContent).toContain(`v${component.appVersion}`);
  });

  it('should render the configured environment and owner in the footer', () => {
    const compiled = fixture.nativeElement as HTMLElement;
    const version = compiled.querySelector('[data-testid="footer-version"]');
    const owner = compiled.querySelector('[data-testid="footer-owner"]');

    expect(version?.textContent).toContain(component.environmentName);
    expect(owner?.textContent).toContain(component.applicationOwner);
  });

  it('should have data-testid on interactive elements', () => {
    const compiled = fixture.nativeElement as HTMLElement;

    // El logo/brand es un elemento estático (no navegable), por lo que no lleva data-testid.
    expect(compiled.querySelector('[data-testid="btn-sidebar-toggle"]')).toBeTruthy();
    expect(compiled.querySelector('[data-testid="btn-user-menu"]')).toBeTruthy();
    expect(compiled.querySelector('[data-testid="btn-mobile-menu"]')).toBeTruthy();
  });

  it('should toggle sidebar-collapsed class on wrapper', () => {
    const compiled = fixture.nativeElement as HTMLElement;
    const wrapper = compiled.querySelector('.tp-wrapper');

    expect(wrapper?.classList.contains('sidebar-collapsed')).toBe(false);

    component.toggleSidebar();
    fixture.detectChanges();

    expect(wrapper?.classList.contains('sidebar-collapsed')).toBe(true);
  });

  it('should set aria-expanded attribute on toggle button', () => {
    const compiled = fixture.nativeElement as HTMLElement;
    const toggleBtn = compiled.querySelector('[data-testid="btn-sidebar-toggle"]');

    expect(toggleBtn?.getAttribute('aria-expanded')).toBe('true');

    component.toggleSidebar();
    fixture.detectChanges();

    expect(toggleBtn?.getAttribute('aria-expanded')).toBe('false');
  });

  // ─── Navigation menu tests ───────────────────────────────────

  it('should render the Dashboard navigation item', () => {
    const compiled = fixture.nativeElement as HTMLElement;
    const dashboardNav = compiled.querySelector('[data-testid="nav-menu.dashboard"]');
    expect(dashboardNav).toBeTruthy();
  });

  it('should render expandable sections with toggle buttons', () => {
    const compiled = fixture.nativeElement as HTMLElement;
    const interfacesToggle = compiled.querySelector('[data-testid="nav-toggle-menu.interfaces"]');
    expect(interfacesToggle).toBeTruthy();
  });

  it('should expand/collapse sections on toggle click', () => {
    expect(component.isSectionExpanded('menu.interfaces')).toBe(false);

    component.toggleSection('menu.interfaces');
    expect(component.isSectionExpanded('menu.interfaces')).toBe(true);

    component.toggleSection('menu.interfaces');
    expect(component.isSectionExpanded('menu.interfaces')).toBe(false);
  });

  it('should show child items when section is expanded', () => {
    component.toggleSection('menu.interfaces');
    fixture.detectChanges();

    const compiled = fixture.nativeElement as HTMLElement;
    const interfaceListLink = compiled.querySelector('[data-testid="nav-menu.interfaces.interfaceList"]');
    expect(interfaceListLink).toBeTruthy();
  });

  it('should hide child items when section is collapsed', () => {
    const compiled = fixture.nativeElement as HTMLElement;
    const interfaceListLink = compiled.querySelector('[data-testid="nav-menu.interfaces.interfaceList"]');
    expect(interfaceListLink).toBeNull();
  });

  it('should support nested expandable sections (Administration > Security)', () => {
    component.toggleSection('menu.administration');
    fixture.detectChanges();

    const compiled = fixture.nativeElement as HTMLElement;
    const securityToggle = compiled.querySelector(
      '[data-testid="nav-toggle-menu.administration.security"]',
    );
    expect(securityToggle).toBeTruthy();
  });

  it('should show third-level items when nested section is expanded', () => {
    component.toggleSection('menu.administration');
    component.toggleSection('menu.administration.security');
    fixture.detectChanges();

    const compiled = fixture.nativeElement as HTMLElement;
    const usersLink = compiled.querySelector(
      '[data-testid="nav-menu.administration.security.users"]',
    );
    expect(usersLink).toBeTruthy();
  });

  it('should hide items user does not have actions for', () => {
    // Create a new test with limited actions
    const limitedAuthService: Partial<AuthService> = {
      getCurrentUser: () => ({
        username: 'limited',
        profile: 'BASIC',
        actions: ['DASHBOARD_READ'],
        exp: Math.floor(Date.now() / 1000) + 3600,
        iat: Math.floor(Date.now() / 1000),
      }),
      logout: () => of(undefined as unknown as void),
      hasAction: (actionCode: string) => actionCode === 'DASHBOARD_READ',
    };

    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      imports: [LayoutComponent],
      providers: [
        provideRouter([]),
        provideTranslateService({ lang: 'en', fallbackLang: 'en' }),
        { provide: AuthService, useValue: limitedAuthService },
      ],
    });

    const limitedFixture = TestBed.createComponent(LayoutComponent);
    limitedFixture.detectChanges();

    const compiled = limitedFixture.nativeElement as HTMLElement;
    // Dashboard should be visible
    const dashboardNav = compiled.querySelector('[data-testid="nav-menu.dashboard"]');
    expect(dashboardNav).toBeTruthy();

    // Reports should NOT be visible (no REPORT_READ action)
    const reportsNav = compiled.querySelector('[data-testid="nav-menu.reports"]');
    expect(reportsNav).toBeNull();

    // Administration section should NOT be visible
    const adminToggle = compiled.querySelector('[data-testid="nav-toggle-menu.administration"]');
    expect(adminToggle).toBeNull();
  });

  it('should toggle mobile menu', () => {
    expect(component.mobileMenuOpen()).toBe(false);

    component.toggleMobileMenu();
    expect(component.mobileMenuOpen()).toBe(true);

    component.closeMobileMenu();
    expect(component.mobileMenuOpen()).toBe(false);
  });

  it('should define the complete navigation structure', () => {
    component.userReports.set([{ id: 1, name: 'R1', description: '', categoryName: 'General' }]);
    expect(component.computedNavItems().length).toBe(4); // Dashboard, Reports, Interfaces, Administration
    expect(component.computedNavItems()[0].labelKey).toBe('menu.dashboard');
    expect(component.computedNavItems()[1].labelKey).toBe('menu.reports');
    expect(component.computedNavItems()[2].labelKey).toBe('menu.interfaces');
    expect(component.computedNavItems()[3].labelKey).toBe('menu.administration');
  });

  it('should hide the reports menu when the user has no reports', () => {
    component.userReports.set([]);
    expect(component.computedNavItems().map((i) => i.labelKey)).not.toContain('menu.reports');
  });

  it('should list reports directly when all of them share one category', () => {
    component.userReports.set([
      { id: 1, name: 'R1', description: '', categoryName: 'General' },
      { id: 2, name: 'R2', description: '', categoryName: 'General' },
    ]);
    const reports = component.computedNavItems().find((i) => i.labelKey === 'menu.reports')!;
    expect(reports.children!.map((c) => c.labelKey)).toEqual(['R1', 'R2']);
    expect(reports.children!.every((c) => !c.children)).toBe(true);
  });

  it('should show categories first and their reports below when there are several categories', () => {
    component.userReports.set([
      { id: 1, name: 'R1', description: '', categoryName: 'Ventas' },
      { id: 2, name: 'R2', description: '', categoryName: 'General' },
      { id: 3, name: 'R3', description: '', categoryName: 'Ventas' },
    ]);
    const reports = component.computedNavItems().find((i) => i.labelKey === 'menu.reports')!;
    expect(reports.children!.map((c) => c.labelKey)).toEqual(['General', 'Ventas']);
    expect(reports.children![1].children!.map((c) => c.labelKey)).toEqual(['R1', 'R3']);
  });

  it('should have correct navigation hierarchy for Administration', () => {
    const admin = component.computedNavItems().find((i) => i.labelKey === 'menu.administration')!;
    expect(admin.children?.length).toBe(6); // Security, Parameters, Audit, Cluster, SQL editor, JMX viewer

    const security = admin.children?.[0];
    expect(security?.labelKey).toBe('menu.administration.security');
    expect(security?.children?.length).toBe(3); // Users, Profiles, Actions

    const cluster = admin.children?.[3];
    expect(cluster?.labelKey).toBe('menu.administration.cluster');
    expect(cluster?.children?.length).toBe(2); // Nodes, Blocks
  });

  it('should hide menu items when the user lacks the required actions', () => {
    expect(component.isItemVisible({ labelKey: 'menu.dashboard', icon: 'speedometer2', actions: ['DASHBOARD_READ'] })).toBe(true);
    expect(component.isItemVisible({ labelKey: 'menu.reports', icon: 'file-earmark-bar-graph', actions: ['REPORT_READ'] })).toBe(true);
    expect(component.isItemVisible({ labelKey: 'menu.hidden', icon: 'lock', actions: ['UNKNOWN_ACTION'] })).toBe(false);
  });

  it('should append the in-place form view as the last breadcrumb', () => {
    (component as any).router = { url: '/administration/security/users?view=create' };
    (component as any).updateBreadcrumbs();

    const crumbs = component.breadcrumbs();
    expect(crumbs.at(-1)?.label).toBe('button.create');
    expect(crumbs.at(-2)?.path).toBe('/administration/security/users');
  });

  it('should ignore unknown view query values', () => {
    (component as any).router = { url: '/administration/security/users?view=constructor' };
    (component as any).updateBreadcrumbs();

    expect(component.breadcrumbs().at(-1)?.label).toBe('menu.administration.security.users');
  });

  it('should set the document title from the current page', () => {
    (component as any).router = { url: '/administration/cluster/nodes' };
    (component as any).updateBreadcrumbs();

    expect(document.title).toContain('Template');
    expect(document.title).toContain('·');
  });

  it('should build breadcrumbs for report detail URLs and custom titles', () => {
    const originalRouter = (component as any).router;
    (component as any).router = { url: '/reports/42' };
    component.userReports.set([{ id: 42, name: 'Monthly report' } as any]);
    (component as any).updateBreadcrumbs();

    expect(component.breadcrumbs().map((crumb) => crumb.path)).toContain('/reports');
    expect(component.breadcrumbs().some((crumb) => crumb.label === 'Monthly report')).toBe(true);

    (component as any).router = originalRouter;
  });

  it('should sign out and redirect to login', () => {
    const logoutSpy = vi.fn().mockReturnValue(of(undefined));
    const navigateSpy = vi.fn();
    authServiceMock.logout = logoutSpy as any;
    (component as any).router = { navigate: navigateSpy };

    component.logout();

    expect(logoutSpy).toHaveBeenCalledTimes(1);
    expect(navigateSpy).toHaveBeenCalledWith(['/login']);
  });

  it('should reset the sidebar width to the default value', () => {
    component.sidebarWidth.set(340);
    component.onSidebarResizeReset();

    expect(component.sidebarWidth()).toBe(260);
    expect(localStorage.getItem('tp-sidebar-width')).toBe('260');
  });

  afterEach(() => {
    localStorage.removeItem('tp-sidebar-collapsed');
    localStorage.removeItem('tp-sidebar-width');
  });
});
