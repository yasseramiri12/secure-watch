import { Routes } from '@angular/router';
import { anonymousGuard, authGuard, permissionGuard } from './core/auth/guards';
import { P } from './core/auth/permissions';

const SUPERVISION = 'Supervision';
const DETECTION = 'Détection & Infra';
const ADMIN = 'Administration';

/**
 * Every feature is lazy-loaded (one JS chunk per screen) and protected twice:
 *   1. here, by canMatch guards (UX: no screen the user cannot use), and
 *   2. on the server, by @RequirePermission (security: the real enforcement).
 * `data.section` / `data.breadcrumb` feed the topbar breadcrumb (BreadcrumbStore).
 */
export const routes: Routes = [
  {
    path: 'login',
    canMatch: [anonymousGuard],
    title: 'Connexion · SecureWatch',
    loadComponent: () => import('./features/auth/login.page').then((m) => m.LoginPage),
  },
  {
    path: '',
    canMatch: [authGuard],
    loadComponent: () => import('./layout/shell').then((m) => m.Shell),
    children: [
      { path: '', pathMatch: 'full', redirectTo: 'tableau-de-bord' },
      {
        path: 'tableau-de-bord',
        title: 'Tableau de bord · SecureWatch',
        data: { section: SUPERVISION, breadcrumb: 'Tableau de bord' },
        loadComponent: () => import('./features/dashboard/dashboard.page').then((m) => m.DashboardPage),
      },
      {
        path: 'alertes',
        canMatch: [permissionGuard(P.ALERT_READ)],
        title: 'Alertes · SecureWatch',
        data: { section: SUPERVISION, breadcrumb: 'Alertes' },
        loadChildren: () => import('./features/alertes/alertes.routes').then((m) => m.ALERTES_ROUTES),
      },
      {
        path: 'incidents',
        canMatch: [permissionGuard(P.INCIDENT_READ)],
        title: 'Incidents · SecureWatch',
        data: { section: SUPERVISION, breadcrumb: 'Incidents' },
        loadChildren: () => import('./features/incidents/incidents.routes').then((m) => m.INCIDENTS_ROUTES),
      },
      {
        path: 'journaux',
        canMatch: [permissionGuard(P.LOG_READ)],
        title: 'Journaux Graylog · SecureWatch',
        data: { section: SUPERVISION, breadcrumb: 'Journaux Graylog' },
        loadComponent: () => import('./features/logs/logs.page').then((m) => m.LogsPage),
      },
      {
        path: 'regles',
        canMatch: [permissionGuard(P.RULE_READ)],
        title: 'Règles de détection · SecureWatch',
        data: { section: DETECTION, breadcrumb: 'Règles de détection' },
        loadComponent: () => import('./features/regles/regles.page').then((m) => m.ReglesPage),
      },
      {
        path: 'systemes',
        canMatch: [permissionGuard(P.SYSTEM_READ)],
        title: 'Systèmes surveillés · SecureWatch',
        data: { section: DETECTION, breadcrumb: 'Systèmes surveillés' },
        loadComponent: () => import('./features/systemes/systemes.page').then((m) => m.SystemesPage),
      },
      {
        path: 'profil',
        title: 'Mon profil · SecureWatch',
        data: { breadcrumb: 'Mon profil' },
        loadComponent: () => import('./features/profil/profil.page').then((m) => m.ProfilPage),
      },
      {
        path: 'admin/utilisateurs',
        canMatch: [permissionGuard(P.USER_READ)],
        title: 'Utilisateurs · SecureWatch',
        data: { section: ADMIN, breadcrumb: 'Utilisateurs' },
        loadComponent: () => import('./features/admin/utilisateurs.page').then((m) => m.UtilisateursPage),
      },
      {
        path: 'admin/roles',
        canMatch: [permissionGuard(P.ROLE_READ)],
        title: 'Rôles & permissions · SecureWatch',
        data: { section: ADMIN, breadcrumb: 'Rôles & permissions' },
        loadComponent: () => import('./features/admin/roles.page').then((m) => m.RolesPage),
      },
      {
        path: 'acces-refuse',
        title: 'Accès refusé · SecureWatch',
        data: { breadcrumb: 'Accès refusé' },
        loadComponent: () => import('./layout/forbidden.page').then((m) => m.ForbiddenPage),
      },
    ],
  },
  { path: '**', redirectTo: '' },
];
