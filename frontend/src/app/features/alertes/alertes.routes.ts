import { Routes } from '@angular/router';

export const ALERTES_ROUTES: Routes = [
  { path: '', loadComponent: () => import('./alertes-list.page').then((m) => m.AlertesListPage) },
  { path: ':id', data: { breadcrumb: 'Détail' }, loadComponent: () => import('./alerte-detail.page').then((m) => m.AlerteDetailPage) },
];
