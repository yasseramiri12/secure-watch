import { Component, computed, inject, input, numberAttribute } from '@angular/core';
import { Router } from '@angular/router';
import { rxResource } from '@angular/core/rxjs-interop';
import { MatTableModule } from '@angular/material/table';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatTooltipModule } from '@angular/material/tooltip';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { IncidentsApi } from '../../core/api/incidents.api';
import { IncidentDto, STATUTS_INCIDENT, StatutIncident } from '../../core/api/models';
import { AuthStore } from '../../core/auth/auth.store';
import { RefreshStore, reloadOnRefresh } from '../../core/state/refresh.store';
import { SocCountersStore } from '../../core/state/soc-counters.store';
import { AvatarComponent } from '../../shared/avatar';
import { BadgeComponent, enumLabel, toneOf } from '../../shared/badges';
import { EmptyStateComponent } from '../../shared/empty-state';
import { PageHeaderComponent } from '../../shared/page-header';
import { PagerComponent } from '../../shared/pager';
import { RelativeTimePipe } from '../../shared/relative-time.pipe';
import { ServerDatePipe } from '../../shared/server-date.pipe';
import { SkeletonComponent } from '../../shared/skeleton';

@Component({
  selector: 'sw-incidents-list',
  imports: [
    MatTableModule, MatFormFieldModule, MatInputModule, MatButtonModule, MatIconModule, MatTooltipModule, MatProgressBarModule,
    AvatarComponent, BadgeComponent, EmptyStateComponent, PageHeaderComponent, PagerComponent, RelativeTimePipe,
    ServerDatePipe, SkeletonComponent,
  ],
  template: `
    <sw-page-header title="Incidents" icon="local_fire_department"
                    subtitle="Suivi des incidents de sécurité : prise en charge, investigation et clôture." />

    <div class="sw-card">
      <div class="sw-toolbar">
        <div class="sw-chip-group" role="group" aria-label="Filtrer par statut">
          <button type="button" class="sw-chip" [class.active]="!statutFilter()" (click)="setStatut(null)">
            Tous @if (total() !== null) { <span class="sw-chip-count">{{ total() }}</span> }
          </button>
          @for (s of statuts; track s) {
            <button type="button" class="sw-chip" [class.active]="statutFilter() === s" (click)="setStatut(s)" [attr.aria-pressed]="statutFilter() === s">
              <span class="sw-chip-dot" [style.background]="'var(--sw-' + tone(s) + ')'"></span>{{ label(s) }}
              @if (count(s) !== null) { <span class="sw-chip-count">{{ count(s) }}</span> }
            </button>
          }
        </div>
        <span class="sw-grow"></span>
        <mat-form-field subscriptSizing="dynamic" class="search">
          <mat-icon matPrefix>search</mat-icon>
          <input matInput placeholder="Référence, titre, analyste…" [value]="q() ?? ''" (input)="setQuery($any($event.target).value)"
                 aria-label="Rechercher dans la page affichée" />
          @if (q()) { <button matSuffix mat-icon-button aria-label="Effacer" (click)="setQuery('')"><mat-icon>close</mat-icon></button> }
        </mat-form-field>
      </div>

      @if (incidents.isLoading() && incidents.hasValue()) { <mat-progress-bar mode="indeterminate" class="loading" /> }

      @if (incidents.error()) {
        <sw-empty-state tone="error" icon="cloud_off" title="Impossible de charger les incidents">
          <button mat-stroked-button (click)="incidents.reload()"><mat-icon>refresh</mat-icon> Réessayer</button>
        </sw-empty-state>
      } @else if (!incidents.hasValue()) {
        <sw-skeleton [rows]="8" [cols]="6" />
      } @else if (rows().length === 0) {
        @if (q()) {
          <sw-empty-state icon="search_off" title="Aucun résultat sur cette page">
            <button mat-stroked-button (click)="setQuery('')">Effacer la recherche</button>
          </sw-empty-state>
        } @else {
          <sw-empty-state icon="task_alt" [title]="statutFilter() ? 'Aucun incident « ' + label(statutFilter()) + ' »' : 'Aucun incident'"
                          message="Les incidents sont créés depuis une alerte, ou automatiquement pour les alertes critiques.">
            <button mat-stroked-button (click)="router.navigate(['/alertes'])"><mat-icon>notifications_active</mat-icon> Voir les alertes</button>
          </sw-empty-state>
        }
      } @else {
        <table mat-table class="sw-table" [dataSource]="rows()">
          <ng-container matColumnDef="reference">
            <th mat-header-cell *matHeaderCellDef>Incident</th>
            <td mat-cell *matCellDef="let i">
              <div class="sw-cell-title"><span class="sw-mono ref">{{ i.reference }}</span></div>
              <div class="sw-cell-sub sw-ellipsis">{{ i.titre }}</div>
            </td>
          </ng-container>
          <ng-container matColumnDef="statut">
            <th mat-header-cell *matHeaderCellDef>Statut</th>
            <td mat-cell *matCellDef="let i"><sw-badge [value]="i.statut" /></td>
          </ng-container>
          <ng-container matColumnDef="priorite">
            <th mat-header-cell *matHeaderCellDef>Priorité</th>
            <td mat-cell *matCellDef="let i"><sw-badge [value]="i.priorite" /></td>
          </ng-container>
          <ng-container matColumnDef="assigne">
            <th mat-header-cell *matHeaderCellDef>Assigné à</th>
            <td mat-cell *matCellDef="let i">
              @if (i.assigneANomUtilisateur) {
                <span class="who"><sw-avatar [name]="i.assigneANomUtilisateur" [size]="24" />{{ i.assigneANomUtilisateur }}</span>
              } @else { <span class="sw-muted unassigned"><mat-icon>person_off</mat-icon>Non assigné</span> }
            </td>
          </ng-container>
          <ng-container matColumnDef="creation">
            <th mat-header-cell *matHeaderCellDef>Créé</th>
            <td mat-cell *matCellDef="let i"><span [matTooltip]="i.dateCreation | serverDate">{{ i.dateCreation | ago: refresh.now() }}</span></td>
          </ng-container>
          <ng-container matColumnDef="maj">
            <th mat-header-cell *matHeaderCellDef>Dernière activité</th>
            <td mat-cell *matCellDef="let i">
              <span class="sw-muted" [matTooltip]="(i.dateCloture ?? i.dateMiseAJour ?? i.dateCreation) | serverDate">
                {{ (i.dateCloture ?? i.dateMiseAJour ?? i.dateCreation) | ago: refresh.now() }}
              </span>
            </td>
          </ng-container>
          <tr mat-header-row *matHeaderRowDef="columns"></tr>
          <tr mat-row *matRowDef="let i; columns: columns" class="sw-row-link" tabindex="0" [class.closed]="i.statut === 'CLOTURE'"
              [class.urgent]="i.priorite === 'URGENTE' && i.statut !== 'CLOTURE'"
              (click)="open(i.id)" (keydown.enter)="open(i.id)"></tr>
        </table>
      }
      <sw-pager [debut]="debutValue()" [taille]="tailleValue()" [count]="incidents.value()?.length ?? 0"
                (changed)="go({ debut: $event })" (sizeChanged)="go({ taille: $event, debut: 0 })" />
    </div>
  `,
  styles: `
    .search { width: 300px; max-width: 100%; }
    .search mat-icon[matPrefix] { margin: 0 4px 0 10px; color: var(--sw-muted); }
    .loading { margin-bottom: -4px; }
    .ref { color: var(--sw-accent); font-weight: 600; }
    .who { display: inline-flex; align-items: center; gap: 8px; }
    .unassigned { display: inline-flex; align-items: center; gap: 6px; font-size: 13px; }
    .unassigned mat-icon { font-size: 16px; width: 16px; height: 16px; }
    tr.closed td { opacity: .6; }
    tr.urgent td:first-child { box-shadow: inset 3px 0 0 var(--sw-crit); }
  `,
})
export class IncidentsListPage {
  readonly statut = input<string>();
  readonly q = input<string>();
  readonly debut = input(0, { transform: numberAttribute });
  readonly taille = input(20, { transform: numberAttribute });

