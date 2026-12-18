import { Component, computed, inject, input, signal } from '@angular/core';
import { Router } from '@angular/router';
import { rxResource } from '@angular/core/rxjs-interop';
import { filter, switchMap } from 'rxjs';
import { MatTableModule } from '@angular/material/table';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSlideToggleModule } from '@angular/material/slide-toggle';
import { MatTooltipModule } from '@angular/material/tooltip';
import { MatMenuModule } from '@angular/material/menu';
import { MatDialog } from '@angular/material/dialog';
import { ReglesApi } from '../../core/api/referentiel.api';
import { RegleDetectionDto } from '../../core/api/models';
import { AuthStore } from '../../core/auth/auth.store';
import { IfPermissionDirective } from '../../core/auth/if-permission.directive';
import { P } from '../../core/auth/permissions';
import { Notifier } from '../../core/http/notifier';
import { RefreshStore, reloadOnRefresh } from '../../core/state/refresh.store';
import { BadgeComponent, enumLabel } from '../../shared/badges';
import { confirm } from '../../shared/confirm.dialog';
import { EmptyStateComponent } from '../../shared/empty-state';
import { PageHeaderComponent } from '../../shared/page-header';
import { RelativeTimePipe } from '../../shared/relative-time.pipe';
import { ServerDatePipe } from '../../shared/server-date.pipe';
import { SkeletonComponent } from '../../shared/skeleton';
import { humanDuration, openRegleForm } from './regle-form.dialog';

type ActiveFilter = 'toutes' | 'actives' | 'inactives';

