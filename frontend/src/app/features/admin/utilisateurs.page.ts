import { Component, computed, inject, input, signal } from '@angular/core';
import { Router } from '@angular/router';
import { rxResource } from '@angular/core/rxjs-interop';
import { Observable, filter, of } from 'rxjs';
import { MatTableModule } from '@angular/material/table';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatMenuModule } from '@angular/material/menu';
import { MatSlideToggleModule } from '@angular/material/slide-toggle';
import { MatTooltipModule } from '@angular/material/tooltip';
import { MatDialog } from '@angular/material/dialog';
import { RolesApi, UtilisateursApi } from '../../core/api/admin.api';
import { RoleDto, UtilisateurDto } from '../../core/api/models';
import { AuthStore } from '../../core/auth/auth.store';
import { IfPermissionDirective } from '../../core/auth/if-permission.directive';
import { P } from '../../core/auth/permissions';
import { Notifier } from '../../core/http/notifier';
import { RefreshStore, reloadOnRefresh } from '../../core/state/refresh.store';
import { AvatarComponent } from '../../shared/avatar';
import { confirm } from '../../shared/confirm.dialog';
import { EmptyStateComponent } from '../../shared/empty-state';
import { PageHeaderComponent } from '../../shared/page-header';
import { RelativeTimePipe } from '../../shared/relative-time.pipe';
import { ServerDatePipe } from '../../shared/server-date.pipe';
import { SkeletonComponent } from '../../shared/skeleton';
import { RoleOption, openCreateUser, openEditProfile } from './utilisateur-dialogs';

type StatusFilter = 'tous' | 'actifs' | 'inactifs';

/** A role is grantable when all its permissions are held by the current user (UserService.verifierPeutAccorder). */
export function toRoleOptions(roles: readonly RoleDto[], mine: ReadonlySet<string>): RoleOption[] {
  return roles
    .map((r) => ({ code: r.code, libelle: r.libelle, description: r.description, grantable: r.permissions.every((p) => mine.has(p)) }))
    .sort((a, b) => a.code.localeCompare(b.code));
}

