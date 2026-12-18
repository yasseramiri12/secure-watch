import { Component, computed, inject, input, numberAttribute } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { rxResource } from '@angular/core/rxjs-interop';
import { MatTableModule } from '@angular/material/table';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatTooltipModule } from '@angular/material/tooltip';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatDialog } from '@angular/material/dialog';
import { AlertesApi } from '../../core/api/alertes.api';
import { AlerteDto, SEVERITES_ALERTE, SeveriteAlerte } from '../../core/api/models';
import { AuthStore } from '../../core/auth/auth.store';
import { P } from '../../core/auth/permissions';
import { Notifier } from '../../core/http/notifier';
import { RefreshStore, reloadOnRefresh } from '../../core/state/refresh.store';
import { SocCountersStore } from '../../core/state/soc-counters.store';
import { BadgeComponent, enumLabel } from '../../shared/badges';
import { openCreateIncident } from '../../shared/create-incident.dialog';
import { EmptyStateComponent } from '../../shared/empty-state';
import { PageHeaderComponent } from '../../shared/page-header';
import { PagerComponent } from '../../shared/pager';
import { RelativeTimePipe } from '../../shared/relative-time.pipe';
import { ServerDatePipe } from '../../shared/server-date.pipe';
import { SkeletonComponent } from '../../shared/skeleton';

const SIZES = [20, 50, 100];

