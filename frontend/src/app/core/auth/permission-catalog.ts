import { PermissionDto } from '../api/models';

/**
 * Display metadata for the permission categories seeded by DonneesInitiales.
 * The roles screen uses the live /api/permissions catalogue; this map only supplies
 * French labels and icons, plus a fallback for users without PERMISSION_READ.
 */
export const CATEGORIES: Record<string, { label: string; icon: string; order: number }> = {
  UTILISATEUR: { label: 'Utilisateurs', icon: 'group', order: 1 },
  ROLE: { label: 'Rôles & permissions', icon: 'admin_panel_settings', order: 2 },
  SYSTEME: { label: 'Systèmes surveillés', icon: 'dns', order: 3 },
  LOG: { label: 'Journaux', icon: 'manage_search', order: 4 },
  ALERTE: { label: 'Alertes', icon: 'notifications_active', order: 5 },
  INCIDENT: { label: 'Incidents', icon: 'local_fire_department', order: 6 },
  REGLE: { label: 'Règles de détection', icon: 'rule', order: 7 },
  STATISTIQUE: { label: 'Statistiques', icon: 'monitoring', order: 8 },
};

export function categoryInfo(code: string): { label: string; icon: string; order: number } {
  return CATEGORIES[code] ?? { label: code, icon: 'key', order: 99 };
}

/** Category of a permission code when the catalogue is not readable (USER_READ -> UTILISATEUR…). */
export function categoryOfCode(code: string): string {
  const prefix = code.split('_')[0];
  return (
    { USER: 'UTILISATEUR', ROLE: 'ROLE', PERMISSION: 'ROLE', SYSTEM: 'SYSTEME', LOG: 'LOG', ALERT: 'ALERTE', INCIDENT: 'INCIDENT',
      RULE: 'REGLE', STATS: 'STATISTIQUE' } as Record<string, string>
  )[prefix] ?? 'AUTRE';
}

export interface PermissionGroup<T> {
  categorie: string;
  label: string;
  icon: string;
  items: T[];
}

/** Groups permissions by category, in a stable functional order. */
export function groupPermissions<T>(items: readonly T[], categoryOf: (item: T) => string, codeOf: (item: T) => string): PermissionGroup<T>[] {
  const map = new Map<string, T[]>();
  for (const it of items) {
    const c = categoryOf(it);
    map.set(c, [...(map.get(c) ?? []), it]);
  }
  return [...map]
    .map(([categorie, list]) => ({
      categorie,
      ...categoryInfo(categorie),
      items: [...list].sort((a, b) => codeOf(a).localeCompare(codeOf(b))),
    }))
    .sort((a, b) => categoryInfo(a.categorie).order - categoryInfo(b.categorie).order || a.label.localeCompare(b.label))
    .map(({ categorie, label, icon, items }) => ({ categorie, label, icon, items }));
}

export function groupPermissionDtos(perms: readonly PermissionDto[]): PermissionGroup<PermissionDto>[] {
  return groupPermissions(perms, (p) => p.categorie, (p) => p.code);
}