@Component({
  selector: 'sw-utilisateurs',
  imports: [
    MatTableModule, MatButtonModule, MatIconModule, MatFormFieldModule, MatInputModule, MatMenuModule, MatSlideToggleModule,
    MatTooltipModule, IfPermissionDirective, AvatarComponent, EmptyStateComponent, PageHeaderComponent, RelativeTimePipe,
    ServerDatePipe, SkeletonComponent,
  ],
  template: `
    <sw-page-header title="Utilisateurs" icon="group" subtitle="Comptes, rôles attribués et activation des accès à la console.">
      <button mat-flat-button *swIfPermission="P.USER_CREATE" (click)="create()"><mat-icon>person_add</mat-icon> Nouvel utilisateur</button>
    </sw-page-header>

    <div class="sw-card">
      <div class="sw-toolbar">
        <div class="sw-chip-group" role="group" aria-label="Filtrer par statut">
          <button type="button" class="sw-chip" [class.active]="statusFilter() === 'tous'" (click)="nav({ statut: null })">Tous <span class="sw-chip-count">{{ all().length }}</span></button>
          <button type="button" class="sw-chip" [class.active]="statusFilter() === 'actifs'" (click)="nav({ statut: 'actifs' })">
            <span class="sw-chip-dot" style="background: var(--sw-ok)"></span>Actifs <span class="sw-chip-count">{{ activeCount() }}</span></button>
          <button type="button" class="sw-chip" [class.active]="statusFilter() === 'inactifs'" (click)="nav({ statut: 'inactifs' })">
            <span class="sw-chip-dot" style="background: var(--sw-neutral)"></span>Désactivés <span class="sw-chip-count">{{ all().length - activeCount() }}</span></button>
        </div>
        <div class="sw-chip-group" role="group" aria-label="Filtrer par rôle">
          @for (r of roleCodes(); track r) {
            <button type="button" class="sw-chip mono-chip" [class.active]="role() === r" (click)="nav({ role: role() === r ? null : r })">{{ r }}</button>
          }
        </div>
        <span class="sw-grow"></span>
        <mat-form-field subscriptSizing="dynamic" class="search">
          <mat-icon matPrefix>search</mat-icon>
          <input matInput placeholder="Nom, identifiant, e-mail…" [value]="q() ?? ''" (input)="nav({ q: $any($event.target).value || null })" aria-label="Rechercher un utilisateur" />
          @if (q()) { <button matSuffix mat-icon-button aria-label="Effacer" (click)="nav({ q: null })"><mat-icon>close</mat-icon></button> }
        </mat-form-field>
      </div>

      @if (users.error()) {
        <sw-empty-state tone="error" icon="cloud_off" title="Impossible de charger les utilisateurs">
          <button mat-stroked-button (click)="users.reload()"><mat-icon>refresh</mat-icon> Réessayer</button>
        </sw-empty-state>
      } @else if (!users.hasValue()) {
        <sw-skeleton [rows]="6" [cols]="5" />
      } @else if (rows().length === 0) {
        <sw-empty-state icon="person_search" title="Aucun utilisateur ne correspond">
          <button mat-stroked-button (click)="nav({ q: null, role: null, statut: null })">Réinitialiser les filtres</button>
        </sw-empty-state>
      } @else {
        <table mat-table class="sw-table" [dataSource]="rows()">
          <ng-container matColumnDef="user">
            <th mat-header-cell *matHeaderCellDef>Utilisateur</th>
            <td mat-cell *matCellDef="let u" [class.dim]="!u.actif">
              <div class="user">
                <sw-avatar [name]="fullName(u)" [size]="34" />
                <div>
                  <div class="sw-cell-title">{{ fullName(u) }} @if (isSelf(u)) { <span class="you">Vous</span> }</div>
                  <div class="sw-cell-sub sw-mono">{{ u.nomUtilisateur }}</div>
                </div>
              </div>
            </td>
          </ng-container>
          <ng-container matColumnDef="email">
            <th mat-header-cell *matHeaderCellDef>E-mail</th>
            <td mat-cell *matCellDef="let u" [class.dim]="!u.actif">{{ u.email }}</td>
          </ng-container>
          <ng-container matColumnDef="roles">
            <th mat-header-cell *matHeaderCellDef>Rôles</th>
            <td mat-cell *matCellDef="let u">
              <div class="roles">
                @for (r of u.roles; track r) {
                  <span class="role">
                    {{ r }}
                    @if (canAssign() && !isSelf(u)) {
                      <button type="button" class="rm" [attr.aria-label]="'Retirer le rôle ' + r + ' à ' + u.nomUtilisateur" (click)="removeRole(u, r)"
                              [disabled]="busy().has(u.id)" matTooltip="Retirer ce rôle"><mat-icon>close</mat-icon></button>
                    }
                  </span>
                } @empty { <span class="sw-muted small">Aucun rôle</span> }
                @if (canAssign() && !isSelf(u) && addable(u).length) {
                  <button mat-icon-button class="add" [matMenuTriggerFor]="addMenu" [disabled]="busy().has(u.id)"
                          [attr.aria-label]="'Attribuer un rôle à ' + u.nomUtilisateur" matTooltip="Attribuer un rôle"><mat-icon>add</mat-icon></button>
                  <mat-menu #addMenu="matMenu">
                    @for (o of addable(u); track o.code) {
                      <button mat-menu-item (click)="addRole(u, o.code)" [disabled]="!o.grantable"
                              [matTooltip]="o.grantable ? (o.description ?? '') : 'Ce rôle accorde des permissions que vous ne possédez pas.'" matTooltipPosition="right">
                        <span class="sw-mono">{{ o.code }}</span> <span class="sw-muted">— {{ o.libelle }}</span>
                      </button>
                    }
                  </mat-menu>
                }
              </div>
              @if (isSelf(u) && canAssign()) { <div class="sw-cell-sub">Vos propres rôles ne sont pas modifiables.</div> }
            </td>
          </ng-container>
          <ng-container matColumnDef="actif">
            <th mat-header-cell *matHeaderCellDef>Accès</th>
            <td mat-cell *matCellDef="let u">
              <mat-slide-toggle [checked]="activeState(u)" [disabled]="!canUpdate() || isSelf(u) || busy().has(u.id)" (change)="setActive(u, $event.checked)"
                                [matTooltip]="isSelf(u) ? 'Vous ne pouvez pas désactiver votre propre compte.' : ''"
                                [aria-label]="(activeState(u) ? 'Désactiver ' : 'Activer ') + u.nomUtilisateur">
                <span class="state" [class.on]="activeState(u)">{{ activeState(u) ? 'Actif' : 'Désactivé' }}</span>
              </mat-slide-toggle>
            </td>
          </ng-container>
          <ng-container matColumnDef="connexion">
            <th mat-header-cell *matHeaderCellDef>Dernière connexion</th>
            <td mat-cell *matCellDef="let u">
              @if (u.derniereConnexion) { <span [matTooltip]="u.derniereConnexion | serverDate">{{ u.derniereConnexion | ago: refresh.now() }}</span> }
              @else { <span class="sw-muted">Jamais</span> }
            </td>
          </ng-container>
          <ng-container matColumnDef="actions">
            <th mat-header-cell *matHeaderCellDef></th>
            <td mat-cell *matCellDef="let u" class="actions">
              @if (canUpdate()) {
                <button mat-icon-button (click)="editProfile(u)" [attr.aria-label]="'Modifier le profil de ' + u.nomUtilisateur" matTooltip="Modifier le profil"><mat-icon>edit</mat-icon></button>
              }
            </td>
          </ng-container>
          <tr mat-header-row *matHeaderRowDef="columns"></tr>
          <tr mat-row *matRowDef="let u; columns: columns"></tr>
        </table>
      }
    </div>
  `,
  styles: `
    .search { width: 280px; max-width: 100%; }
    .search mat-icon[matPrefix] { margin: 0 4px 0 10px; color: var(--sw-muted); }
    .mono-chip { font-family: 'JetBrains Mono Variable', ui-monospace, monospace; font-size: 12px; }
    .user { display: flex; align-items: center; gap: 12px; }
    .you { font-size: 10.5px; font-weight: 600; padding: 1px 6px; border-radius: 4px; margin-left: 6px; vertical-align: middle;
      color: var(--sw-accent); background: var(--sw-accent-soft); }
    .dim { opacity: .55; }
    .roles { display: flex; flex-wrap: wrap; gap: 6px; align-items: center; }
    .role { display: inline-flex; align-items: center; gap: 2px; height: 24px; padding: 0 4px 0 8px; border-radius: 6px; font-size: 11.5px; font-weight: 600;
      font-family: 'JetBrains Mono Variable', ui-monospace, monospace; color: var(--sw-text); background: var(--sw-surface-3); border: 1px solid var(--sw-border-strong); }
    .role:not(:has(.rm)) { padding-right: 8px; }
    .rm { display: grid; place-items: center; width: 18px; height: 18px; padding: 0; border: 0; border-radius: 4px; background: none; color: var(--sw-muted); cursor: pointer; }
    .rm:hover { color: var(--sw-crit); background: var(--sw-crit-bg); }
    .rm mat-icon { font-size: 14px; width: 14px; height: 14px; }
    .add { --mat-icon-button-state-layer-size: 28px; width: 28px; height: 28px; padding: 2px; }
    .add mat-icon { font-size: 18px; width: 18px; height: 18px; }
    .small { font-size: 12px; }
    .state { font-size: 12px; color: var(--sw-muted); margin-left: 4px; }
    .state.on { color: var(--sw-ok); }
    .actions { text-align: right; }
  `,
})
export class UtilisateursPage {
  readonly q = input<string>();
  readonly role = input<string>();
  readonly statut = input<string>();

