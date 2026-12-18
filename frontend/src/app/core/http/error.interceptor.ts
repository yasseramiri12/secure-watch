import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { catchError, throwError } from 'rxjs';
import { AuthStore } from '../auth/auth.store';
import { Notifier } from './notifier';
import { ErreurDto } from '../api/models';
import { SILENT_ERRORS } from './http-context';

export class ApiError extends Error {
  constructor(
    readonly status: number,
    message: string,
  ) {
    super(message);
  }
}

/** Maps ApiExceptionMapper's ErreurDto (and transport errors) to a user-facing message. */
export function toApiError(err: HttpErrorResponse): ApiError {
  const body = err.error as Partial<ErreurDto> | null;
  if (body && typeof body === 'object' && typeof body.message === 'string' && body.message) {
    return new ApiError(err.status, body.message);
  }
  const fallback: Record<number, string> = {
    0: 'Serveur SecureWatch injoignable.',
    401: 'Session expirée, veuillez vous reconnecter.',
    403: 'Permission insuffisante.',
    404: 'Ressource introuvable.',
    409: 'Conflit avec l’état actuel de la ressource.',
    502: 'Graylog est indisponible.',
  };
  return new ApiError(err.status, fallback[err.status] ?? 'Erreur interne du serveur.');
}

export const errorInterceptor: HttpInterceptorFn = (req, next) => {
  const auth = inject(AuthStore);
  const notifier = inject(Notifier);
  return next(req).pipe(
    catchError((err: unknown) => {
      if (!(err instanceof HttpErrorResponse)) return throwError(() => err);
      const apiError = toApiError(err);
      const isLogin = req.url.endsWith('/auth/login');
      if (err.status === 401 && !isLogin && auth.isAuthenticated()) {
        auth.logout('expiree');
      } else if (!req.context.get(SILENT_ERRORS)) {
        notifier.error(apiError.message);
      }
      return throwError(() => apiError);
    }),
  );
};