@Component({
  selector: 'sw-regles',
  imports: [
    MatTableModule, MatButtonModule, MatIconModule, MatFormFieldModule, MatInputModule, MatSlideToggleModule, MatTooltipModule,
    MatMenuModule, IfPermissionDirective, BadgeComponent, EmptyStateComponent, PageHeaderComponent, RelativeTimePipe,
    ServerDatePipe, SkeletonComponent,
  ],
  template: `
    <sw-page-header title="Règles de détection" icon="rule"
                    subtitle="Corrélation des événements Graylog : critère, seuil d’occurrences et fenêtre glissante.">
      <button mat-flat-button *swIfPermission="P.RULE_CREATE" (click)="edit(null)"><mat-icon>add</mat-icon> Nouvelle règle</button>
    </sw-page-header>

    <div class="sw-card">
      <div class="sw-toolbar">
        <div class="sw-chip-group" role="group" aria-label="Filtrer par état">
          <button type="button" class="sw-chip" [class.active]="activeFilter() === 'toutes'" (click)="setFilter('toutes')">
            Toutes <span class="sw-chip-count">{{ all().length }}</span></button>
          <button type="button" class="sw-chip" [class.active]="activeFilter() === 'actives'" (click)="setFilter('actives')">
            <span class="sw-chip-dot" style="background: var(--sw-ok)"></span>Actives <span class="sw-chip-count">{{ activeCount() }}</span></button>
          <button type="button" class="sw-chip" [class.active]="activeFilter() === 'inactives'" (click)="setFilter('inactives')">
            <span class="sw-chip-dot" style="background: var(--sw-neutral)"></span>Inactives <span class="sw-chip-count">{{ all().length - activeCount() }}</span></button>
        </div>
        <span class="sw-grow"></span>
        <mat-form-field subscriptSizing="dynamic" class="search">
          <mat-icon matPrefix>search</mat-icon>
          <input matInput placeholder="Nom, critère, description…" [value]="q() ?? ''" (input)="setQuery($any($event.target).value)" aria-label="Rechercher une règle" />
          @if (q()) { <button matSuffix mat-icon-button aria-label="Effacer" (click)="setQuery('')"><mat-icon>close</mat-icon></button> }
        </mat-form-field>
      </div>

      @if (regles.error()) {
        <sw-empty-state tone="error" icon="cloud_off" title="Impossible de charger les règles">
          <button mat-stroked-button (click)="regles.reload()"><mat-icon>refresh</mat-icon> Réessayer</button>
        </sw-empty-state>
      } @else if (!regles.hasValue()) {
        <sw-skeleton [rows]="6" [cols]="6" />
      } @else if (rows().length === 0) {
        @if (all().length === 0) {
          <sw-empty-state icon="rule" title="Aucune règle de détection" message="Créez une première règle pour transformer les événements Graylog en alertes.">
            <button mat-flat-button *swIfPermission="P.RULE_CREATE" (click)="edit(null)"><mat-icon>add</mat-icon> Créer une règle</button>
          </sw-empty-state>
        } @else {
          <sw-empty-state icon="search_off" title="Aucune règle ne correspond">
            <button mat-stroked-button (click)="setQuery(''); setFilter('toutes')">Réinitialiser les filtres</button>
          </sw-empty-state>
        }
      } @else {
        <table mat-table class="sw-table" [dataSource]="rows()">
          <ng-container matColumnDef="active">
            <th mat-header-cell *matHeaderCellDef>Active</th>
            <td mat-cell *matCellDef="let r">
              <mat-slide-toggle [checked]="isActive(r)" [disabled]="!canUpdate() || pending().has(r.id)" (change)="toggle(r, $event.checked)"
                                [aria-label]="(isActive(r) ? 'Désactiver ' : 'Activer ') + r.nom" />
            </td>
          </ng-container>
          <ng-container matColumnDef="nom">
            <th mat-header-cell *matHeaderCellDef>Règle</th>
            <td mat-cell *matCellDef="let r" [class.dim]="!isActive(r)">
              <div class="sw-cell-title">{{ r.nom }}</div>
              <div class="sw-cell-sub sw-ellipsis">{{ r.description || 'Sans description' }}</div>
            </td>
          </ng-container>
          <ng-container matColumnDef="critere">
            <th mat-header-cell *matHeaderCellDef>Critère</th>
            <td mat-cell *matCellDef="let r"><code class="critere" [matTooltip]="r.critere">{{ r.critere }}</code></td>
          </ng-container>
          <ng-container matColumnDef="declencheur">
            <th mat-header-cell *matHeaderCellDef>Déclencheur</th>
            <td mat-cell *matCellDef="let r">
              <div class="trigger sw-tabular"><strong>≥ {{ r.seuil }}</strong> en {{ duration(r.fenetreSecondes) }}</div>
              <div class="sw-cell-sub">niveau ≥ {{ label(r.niveauMinimal) }}</div>
            </td>
          </ng-container>
          <ng-container matColumnDef="severite">
            <th mat-header-cell *matHeaderCellDef>Alerte</th>
            <td mat-cell *matCellDef="let r"><sw-badge [value]="r.severiteAlerte" /></td>
          </ng-container>
          <ng-container matColumnDef="maj">
            <th mat-header-cell *matHeaderCellDef>Modifiée</th>
            <td mat-cell *matCellDef="let r">
              <span [matTooltip]="'Créée le ' + (r.dateCreation | serverDate) + (r.creePar ? ' par ' + r.creePar : '')">
                {{ (r.dateModification ?? r.dateCreation) | ago: refresh.now() }}</span>
            </td>
          </ng-container>
          <ng-container matColumnDef="actions">
            <th mat-header-cell *matHeaderCellDef></th>
            <td mat-cell *matCellDef="let r" class="actions">
              @if (canUpdate()) { <button mat-icon-button (click)="edit(r)" [attr.aria-label]="'Modifier ' + r.nom" matTooltip="Modifier"><mat-icon>edit</mat-icon></button> }
              @if (canDelete()) { <button mat-icon-button (click)="remove(r)" [attr.aria-label]="'Supprimer ' + r.nom" matTooltip="Supprimer" class="del"><mat-icon>delete</mat-icon></button> }
            </td>
          </ng-container>
          <tr mat-header-row *matHeaderRowDef="columns"></tr>
          <tr mat-row *matRowDef="let r; columns: columns"></tr>
        </table>
      }
    </div>
  `,
  styles: `
    .search { width: 300px; max-width: 100%; }
    .search mat-icon[matPrefix] { margin: 0 4px 0 10px; color: var(--sw-muted); }
    .critere { display: inline-block; max-width: 260px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; vertical-align: middle;
      padding: 2px 8px; border-radius: 6px; background: var(--sw-bg); border: 1px solid var(--sw-border); color: var(--sw-accent); }
    .trigger { white-space: nowrap; }
    .dim { opacity: .6; }
    .actions { text-align: right; white-space: nowrap; }
    .del:hover { color: var(--sw-crit); }
  `,
})
export class ReglesPage {
  readonly q = input<string>();
  readonly etat = input<string>();