  protected readonly P = P;
  private readonly api = inject(UtilisateursApi);
  private readonly rolesApi = inject(RolesApi);
  private readonly auth = inject(AuthStore);
  private readonly router = inject(Router);
  private readonly dialog = inject(MatDialog);
  private readonly notifier = inject(Notifier);
  protected readonly refresh = inject(RefreshStore);
  protected readonly columns = ['user', 'email', 'roles', 'actif', 'connexion', 'actions'];

  protected readonly canUpdate = computed(() => this.auth.has(P.USER_UPDATE));
  protected readonly canAssign = computed(() => this.auth.has(P.USER_ROLE_ASSIGN));

  protected readonly users = rxResource({ stream: () => this.api.list() });
  private readonly roles = rxResource({
    params: () => this.auth.has(P.ROLE_READ),
    stream: ({ params }) => (params ? this.rolesApi.list() : of(null)),
  });
  /** Role options; without ROLE_READ, codes seen on users are offered and the server decides. */
  protected readonly roleOptions = computed<RoleOption[]>(() => {
    const roles = this.roles.value();
    if (roles) return toRoleOptions(roles, this.auth.permissions());
    const codes = new Set((this.users.value() ?? []).flatMap((u) => u.roles));
    return [...codes].sort().map((code) => ({ code, libelle: code, description: null, grantable: true }));
  });
  protected readonly roleCodes = computed(() => this.roleOptions().map((r) => r.code));

  /** Ids with a request in flight; optimistic `actif` values. */
  protected readonly busy = signal(new Set<number>());
  private readonly optimisticActive = signal(new Map<number, boolean>());

  protected readonly all = computed(() => this.users.value() ?? []);
  protected readonly activeCount = computed(() => this.all().filter((u) => this.activeState(u)).length);
  protected readonly statusFilter = computed<StatusFilter>(() =>
    this.statut() === 'actifs' || this.statut() === 'inactifs' ? (this.statut() as StatusFilter) : 'tous',
  );
  protected readonly rows = computed(() => {
    const q = (this.q() ?? '').trim().toLowerCase();
    const role = this.role();
    const st = this.statusFilter();
    return this.all()
      .filter((u) => (st === 'tous' ? true : st === 'actifs' ? this.activeState(u) : !this.activeState(u)))
      .filter((u) => !role || u.roles.includes(role))
      .filter((u) => !q || [u.nomUtilisateur, u.nom, u.prenom, u.email].some((v) => v?.toLowerCase().includes(q)))
      .sort((a, b) => a.nomUtilisateur.localeCompare(b.nomUtilisateur));
  });

