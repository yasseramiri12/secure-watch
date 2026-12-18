import { HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { API_BASE_URL } from '../api/api-base';
import { AuthStore } from './auth.store';

/** Attaches "Authorization: Bearer <jwt>" to API calls only (never to third-party URLs). */
export const authInterceptor: HttpInterceptorFn = (req, next) => {
  const base = inject(API_BASE_URL);
  const token = inject(AuthStore).token();
  const isApi = req.url === base || req.url.startsWith(`${base}/`);
  if (!token || !isApi || req.url.endsWith('/auth/login')) return next(req);
  return next(req.clone({ setHeaders: { Authorization: `Bearer ${token}` } }));
};
