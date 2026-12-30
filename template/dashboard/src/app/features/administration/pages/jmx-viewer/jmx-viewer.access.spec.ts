import { TestBed } from '@angular/core/testing';
import { ActivatedRouteSnapshot, Router, RouterStateSnapshot, provideRouter } from '@angular/router';
import { provideTranslateService } from '@ngx-translate/core';
import { of } from 'rxjs';
import { ADMINISTRATION_ROUTES } from '../../administration.routes';
import { actionGuard } from '../../../../core/guards/action.guard';
import { LayoutComponent } from '../../../../core/layout/layout.component';
import { AuthService } from '../../../../core/services/auth.service';

/** Menu entry and route guard of the JMX viewer (requirements 1.1, 1.3, 1.4). */
describe('JMX viewer access', () => {
  function menuItem(actions: string[]) {
    TestBed.configureTestingModule({
      imports: [LayoutComponent],
      providers: [
        provideRouter([]),
        provideTranslateService({ lang: 'en', fallbackLang: 'en' }),
        {
          provide: AuthService,
          useValue: {
            hasAction: (a: string) => actions.includes(a),
            getCurrentUser: () => ({ username: 'u', profile: 'P', actions, exp: 9999999999, iat: 0 }),
            logout: () => of(undefined),
          },
        },
      ],
    });
    const layout = TestBed.createComponent(LayoutComponent).componentInstance;
    const admin = layout.computedNavItems().find((i) => i.labelKey === 'menu.administration');
    const item = admin!.children!.find((c) => c.labelKey === 'menu.administration.jmxViewer')!;
    return { layout, item };
  }

  it('shows the menu entry only with JMX_VIEWER_READ', () => {
    const { layout, item } = menuItem(['JMX_VIEWER_READ']);
    expect(item.route).toBe('/administration/jmx-viewer');
    expect(layout.isItemVisible(item)).toBe(true);
  });

  it('hides the menu entry without JMX_VIEWER_READ', () => {
    const { layout, item } = menuItem(['USER_READ']);
    expect(layout.isItemVisible(item)).toBe(false);
  });

  describe('route guard', () => {
    const route = ADMINISTRATION_ROUTES.find((r) => r.path === 'jmx-viewer')!;
    const snapshot = { data: route.data } as unknown as ActivatedRouteSnapshot;

    function runGuard(actions: string[]) {
      const navigate = vi.fn().mockResolvedValue(true);
      TestBed.configureTestingModule({
        providers: [
          { provide: AuthService, useValue: { hasAction: (a: string) => actions.includes(a) } },
          { provide: Router, useValue: { navigate } },
        ],
      });
      const result = TestBed.runInInjectionContext(() => actionGuard(snapshot, {} as RouterStateSnapshot));
      return { result, navigate };
    }

    it('protects the route with actionGuard and JMX_VIEWER_READ', () => {
      expect(route.canActivate).toContain(actionGuard);
      expect(route.data).toEqual({ actions: ['JMX_VIEWER_READ'] });
    });

    it('allows a user with JMX_VIEWER_READ', () => {
      const { result, navigate } = runGuard(['JMX_VIEWER_READ']);
      expect(result).toBe(true);
      expect(navigate).not.toHaveBeenCalled();
    });

    it('redirects a user without it to /forbidden', () => {
      const { result, navigate } = runGuard(['USER_READ']);
      expect(result).toBe(false);
      expect(navigate).toHaveBeenCalledWith(['/forbidden']);
    });
  });
});