@Component({
  selector: 'sw-alertes-list',
  imports: [
    RouterLink, MatTableModule, MatFormFieldModule, MatInputModule, MatButtonModule, MatIconModule, MatTooltipModule,
    MatProgressBarModule, BadgeComponent, EmptyStateComponent, PageHeaderComponent, PagerComponent, RelativeTimePipe,
    ServerDatePipe, SkeletonComponent,
  ],
  template: `
    <sw-page-header title="Alertes" icon="notifications_active"
                    subtitle="Générées par le moteur de détection à partir des journaux Graylog, les plus récentes d’abord." />

    <div class="sw-card">
      <div class="sw-toolbar">
        <div class="sw-chip-group" role="group" aria-label="Filtrer par sévérité">
          <button type="button" class="sw-chip" [class.active]="!severiteFilter()" (click)="setSeverite(null)">
            Toutes @if (counters.totalAlerts() !== null) { <span class="sw-chip-count">{{ counters.totalAlerts() }}</span> }
          </button>
          @for (s of severites; track s) {
            <button type="button" class="sw-chip" [class.active]="severiteFilter() === s" (click)="setSeverite(s)" [attr.aria-pressed]="severiteFilter() === s">
              <span class="sw-chip-dot" [style.background]="'var(--sw-' + tone[s] + ')'"></span>{{ label(s) }}
              @if (count(s) !== null) { <span class="sw-chip-count">{{ count(s) }}</span> }
            </button>
          }
        </div>
        <span class="sw-grow"></span>
        <mat-form-field subscriptSizing="dynamic" class="search">
          <mat-icon matPrefix>search</mat-icon>
          <input matInput placeholder="Rechercher dans la page…" [value]="q() ?? ''" (input)="setQuery($any($event.target).value)"
                 aria-label="Rechercher (titre, système, règle) dans la page affichée" />
          @if (q()) { <button matSuffix mat-icon-button aria-label="Effacer" (click)="setQuery('')"><mat-icon>close</mat-icon></button> }
        </mat-form-field>
      </div>

      @if (alertes.isLoading() && alertes.hasValue()) { <mat-progress-bar mode="indeterminate" class="loading" /> }

      @if (alertes.error()) {
        <sw-empty-state tone="error" icon="cloud_off" title="Impossible de charger les alertes" message="Le serveur n’a pas répondu correctement.">
          <button mat-stroked-button (click)="alertes.reload()"><mat-icon>refresh</mat-icon> Réessayer</button>
        </sw-empty-state>
      } @else if (!alertes.hasValue()) {
        <sw-skeleton [rows]="8" [cols]="6" />
      } @else if (rows().length === 0) {
        @if (q()) {
          <sw-empty-state icon="search_off" title="Aucun résultat sur cette page" [message]="'Aucune alerte ne correspond à « ' + q() + ' ».'">
            <button mat-stroked-button (click)="setQuery('')">Effacer la recherche</button>
          </sw-empty-state>
        } @else {
          <sw-empty-state icon="verified_user" title="Aucune alerte" [message]="severiteFilter() ? 'Aucune alerte de sévérité ' + label(severiteFilter()) + '.' : 'Lancez une analyse Graylog pour appliquer les règles actives.'">
            @if (severiteFilter()) { <button mat-stroked-button (click)="setSeverite(null)">Voir toutes les sévérités</button> }
          </sw-empty-state>
        }
      } @else {
        <table mat-table class="sw-table" [dataSource]="rows()">
          <ng-container matColumnDef="severite">
            <th mat-header-cell *matHeaderCellDef>Sévérité</th>
            <td mat-cell *matCellDef="let a"><sw-badge [value]="a.severite" /></td>
          </ng-container>
          <ng-container matColumnDef="titre">
            <th mat-header-cell *matHeaderCellDef>Alerte</th>
            <td mat-cell *matCellDef="let a">
              <div class="sw-cell-title">{{ a.titre }}</div>
              <div class="sw-cell-sub sw-ellipsis">#{{ a.id }} · {{ a.regleNom ?? 'Règle supprimée' }}</div>
            </td>
          </ng-container>
          <ng-container matColumnDef="systeme">
            <th mat-header-cell *matHeaderCellDef>Système</th>
            <td mat-cell *matCellDef="let a"><span class="sw-mono">{{ a.systemeNom ?? '—' }}</span></td>
          </ng-container>
          <ng-container matColumnDef="evenements">
            <th mat-header-cell *matHeaderCellDef class="num">Évén.</th>
            <td mat-cell *matCellDef="let a" class="num sw-tabular">{{ a.nombreEvenements }}</td>
          </ng-container>
          <ng-container matColumnDef="date">
            <th mat-header-cell *matHeaderCellDef>Générée</th>
            <td mat-cell *matCellDef="let a">
              <span [matTooltip]="a.dateGeneration | serverDate">{{ a.dateGeneration | ago: refresh.now() }}</span>
            </td>
          </ng-container>
          <ng-container matColumnDef="incident">
            <th mat-header-cell *matHeaderCellDef>Incident</th>
            <td mat-cell *matCellDef="let a" (click)="$event.stopPropagation()">
              @if (a.incidentId) {
                <a class="inc-link" [routerLink]="['/incidents', a.incidentId]"><mat-icon>link</mat-icon>Incident #{{ a.incidentId }}</a>
              } @else if (canCreate()) {
                <button mat-stroked-button class="create" (click)="createIncident(a)"><mat-icon>add</mat-icon>Créer un incident</button>
              } @else {
                <span class="sw-muted">—</span>
              }
            </td>
          </ng-container>
          <tr mat-header-row *matHeaderRowDef="columns"></tr>
          <tr mat-row *matRowDef="let a; columns: columns" class="sw-row-link" tabindex="0" [class.crit-row]="a.severite === 'CRITIQUE'"
              (click)="open(a.id)" (keydown.enter)="open(a.id)"></tr>
        </table>
      }
      <sw-pager [debut]="debutValue()" [taille]="tailleValue()" [count]="alertes.value()?.length ?? 0" [sizes]="sizes"
                (changed)="go({ debut: $event })" (sizeChanged)="go({ taille: $event, debut: 0 })" />
    </div>
  `,
  styles: `
    .search { width: 300px; max-width: 100%; }
    .search mat-icon[matPrefix] { margin: 0 4px 0 10px; color: var(--sw-muted); }
    .loading { margin-bottom: -4px; }
    .num { text-align: right; }
    .inc-link { display: inline-flex; align-items: center; gap: 4px; white-space: nowrap; }
    .inc-link mat-icon { font-size: 16px; width: 16px; height: 16px; }
    .create { white-space: nowrap; }
    tr.crit-row td:first-child { box-shadow: inset 3px 0 0 var(--sw-crit); }
  `,
})
export class AlertesListPage {
  /** Query params (withComponentInputBinding). */
  readonly severite = input<string>();
  readonly q = input<string>();
  readonly debut = input(0, { transform: numberAttribute });
  readonly taille = input(20, { transform: numberAttribute });

