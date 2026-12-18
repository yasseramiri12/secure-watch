import { inject } from '@angular/core';
import { CanMatchFn, Router } from '@angular/router';
import { AuthStore } from './auth.store';
import { Permission } from './permissions';

/** Blocks every authenticated area when there is no session. */
export const authGuard: CanMatchFn = (_route, segments) => {
  const auth = inject(AuthStore);
  if (auth.isAuthenticated()) return true;
  const retour = '/' + segments.map((s) => s.path).join('/');
  return inject(Router).createUrlTree(['/login'], { queryParams: { retour } });
};

/** Route-level RBAC. Usage: canMatch: [permissionGuard(P.INCIDENT_READ)] */
export function permissionGuard(...required: Permission[]): CanMatchFn {
  return () => {
    const auth = inject(AuthStore);
    return auth.has(...required) || inject(Router).createUrlTree(['/acces-refuse']);
  };
}

/** Keeps an authenticated user away from /login. */
export const anonymousGuard: CanMatchFn = () =>
  !inject(AuthStore).isAuthenticated() || inject(Router).createUrlTree(['/']);
