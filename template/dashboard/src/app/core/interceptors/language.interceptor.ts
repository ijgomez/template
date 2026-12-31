import { HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { environment } from '../../../environments/environment';
import { I18nService } from '../services/i18n.service';

/**
 * Sends the language selected in the application as `Accept-Language` on API requests.
 *
 * The backend resolves localized texts (for example the detail of the audit log) in the
 * language of the request, so the user sees them in the language chosen in the UI, not in the
 * language of the browser. A header already set by the caller is kept.
 */
export const languageInterceptor: HttpInterceptorFn = (req, next) => {
  if (!req.url.startsWith(environment.apiUrl) || req.headers.has('Accept-Language')) {
    return next(req);
  }
  const language = inject(I18nService).getCurrentLanguage();
  return next(req.clone({ setHeaders: { 'Accept-Language': language } }));
};