  protected readonly P = P;
  private readonly api = inject(ReglesApi);
  private readonly auth = inject(AuthStore);
  private readonly router = inject(Router);
  private readonly dialog = inject(MatDialog);
  private readonly notifier = inject(Notifier);
  protected readonly refresh = inject(RefreshStore);
  protected readonly duration = humanDuration;
  protected readonly label = enumLabel;
  protected readonly columns = ['active', 'nom', 'critere', 'declencheur', 'severite', 'maj', 'actions'];
  protected readonly canUpdate = computed(() => this.auth.has(P.RULE_UPDATE));
  protected readonly canDelete = computed(() => this.auth.has(P.RULE_DELETE));

  protected readonly regles = rxResource({ stream: () => this.api.list() });
  /** Optimistic active state (id -> value) while the server call is in flight. */
  protected readonly optimistic = signal(new Map<number, boolean>());
  protected readonly pending = computed(() => new Set(this.optimistic().keys()));

  protected readonly activeFilter = computed<ActiveFilter>(() =>
    this.etat() === 'actives' || this.etat() === 'inactives' ? (this.etat() as ActiveFilter) : 'toutes',
  );
  protected readonly all = computed(() => this.regles.value() ?? []);
  protected readonly activeCount = computed(() => this.all().filter((r) => this.isActive(r)).length);
  protected readonly rows = computed(() => {
    const q = (this.q() ?? '').trim().toLowerCase();
    const f = this.activeFilter();
    return this.all().filter((r) => {
      if (f === 'actives' && !this.isActive(r)) return false;
      if (f === 'inactives' && this.isActive(r)) return false;
      return !q || [r.nom, r.critere, r.description].some((v) => v?.toLowerCase().includes(q));
    });
  });

  constructor() {
    reloadOnRefresh(this.regles);
  }

  protected isActive(r: RegleDetectionDto): boolean {
    return this.optimistic().get(r.id) ?? r.active;
  }

  protected setFilter(f: ActiveFilter): void {
    void this.router.navigate([], { queryParams: { etat: f === 'toutes' ? null : f }, queryParamsHandling: 'merge', replaceUrl: true });
  }

  protected setQuery(q: string): void {
    void this.router.navigate([], { queryParams: { q: q || null }, queryParamsHandling: 'merge', replaceUrl: true });
  }

  /** Instant toggle: optimistic UI, rolled back if the server refuses. */
  protected toggle(r: RegleDetectionDto, active: boolean): void {
    this.optimistic.update((m) => new Map(m).set(r.id, active));
    this.api.setActive(r.id, active).subscribe({
      next: () => {
        this.regles.update((list) => list?.map((x) => (x.id === r.id ? { ...x, active } : x)));
        this.clearOptimistic(r.id);
        this.notifier.success(`« ${r.nom} » ${active ? 'activée' : 'désactivée'}.`);
      },
      error: () => this.clearOptimistic(r.id),
    });
  }

  protected edit(r: RegleDetectionDto | null): void {
    openRegleForm(this.dialog, r).afterClosed().subscribe((saved) => {
      if (!saved) return;
      this.notifier.success(r ? `Règle « ${saved.nom} » mise à jour.` : `Règle « ${saved.nom} » créée.`);
      this.refresh.refresh();
    });
  }

  protected remove(r: RegleDetectionDto): void {
    confirm(this.dialog, {
      title: 'Supprimer la règle ?',
      message: `« ${r.nom} » ne sera plus évaluée. Les alertes déjà générées sont conservées.`,
      confirm: 'Supprimer',
      danger: true,
      icon: 'delete',
    })
      .pipe(filter(Boolean), switchMap(() => this.api.delete(r.id)))
      .subscribe({
        next: () => {
          this.notifier.success(`Règle « ${r.nom} » supprimée.`);
          this.refresh.refresh();
        },
      });
  }

  private clearOptimistic(id: number): void {
    this.optimistic.update((m) => {
      const n = new Map(m);
      n.delete(id);
      return n;
    });
  }
}

