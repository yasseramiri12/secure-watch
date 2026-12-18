import { InjectionToken } from '@angular/core';
import { HttpParams } from '@angular/common/http';

/**
 * Relative URL: resolved by the browser against <base href>, so the same build works
 *  - in dev   (ng serve, base "/", proxied to WildFly by proxy.conf.json), and
 *  - in prod  (served from the WAR, base "/<context-root>/").
 */
export const API_BASE_URL = new InjectionToken<string>('API_BASE_URL', {
  providedIn: 'root',
  factory: () => 'api',
});

/** Builds HttpParams, skipping null/undefined/empty values. */
export function params(values: Record<string, string | number | boolean | null | undefined>): HttpParams {
  let p = new HttpParams();
  for (const [k, v] of Object.entries(values)) {
    if (v !== null && v !== undefined && v !== '') p = p.set(k, String(v));
  }
  return p;
}
