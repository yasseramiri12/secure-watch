import { Component, computed, inject, linkedSignal, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { concatMap, filter, from, of, switchMap, toArray } from 'rxjs';
import { MatButtonModule } from '@angular/material/button';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MatIconModule } from '@angular/material/icon';
import { MatTooltipModule } from '@angular/material/tooltip';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatDialog } from '@angular/material/dialog';
import { PermissionsApi, RolesApi, UtilisateursApi } from '../../core/api/admin.api';
import { PermissionDto, RoleDto } from '../../core/api/models';
import { AuthStore } from '../../core/auth/auth.store';
import { IfPermissionDirective } from '../../core/auth/if-permission.directive';
import { P } from '../../core/auth/permissions';
import { categoryOfCode, groupPermissionDtos } from '../../core/auth/permission-catalog';
import { ApiError } from '../../core/http/error.interceptor';
import { silent } from '../../core/http/http-context';
import { Notifier } from '../../core/http/notifier';
import { reloadOnRefresh } from '../../core/state/refresh.store';
import { confirm } from '../../shared/confirm.dialog';
import { EmptyStateComponent } from '../../shared/empty-state';
import { PageHeaderComponent } from '../../shared/page-header';
import { SkeletonComponent } from '../../shared/skeleton';
import { Draft, cellLock, diffPermissions, draftFrom, toggled } from './permission-matrix';
import { openRoleForm } from './role-form.dialog';

@Component({
  selector: 'sw-roles',
  imports: [
    MatButtonModule, MatCheckboxModule, MatIconModule, MatTooltipModule, MatProgressSpinnerModule, IfPermissionDirective,
    EmptyStateComponent, PageHeaderComponent, SkeletonComponent,
  ],
  templateUrl: './roles.page.html',
  styleUrl: './roles.page.scss',
})
export class RolesPage {
  protected readonly P = P;
  private readonly rolesApi = inject(RolesApi);
  private readonly permissionsApi = inject(PermissionsApi);
  private readonly usersApi = inject(UtilisateursApi);
  protected readonly auth = inject(AuthStore);
  private readonly dialog = inject(MatDialog);
  private readonly notifier = inject(Notifier);

  protected readonly canManage = computed(() => this.auth.has(P.ROLE_MANAGE));

  protected readonly roles = rxResource({ stream: () => this.rolesApi.list() });
  private readonly catalogue = rxResource({
    params: () => this.auth.has(P.PERMISSION_READ),
    stream: ({ params }) => (params ? this.permissionsApi.list() : of(null)),
  });
  /** Users per role (only with USER_READ): a role still assigned cannot be deleted. */
  private readonly users = rxResource({
    params: () => this.auth.has(P.USER_READ),
    stream: ({ params }) => (params ? this.usersApi.list() : of(null)),
  });

  protected readonly sortedRoles = computed(() =>
    [...(this.roles.value() ?? [])].sort((a, b) => Number(b.roleSysteme) - Number(a.roleSysteme) || a.code.localeCompare(b.code)),
  );
  protected readonly userCount = computed(() => {
    const users = this.users.value();
    if (!users) return null;
    const counts = new Map<string, number>();
    for (const u of users) for (const r of u.roles) counts.set(r, (counts.get(r) ?? 0) + 1);
    return counts;
  });

  /** Live catalogue; without PERMISSION_READ, rebuilt from the codes the roles carry. */
  protected readonly groups = computed(() => {
    const cat = this.catalogue.value();
    if (cat) return groupPermissionDtos(cat);
    const codes = new Set((this.roles.value() ?? []).flatMap((r) => r.permissions));
    const synthetic: PermissionDto[] = [...codes].map((code, i) => ({ id: -i - 1, code, description: code, categorie: categoryOfCode(code) }));
    return groupPermissionDtos(synthetic);
  });