  private readonly api = inject(IncidentsApi);
  protected readonly router = inject(Router);
  protected readonly auth = inject(AuthStore);
  protected readonly refresh = inject(RefreshStore);
  private readonly counters = inject(SocCountersStore);

  protected readonly statuts = STATUTS_INCIDENT;
  protected readonly label = enumLabel;
  protected readonly tone = toneOf;
  protected readonly columns = ['reference', 'statut', 'priorite', 'assigne', 'creation', 'maj'];

  protected readonly statutFilter = computed<StatutIncident | null>(() => {
    const s = this.statut();
    return (STATUTS_INCIDENT as readonly string[]).includes(s ?? '') ? (s as StatutIncident) : null;
  });
  protected readonly tailleValue = computed(() => Math.min(100, Math.max(1, Math.trunc(this.taille() || 20))));
  protected readonly debutValue = computed(() => Math.max(0, Math.trunc(this.debut() || 0)));

  protected readonly incidents = rxResource({
    params: () => ({ statut: this.statutFilter(), debut: this.debutValue(), taille: this.tailleValue() }),
    stream: ({ params }) => this.api.list(params),
  });

  protected readonly rows = computed<IncidentDto[]>(() => {
    const list = this.incidents.value() ?? [];
    const q = (this.q() ?? '').trim().toLowerCase();
    if (!q) return list;
    return list.filter((i) => [i.reference, i.titre, i.description, i.assigneANomUtilisateur].some((v) => v?.toLowerCase().includes(q)));
  });

  protected readonly total = computed(() => {
    const s = this.counters.incidentStats.value();
    return s ? Object.values(s).reduce<number>((a, b) => a + (b ?? 0), 0) : null;
  });

  constructor() {
    reloadOnRefresh(this.incidents);
  }

  protected count(s: StatutIncident): number | null {
    const stats = this.counters.incidentStats.value();
    return stats ? (stats[s] ?? 0) : null;
  }

  protected setStatut(s: StatutIncident | null): void {
    this.go({ statut: s, debut: 0 });
  }

  protected setQuery(q: string): void {
    this.go({ q: q || null }, true);
  }

  protected go(params: Record<string, string | number | null>, replaceUrl = false): void {
    void this.router.navigate([], { queryParams: params, queryParamsHandling: 'merge', replaceUrl });
  }

  protected open(id: number): void {
    void this.router.navigate(['/incidents', id]);
  }
}