  private readonly api = inject(AlertesApi);
  private readonly router = inject(Router);
  private readonly dialog = inject(MatDialog);
  private readonly notifier = inject(Notifier);
  private readonly auth = inject(AuthStore);
  protected readonly refresh = inject(RefreshStore);
  protected readonly counters = inject(SocCountersStore);

  protected readonly severites = SEVERITES_ALERTE;
  protected readonly sizes = SIZES;
  protected readonly label = enumLabel;
  protected readonly tone: Record<SeveriteAlerte, string> = { FAIBLE: 'low', MOYENNE: 'med', ELEVEE: 'high', CRITIQUE: 'crit' };
  protected readonly columns = ['severite', 'titre', 'systeme', 'evenements', 'date', 'incident'];
  protected readonly canCreate = computed(() => this.auth.has(P.INCIDENT_CREATE));

  protected readonly severiteFilter = computed<SeveriteAlerte | null>(() => {
    const s = this.severite();
    return (SEVERITES_ALERTE as readonly string[]).includes(s ?? '') ? (s as SeveriteAlerte) : null;
  });
  /** The backend accepts 1..100 and debut ≥ 0 (otherwise 400 "Pagination invalide"). */
  protected readonly tailleValue = computed(() => clamp(this.taille() || 20, 1, 100));
  protected readonly debutValue = computed(() => Math.max(0, this.debut() || 0));

  protected readonly alertes = rxResource({
    params: () => ({ severite: this.severiteFilter(), debut: this.debutValue(), taille: this.tailleValue() }),
    stream: ({ params }) => this.api.list(params),
  });

  /** Client-side search within the loaded page (the API has no text filter for alerts). */
  protected readonly rows = computed<AlerteDto[]>(() => {
    const list = this.alertes.value() ?? [];
    const q = (this.q() ?? '').trim().toLowerCase();
    if (!q) return list;
    return list.filter((a) =>
      [a.titre, a.description, a.systemeNom, a.regleNom, String(a.id)].some((v) => v?.toLowerCase().includes(q)),
    );
  });

  constructor() {
    reloadOnRefresh(this.alertes);
  }

  protected count(s: SeveriteAlerte): number | null {
    const stats = this.counters.alertStats.value();
    return stats ? (stats[s] ?? 0) : null;
  }

  protected setSeverite(s: SeveriteAlerte | null): void {
    this.go({ severite: s, debut: 0 });
  }

  protected setQuery(q: string): void {
    this.go({ q: q || null }, true);
  }

  protected go(params: Record<string, string | number | null>, replaceUrl = false): void {
    void this.router.navigate([], { queryParams: params, queryParamsHandling: 'merge', replaceUrl });
  }

  protected open(id: number): void {
    void this.router.navigate(['/alertes', id]);
  }

  protected createIncident(a: AlerteDto): void {
    openCreateIncident(this.dialog, a).afterClosed().subscribe((incident) => {
      if (!incident) return;
      this.notifier.success(`${incident.reference} créé et lié à l’alerte #${a.id}.`, 'Incident créé');
      this.refresh.refresh();
    });
  }
}

function clamp(v: number, min: number, max: number): number {
  return Math.min(max, Math.max(min, Math.trunc(v)));
}
