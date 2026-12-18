import { RoleDto } from '../../core/api/models';

/** Role code that must always keep the role-administration permissions (UserService.definirPermissions). */
export const ADMIN_ROLE = 'ADMIN';
export const ADMIN_LOCKED = ['ROLE_MANAGE', 'USER_ROLE_ASSIGN'];

export type Draft = ReadonlyMap<number, ReadonlySet<string>>;

export interface RoleChange {
  roleId: number;
  code: string;
  permissions: string[];
  added: string[];
  removed: string[];
}

export function draftFrom(roles: readonly RoleDto[]): Map<number, Set<string>> {
  return new Map(roles.map((r) => [r.id, new Set(r.permissions)]));
}

/** Roles whose permission set differs from the server version, with the full replacement list to PUT. */
export function diffPermissions(roles: readonly RoleDto[], draft: Draft): RoleChange[] {
  const changes: RoleChange[] = [];
  for (const r of roles) {
    const next = draft.get(r.id);
    if (!next) continue;
    const before = new Set(r.permissions);
    const added = [...next].filter((p) => !before.has(p)).sort();
    const removed = [...before].filter((p) => !next.has(p)).sort();
    if (added.length || removed.length) {
      changes.push({ roleId: r.id, code: r.code, permissions: [...next].sort(), added, removed });
    }
  }
  return changes;
}

export type CellLock = 'admin' | 'not-owned' | null;

/**
 * Why a cell cannot be toggled:
 *  - 'admin': ADMIN must keep ROLE_MANAGE and USER_ROLE_ASSIGN;
 *  - 'not-owned': you can only GRANT permissions you hold (removing, or restoring one the role already had, is allowed).
 */
export function cellLock(role: RoleDto, code: string, mine: ReadonlySet<string>): CellLock {
  if (role.code === ADMIN_ROLE && ADMIN_LOCKED.includes(code)) return 'admin';
  if (!mine.has(code) && !role.permissions.includes(code)) return 'not-owned';
  return null;
}

export function toggled(draft: Draft, roleId: number, code: string, on: boolean): Map<number, Set<string>> {
  const next = new Map([...draft].map(([id, set]) => [id, new Set(set)]));
  const set = next.get(roleId) ?? new Set<string>();
  if (on) set.add(code);
  else set.delete(code);
  next.set(roleId, set);
  return next;
}
