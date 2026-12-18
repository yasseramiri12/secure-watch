import { Routes } from '@angular/router';

export const INCIDENTS_ROUTES: Routes = [
  { path: '', loadComponent: () => import('./incidents-list.page').then((m) => m.IncidentsListPage) },
  { path: ':id', data: { breadcrumb: 'Détail' }, loadComponent: () => import('./incident-detail.page').then((m) => m.IncidentDetailPage) },
];