  /** Editable copy of every role's permissions, reset whenever the server list changes. */
  protected readonly draft = linkedSignal<Draft>(() => draftFrom(this.roles.value() ?? []));
  protected readonly changes = computed(() => diffPermissions(this.roles.value() ?? [], this.draft()));
  protected readonly changedCells = computed(() => {
    const s = new Set<string>();
    for (const c of this.changes()) for (const p of [...c.added, ...c.removed]) s.add(`${c.roleId}:${p}`);
    return s;
  });
  protected readonly changeCount = computed(() => this.changedCells().size);
  protected readonly saving = signal(false);
  protected readonly saveError = signal<string | null>(null);

  constructor() {
    // Do not overwrite unsaved matrix edits with a background refresh.
    reloadOnRefresh(this.users);
  }

  protected has(roleId: number, code: string): boolean {
    return this.draft().get(roleId)?.has(code) ?? false;
  }

  protected lock(role: RoleDto, code: string) {
    return cellLock(role, code, this.auth.permissions());
  }

  protected toggle(role: RoleDto, code: string, on: boolean): void {
    this.draft.set(toggled(this.draft(), role.id, code, on));
  }

  /** Category header checkbox: all / none for one role (locked cells are left untouched). */
  protected categoryState(role: RoleDto, codes: string[]): 'all' | 'some' | 'none' {
    const n = codes.filter((c) => this.has(role.id, c)).length;
    return n === 0 ? 'none' : n === codes.length ? 'all' : 'some';
  }

  protected toggleCategory(role: RoleDto, codes: string[], on: boolean): void {
    let d = this.draft();
    for (const c of codes) if (!this.lock(role, c)) d = toggled(d, role.id, c, on);
    this.draft.set(d);
  }

  protected codesOf(items: PermissionDto[]): string[] {
    return items.map((p) => p.code);
  }

  protected discard(): void {
    this.draft.set(draftFrom(this.roles.value() ?? []));
    this.saveError.set(null);
  }

  /** PUT /roles/{id}/permissions role by role (sequential: the first refusal stops the batch). */
  protected save(): void {
    const changes = this.changes();
    if (!changes.length || this.saving()) return;
    this.saving.set(true);
    this.saveError.set(null);
    from(changes)
      .pipe(
        concatMap((c) => this.rolesApi.setPermissions(c.roleId, c.permissions, silent())),
        toArray(),
      )
      .subscribe({
        next: async () => {
          this.saving.set(false);
          this.notifier.success(`${changes.length} rôle(s) mis à jour : ${changes.map((c) => c.code).join(', ')}.`, 'Permissions enregistrées');
          this.roles.reload();
          await this.auth.reloadPermissions();
        },
        error: (e: unknown) => {
          this.saving.set(false);
          this.saveError.set(e instanceof ApiError ? e.message : 'Enregistrement impossible.');
          // Some roles may already be saved: resync with the server, keeping the error visible.
          this.roles.reload();
        },
      });
  }

  protected create(): void {
    openRoleForm(this.dialog, { role: null, existingCodes: (this.roles.value() ?? []).map((r) => r.code) })
      .afterClosed()
      .subscribe((r) => {
        if (!r) return;
        this.notifier.success(`Rôle ${r.code} créé. Attribuez-lui des permissions dans la matrice.`);
        this.roles.reload();
      });
  }

  protected edit(role: RoleDto): void {
    openRoleForm(this.dialog, { role, existingCodes: [] })
      .afterClosed()
      .subscribe((r) => {
        if (!r) return;
        this.notifier.success(`Rôle ${r.code} mis à jour.`);
        this.roles.update((list) => list?.map((x) => (x.id === r.id ? { ...x, libelle: r.libelle, description: r.description } : x)));
      });
  }

  protected remove(role: RoleDto): void {
    confirm(this.dialog, {
      title: `Supprimer le rôle ${role.code} ?`,
      message: 'Cette action est définitive. Un rôle encore attribué à des utilisateurs ne peut pas être supprimé.',
      confirm: 'Supprimer',
      danger: true,
      icon: 'delete',
    })
      .pipe(filter(Boolean), switchMap(() => this.rolesApi.delete(role.id)))
      .subscribe({
        next: () => {
          this.notifier.success(`Rôle ${role.code} supprimé.`);
          this.roles.reload();
        },
      });
  }
}
