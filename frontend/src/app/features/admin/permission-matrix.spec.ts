import { RoleDto } from '../../core/api/models';
import { categoryOfCode, groupPermissions } from '../../core/auth/permission-catalog';
import { cellLock, diffPermissions, draftFrom, toggled } from './permission-matrix';
import { toRoleOptions } from './utilisateurs.page';

const role = (id: number, code: string, permissions: string[], roleSysteme = true): RoleDto => ({
  id, code, libelle: code, description: null, roleSysteme, permissions,
});

describe('permission matrix', () => {
  const roles = [role(1, 'ADMIN', ['ROLE_MANAGE', 'USER_ROLE_ASSIGN', 'USER_READ']), role(2, 'VIEWER', ['ALERT_READ'])];

  it('diffPermissions returns only changed roles with a full sorted replacement list', () => {
    let d = draftFrom(roles);
    expect(diffPermissions(roles, d)).toEqual([]);
    d = toggled(d, 2, 'INCIDENT_READ', true);
    d = toggled(d, 2, 'ALERT_READ', false);
    d = toggled(d, 2, 'ALERT_READ', true); // back to the original value: not a change
    expect(diffPermissions(roles, d)).toEqual([
      { roleId: 2, code: 'VIEWER', permissions: ['ALERT_READ', 'INCIDENT_READ'], added: ['INCIDENT_READ'], removed: [] },
    ]);
  });

  it('toggled never mutates the previous draft', () => {
    const d = draftFrom(roles);
    toggled(d, 1, 'USER_READ', false);
    expect(d.get(1)?.has('USER_READ')).toBe(true);
  });

  it('cellLock enforces the ADMIN invariant and the "grant only what you hold" rule', () => {
    const mine = new Set(['ALERT_READ', 'ROLE_MANAGE']);
    expect(cellLock(roles[0], 'ROLE_MANAGE', mine)).toBe('admin');
    expect(cellLock(roles[0], 'USER_ROLE_ASSIGN', mine)).toBe('admin');
    expect(cellLock(roles[1], 'STATS_READ', mine)).toBe('not-owned');
    expect(cellLock(roles[1], 'ALERT_READ', mine)).toBeNull();
    // A permission the role already has can be removed (and restored) even if I do not hold it.
    expect(cellLock(roles[0], 'USER_READ', mine)).toBeNull();
  });

  it('toRoleOptions flags roles that would grant permissions I do not hold', () => {
    const opts = toRoleOptions(roles, new Set(['ALERT_READ']));
    expect(opts.map((o) => [o.code, o.grantable])).toEqual([
      ['ADMIN', false],
      ['VIEWER', true],
    ]);
  });

  it('groups permission codes by functional category', () => {
    const codes = ['RULE_READ', 'USER_READ', 'PERMISSION_READ', 'ROLE_READ', 'ALERT_READ', 'USER_CREATE'];
    const groups = groupPermissions(codes, categoryOfCode, (c) => c);
    expect(groups.map((g) => [g.categorie, g.items])).toEqual([
      ['UTILISATEUR', ['USER_CREATE', 'USER_READ']],
      ['ROLE', ['PERMISSION_READ', 'ROLE_READ']],
      ['ALERTE', ['ALERT_READ']],
      ['REGLE', ['RULE_READ']],
    ]);
  });
});
