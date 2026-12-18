import { P, Permission } from '../core/auth/permissions';

export type NavBadge = 'criticalAlerts' | 'activeIncidents';

export interface NavItem {
  path: string;
  label: string;
  icon: string;
  permission?: Permission;
  badge?: NavBadge;
}

export interface NavGroup {
  label: string;
  items: NavItem[];
}

/** Sidebar structure. Items are filtered by permission; empty groups are hidden. */
export const NAV_GROUPS: NavGroup[] = [
  {
    label: 'Supervision',
    items: [
      { path: '/tableau-de-bord', label: 'Tableau de bord', icon: 'space_dashboard' },
      { path: '/alertes', label: 'Alertes', icon: 'notifications_active', permission: P.ALERT_READ, badge: 'criticalAlerts' },
      { path: '/incidents', label: 'Incidents', icon: 'local_fire_department', permission: P.INCIDENT_READ, badge: 'activeIncidents' },
      { path: '/journaux', label: 'Journaux Graylog', icon: 'manage_search', permission: P.LOG_READ },
    ],
  },
  {
    label: 'Détection & Infra',
    items: [
      { path: '/regles', label: 'Règles de détection', icon: 'rule', permission: P.RULE_READ },
      { path: '/systemes', label: 'Systèmes surveillés', icon: 'dns', permission: P.SYSTEM_READ },
    ],
  },
  {
    label: 'Administration',
    items: [
      { path: '/admin/utilisateurs', label: 'Utilisateurs', icon: 'group', permission: P.USER_READ },
      { path: '/admin/roles', label: 'Rôles & permissions', icon: 'admin_panel_settings', permission: P.ROLE_READ },
    ],
  },
];
