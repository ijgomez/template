import { TestBed } from '@angular/core/testing';
import { ActivatedRouteSnapshot, Router, RouterStateSnapshot } from '@angular/router';
import { provideRouter } from '@angular/router';
import { provideTranslateService } from '@ngx-translate/core';
import { of } from 'rxjs';
import { ADMINISTRATION_ROUTES } from '../../administration.routes';
import { actionGuard } from '../../../../core/guards/action.guard';
import { LayoutComponent } from '../../../../core/layout/layout.component';
import { AuthService } from '../../../../core/services/auth.service';

/** Menu entry and route guard of the SQL editor (requirements 1.1, 1.3, 1.4). */
describe('SQL editor access', () => {
  function setup(actions: string[]) {
    const router = { navigate: vi.fn().mockResolvedValue(true) };
    const auth = {
      hasAction: (a: string) => actions.includes(a),
      getCurrentUser: () => ({ username: 'u', profile: 'P', actions, exp: 9999999999, iat: 0 }),
      logout: () => of(undefined),
    };
    TestBed.configureTestingModule({
      imports: [LayoutComponent],
      providers: [
        provideRouter([]),
        provideTranslateService({ lang: 'en', fallbackLang: 'en' }),
        { provide: AuthService, useValue: auth },
      ],
    });
    return { router, auth };
  }

  function sqlMenuItem(layout: LayoutComponent) {
    const admin = layout.computedNavItems().find(i => i.labelKey === 'menu.administration');
    return admin?.children?.find(c => c.labelKey === 'menu.administration.sqlEditor');
  }

  it('should show the menu entry only with SQL_EDITOR_EXECUTE', () => {
    setup(['SQL_EDITOR_EXECUTE']);
    const layout = TestBed.createComponent(LayoutComponent).componentInstance;
    const item = sqlMenuItem(layout)!;

    expect(item.route).toBe('/administration/sql-editor');
    expect(layout.isItemVisible(item)).toBe(true);
  });

  it('should hide the menu entry without SQL_EDITOR_EXECUTE', () => {
    setup(['USER_READ']);
    const layout = TestBed.createComponent(LayoutComponent).componentInstance;

    expect(layout.isItemVisible(sqlMenuItem(layout)!)).toBe(false);
  });

  describe('route guard', () => {
    const route = ADMINISTRATION_ROUTES.find(r => r.path === 'sql-editor')!;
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

    it('should protect the route with actionGuard and SQL_EDITOR_EXECUTE', () => {
      expect(route.canActivate).toContain(actionGuard);
      expect(route.data).toEqual({ actions: ['SQL_EDITOR_EXECUTE'] });
    });

    it('should allow a user with SQL_EDITOR_EXECUTE', () => {
      const { result, navigate } = runGuard(['SQL_EDITOR_EXECUTE']);
      expect(result).toBe(true);
      expect(navigate).not.toHaveBeenCalled();
    });

    it('should redirect a user without it to /forbidden', () => {
      const { result, navigate } = runGuard(['USER_READ']);
      expect(result).toBe(false);
      expect(navigate).toHaveBeenCalledWith(['/forbidden']);
    });
  });
});