  constructor() {
    reloadOnRefresh(this.users, this.roles);
  }

  protected fullName(u: UtilisateurDto): string {
    return [u.prenom, u.nom].filter(Boolean).join(' ') || u.nomUtilisateur;
  }

  protected isSelf(u: UtilisateurDto): boolean {
    return u.id === this.auth.user()?.id;
  }

  protected activeState(u: UtilisateurDto): boolean {
    return this.optimisticActive().get(u.id) ?? u.actif;
  }

  protected addable(u: UtilisateurDto): RoleOption[] {
    return this.roleOptions().filter((o) => !u.roles.includes(o.code));
  }

  protected nav(params: Record<string, string | null>): void {
    void this.router.navigate([], { queryParams: params, queryParamsHandling: 'merge', replaceUrl: true });
  }

  protected create(): void {
    const users = this.all();
    openCreateUser(this.dialog, {
      roles: this.roleOptions(),
      existingUsernames: users.map((u) => u.nomUtilisateur),
      existingEmails: users.map((u) => u.email),
    })
      .afterClosed()
      .subscribe((u) => {
        if (!u) return;
        this.notifier.success(`Compte « ${u.nomUtilisateur} » créé.`, 'Utilisateur créé');
        this.users.reload();
      });
  }

  protected editProfile(u: UtilisateurDto): void {
    openEditProfile(this.dialog, { user: u, existingEmails: this.all().filter((x) => x.id !== u.id).map((x) => x.email) })
      .afterClosed()
      .subscribe(async (saved) => {
        if (!saved) return;
        this.notifier.success(`Profil de « ${saved.nomUtilisateur} » mis à jour.`);
        this.users.update((list) => list?.map((x) => (x.id === saved.id ? saved : x)));
        if (this.isSelf(saved)) await this.auth.reloadUser();
      });
  }

  protected setActive(u: UtilisateurDto, actif: boolean): void {
    this.optimisticActive.update((m) => new Map(m).set(u.id, actif));
    const run = () =>
      this.track(u.id, this.api.setActive(u.id, actif), () => {
        this.users.update((list) => list?.map((x) => (x.id === u.id ? { ...x, actif } : x)));
        this.notifier.success(`« ${u.nomUtilisateur} » ${actif ? 'réactivé' : 'désactivé'}.`);
      });
    if (actif) {
      run();
      return;
    }
    confirm(this.dialog, {
      title: `Désactiver « ${u.nomUtilisateur} » ?`,
      message: 'Le compte ne pourra plus se connecter ; ses sessions en cours seront refusées dès leur prochain appel.',
      confirm: 'Désactiver',
      danger: true,
      icon: 'person_off',
    }).subscribe((ok) => (ok ? run() : this.clearOptimistic(u.id)));
  }

  protected addRole(u: UtilisateurDto, code: string): void {
    this.track(u.id, this.api.assignRole(u.id, code), () => {
      this.users.update((list) => list?.map((x) => (x.id === u.id ? { ...x, roles: [...x.roles, code].sort() } : x)));
      this.notifier.success(`Rôle ${code} attribué à « ${u.nomUtilisateur} ».`);
    });
  }

  protected removeRole(u: UtilisateurDto, code: string): void {
    confirm(this.dialog, {
      title: `Retirer le rôle ${code} ?`,
      message: `« ${u.nomUtilisateur} » perdra les permissions apportées par ce rôle.`,
      confirm: 'Retirer',
      danger: true,
      icon: 'remove_moderator',
    })
      .pipe(filter(Boolean))
      .subscribe(() =>
        this.track(u.id, this.api.removeRole(u.id, code), () => {
          this.users.update((list) => list?.map((x) => (x.id === u.id ? { ...x, roles: x.roles.filter((r) => r !== code) } : x)));
          this.notifier.success(`Rôle ${code} retiré à « ${u.nomUtilisateur} ».`);
        }),
      );
  }

  /** Runs a mutation for one row; on error the interceptor toasts the server's message and the row is resynchronised. */
  private track(id: number, call: Observable<void>, done: () => void): void {
    this.busy.update((s) => new Set(s).add(id));
    call.subscribe({
      next: () => {
        this.unbusy(id);
        this.clearOptimistic(id);
        done();
      },
      error: () => {
        this.unbusy(id);
        this.clearOptimistic(id);
        this.users.reload();
      },
    });
  }

  private unbusy(id: number): void {
    this.busy.update((s) => {
      const n = new Set(s);
      n.delete(id);
      return n;
    });
  }

  private clearOptimistic(id: number): void {
    this.optimisticActive.update((m) => {
      const n = new Map(m);
      n.delete(id);
      return n;
    });
  }
}
