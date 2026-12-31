import { ApplicationConfig, inject, isDevMode, provideAppInitializer, provideBrowserGlobalErrorListeners } from '@angular/core';
import { provideRouter } from '@angular/router';
import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { provideServiceWorker } from '@angular/service-worker';
import { provideTranslateService } from '@ngx-translate/core';
import { provideTranslateHttpLoader } from '@ngx-translate/http-loader';
import { lastValueFrom } from 'rxjs';

import { routes } from './app.routes';
import { authInterceptor } from './core/interceptors/auth.interceptor';
import { languageInterceptor } from './core/interceptors/language.interceptor';
import { AuthService } from './core/services/auth.service';
import { I18nService } from './core/services/i18n.service';

/**
 * Application initializer that attempts to restore the user session on startup.
 * If a valid refresh token cookie exists, a new access token is obtained silently.
 * This prevents forcing the user to re-login after page reload or browser restart.
 */
function initializeAuth(): Promise<void> {
  const authService = inject(AuthService);
  return lastValueFrom(authService.tryRestoreSession()).then(() => undefined);
}

/**
 * Instantiates I18nService at startup so the saved (or browser) language and
 * `<html lang>` are applied on every entry route, not only when the login page is shown.
 */
function initializeLanguage(): void {
  inject(I18nService);
}

export const appConfig: ApplicationConfig = {
  providers: [
    provideBrowserGlobalErrorListeners(),
    provideRouter(routes),
    provideHttpClient(withInterceptors([languageInterceptor, authInterceptor])),
    provideTranslateService({
      lang: 'en',
      fallbackLang: 'en',
    }),
    provideTranslateHttpLoader({
      prefix: './assets/i18n/',
      suffix: '.json',
    }),
    provideServiceWorker('ngsw-worker.js', {
      enabled: !isDevMode(),
      registrationStrategy: 'registerWhenStable:30000',
    }),
    provideAppInitializer(initializeLanguage),
    provideAppInitializer(initializeAuth),
  ],
};
