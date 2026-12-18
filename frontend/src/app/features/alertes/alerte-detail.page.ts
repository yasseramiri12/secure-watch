import { Component, computed, effect, inject, input, numberAttribute } from '@angular/core';
import { RouterLink } from '@angular/router';
import { rxResource } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatTooltipModule } from '@angular/material/tooltip';
import { MatDialog } from '@angular/material/dialog';
import { AlertesApi } from '../../core/api/alertes.api';
import { IncidentsApi } from '../../core/api/incidents.api';
import { ReglesApi, SystemesApi } from '../../core/api/referentiel.api';
import { AuthStore } from '../../core/auth/auth.store';
import { IfPermissionDirective } from '../../core/auth/if-permission.directive';
import { P } from '../../core/auth/permissions';
import { ApiError } from '../../core/http/error.interceptor';
import { silent } from '../../core/http/http-context';
import { Notifier } from '../../core/http/notifier';
import { BreadcrumbStore } from '../../core/state/breadcrumb.store';
import { RefreshStore, reloadOnRefresh } from '../../core/state/refresh.store';
import { AvatarComponent } from '../../shared/avatar';
import { BadgeComponent, enumLabel } from '../../shared/badges';
import { CopyButtonComponent } from '../../shared/copy-button';
import { openCreateIncident } from '../../shared/create-incident.dialog';
import { EmptyStateComponent } from '../../shared/empty-state';
import { openLogInspector } from '../../shared/log-inspector.drawer';
import { PageHeaderComponent } from '../../shared/page-header';
import { RelativeTimePipe } from '../../shared/relative-time.pipe';
import { ServerDatePipe } from '../../shared/server-date.pipe';
import { SkeletonComponent } from '../../shared/skeleton';

@Component({
  selector: 'sw-alerte-detail',
  imports: [
    RouterLink, MatButtonModule, MatIconModule, MatTooltipModule, IfPermissionDirective, AvatarComponent, BadgeComponent,
    CopyButtonComponent, EmptyStateComponent, PageHeaderComponent, RelativeTimePipe, ServerDatePipe, SkeletonComponent,
  ],
  template: `
    @if (alerte.error(); as err) {
      <sw-empty-state tone="error" icon="search_off" [title]="isNotFound(err) ? 'Alerte introuvable' : 'Chargement impossible'"
                      [message]="isNotFound(err) ? 'L’alerte #' + id() + ' n’existe pas ou a été supprimée.' : 'Le serveur n’a pas répondu correctement.'">
        <a mat-stroked-button routerLink="/alertes"><mat-icon>arrow_back</mat-icon> Retour aux alertes</a>
      </sw-empty-state>
    } @else if (alerte.value(); as a) {
      <sw-page-header [title]="a.titre" icon="notifications_active" [subtitle]="'Alerte #' + a.id + ' · générée ' + (a.dateGeneration | ago: refresh.now())">
        <sw-badge swTitleSuffix [value]="a.severite" />
        <a mat-stroked-button routerLink="/alertes"><mat-icon>arrow_back</mat-icon> Alertes</a>
        @if (a.incidentId) {
          <a mat-flat-button [routerLink]="['/incidents', a.incidentId]"><mat-icon>local_fire_department</mat-icon> Ouvrir l’incident</a>
        } @else if (canCreate()) {
          <button mat-flat-button (click)="createIncident()"><mat-icon>add</mat-icon> Créer un incident</button>
        }
      </sw-page-header>

      <div class="layout">
        <div class="main">
          <section class="sw-card">
            <header class="sw-card-header"><h2><mat-icon>info</mat-icon>Détails de l’alerte</h2></header>
            <div class="sw-card-body">
              <dl class="meta">
                <dt>Sévérité</dt><dd><sw-badge [value]="a.severite" /></dd>
                <dt>Générée le</dt><dd class="sw-tabular">{{ a.dateGeneration | serverDate }}</dd>
                <dt>Événements corrélés</dt><dd class="sw-tabular"><strong>{{ a.nombreEvenements }}</strong></dd>
                <dt>Système</dt><dd><span class="sw-mono">{{ a.systemeNom ?? '—' }}</span></dd>
                <dt>Règle</dt><dd>{{ a.regleNom ?? '—' }}</dd>
                <dt>Description</dt><dd class="desc">{{ a.description || '—' }}</dd>
              </dl>
            </div>
          </section>

          <section class="sw-card">
            <header class="sw-card-header">
              <h2><mat-icon>receipt_long</mat-icon>Événements Graylog <span class="count sw-tabular">{{ a.identifiantsLogsGraylog.length }}</span></h2>
              @if (!canReadLogs()) { <span class="sw-muted small">Permission LOG_READ requise pour inspecter</span> }
            </header>
            @if (a.identifiantsLogsGraylog.length) {
              <ul class="ids">
                @for (gid of a.identifiantsLogsGraylog; track gid; let i = $index) {
                  <li>
                    <span class="idx sw-tabular">{{ i + 1 }}</span>
                    @if (canReadLogs()) {
                      <button type="button" class="gid sw-mono" (click)="inspect(gid)" [matTooltip]="'Inspecter l’événement'">{{ gid }}</button>
                    } @else {
                      <span class="gid sw-mono">{{ gid }}</span>
                    }
                    <sw-copy [value]="gid" what="Identifiant Graylog" />
                    @if (canReadLogs()) {
                      <button mat-icon-button (click)="inspect(gid)" aria-label="Ouvrir dans l’inspecteur"><mat-icon>open_in_new</mat-icon></button>
                    }
                  </li>
                }
              </ul>
            } @else {
              <sw-empty-state compact icon="receipt_long" title="Aucun identifiant de log" message="Cette alerte ne référence aucun message Graylog." />
            }
          </section>
        </div>

        <aside class="side">
          <section class="sw-card">
            <header class="sw-card-header"><h2><mat-icon>local_fire_department</mat-icon>Incident</h2></header>
            <div class="sw-card-body">
              @if (a.incidentId) {
                @if (incident.value(); as inc) {
                  <a class="incident" [routerLink]="['/incidents', inc.id]">
                    <span class="sw-mono ref">{{ inc.reference }}</span>
                    <span class="sw-cell-title">{{ inc.titre }}</span>
                    <span class="row"><sw-badge [value]="inc.statut" /><sw-badge [value]="inc.priorite" /></span>
                    <span class="row sw-muted small">
                      @if (inc.assigneANomUtilisateur) { <sw-avatar [name]="inc.assigneANomUtilisateur" [size]="20" /> {{ inc.assigneANomUtilisateur }} }
                      @else { Non assigné }
                    </span>
                  </a>
                } @else {
                  <a mat-stroked-button [routerLink]="['/incidents', a.incidentId]"><mat-icon>link</mat-icon> Incident #{{ a.incidentId }}</a>
                }
              } @else {
                <p class="sw-muted no-inc">Aucun incident n’est associé à cette alerte.</p>
                @if (canCreate()) {
                  <button mat-flat-button class="full" (click)="createIncident()"><mat-icon>add</mat-icon> Créer un incident</button>
                }
              }
            </div>
          </section>

          <section class="sw-card" *swIfPermission="P.SYSTEM_READ">
            <header class="sw-card-header"><h2><mat-icon>dns</mat-icon>Système concerné</h2></header>
            <div class="sw-card-body">
              @if (!a.systemeId) {
                <p class="sw-muted">Aucun système référencé ne correspond à la source.</p>
              } @else if (systeme.value(); as s) {
                <dl class="meta compact">
                  <dt>Nom</dt><dd>{{ s.nom }}</dd>
                  <dt>Hôte</dt><dd class="copyable"><span class="sw-mono">{{ s.nomHote }}</span><sw-copy [value]="s.nomHote" what="Nom d’hôte" /></dd>
                  <dt>Adresse IP</dt><dd class="copyable"><span class="sw-mono">{{ s.adresseIP ?? '—' }}</span>@if (s.adresseIP) { <sw-copy [value]="s.adresseIP" what="Adresse IP" /> }</dd>
                  <dt>Type</dt><dd><span class="type-chip">{{ s.typeSysteme }}</span></dd>
                </dl>
              } @else if (systeme.error()) {
                <p class="sw-muted">Système #{{ a.systemeId }} introuvable.</p>
              } @else {
                <sw-skeleton variant="block" [rows]="3" [cols]="2" [height]="28" />
              }
            </div>
          </section>

          <section class="sw-card" *swIfPermission="P.RULE_READ">
            <header class="sw-card-header"><h2><mat-icon>rule</mat-icon>Règle déclenchée</h2></header>
            <div class="sw-card-body">
              @if (!a.regleId) {
                <p class="sw-muted">Règle supprimée depuis la génération de l’alerte.</p>
              } @else if (regle.value(); as r) {
                <div class="rule-name">{{ r.nom }} <span class="state" [class.on]="r.active">{{ r.active ? 'Active' : 'Inactive' }}</span></div>
                <code class="critere">{{ r.critere }}</code>
                <p class="rule-sentence">
                  Déclenche une alerte <sw-badge [value]="r.severiteAlerte" /> quand <strong>{{ r.seuil }}</strong> événement(s)
                  de niveau ≥ <strong>{{ label(r.niveauMinimal) }}</strong> surviennent en <strong>{{ r.fenetreSecondes }} s</strong>.
                </p>
                <a routerLink="/regles" [queryParams]="{ q: r.nom }">Voir dans les règles</a>
              } @else if (regle.error()) {
                <p class="sw-muted">Règle #{{ a.regleId }} introuvable.</p>
              } @else {
                <sw-skeleton variant="block" [rows]="3" [cols]="2" [height]="28" />
              }
            </div>
          </section>
        </aside>
      </div>
    } @else {
      <sw-skeleton variant="block" [rows]="2" [cols]="3" [height]="60" />
      <div class="sw-card"><sw-skeleton [rows]="6" [cols]="2" /></div>
    }
  `,
  styles: `
    .layout { display: grid; grid-template-columns: minmax(0, 2fr) minmax(300px, 1fr); gap: 16px; align-items: start; }
    .main, .side { display: flex; flex-direction: column; gap: 16px; min-width: 0; }
    @media (max-width: 1099px) { .layout { grid-template-columns: 1fr; } }
    .meta { display: grid; grid-template-columns: 180px 1fr; gap: 12px 16px; margin: 0; }
    .meta.compact { grid-template-columns: 90px 1fr; gap: 8px 12px; }
    .meta dt { color: var(--sw-muted); font-size: 13px; }
    .meta dd { margin: 0; min-width: 0; }
    .desc { white-space: pre-wrap; }
    .copyable { display: flex; align-items: center; gap: 4px; margin-top: -4px !important; }
    .count { font-size: 12px; padding: 0 8px; border-radius: 999px; background: var(--sw-surface-3); color: var(--sw-muted); }
    .small { font-size: 12px; }
    .ids { list-style: none; margin: 0; padding: 6px 0; max-height: 420px; overflow: auto; }
    .ids li { display: flex; align-items: center; gap: 8px; padding: 4px 18px; }
    .ids li:hover { background: var(--sw-surface-2); }
    .idx { width: 28px; color: var(--sw-subtle); font-size: 12px; text-align: right; }
    .gid { flex: 1; min-width: 0; overflow: hidden; text-overflow: ellipsis; text-align: left; background: none; border: 0; padding: 4px 0;
      color: var(--sw-text); cursor: default; }
    button.gid { cursor: pointer; color: var(--sw-accent); }
    button.gid:hover { text-decoration: underline; }
    .incident { display: flex; flex-direction: column; gap: 6px; padding: 12px; border-radius: 10px; color: inherit; text-decoration: none;
      background: var(--sw-surface-2); border: 1px solid var(--sw-border); }
    .incident:hover { border-color: var(--sw-accent); text-decoration: none; }
    .ref { color: var(--sw-accent); }
    .row { display: flex; gap: 6px; align-items: center; }
    .no-inc { margin: 0 0 12px; }
    .full { width: 100%; }
    .type-chip { display: inline-block; padding: 1px 8px; border-radius: 6px; font-size: 12px; background: var(--sw-surface-3); border: 1px solid var(--sw-border); }
    .rule-name { font-weight: 600; display: flex; align-items: center; gap: 8px; margin-bottom: 8px; }
    .state { font-size: 11px; padding: 1px 8px; border-radius: 999px; border: 1px solid var(--sw-border-strong); color: var(--sw-muted); font-weight: 500; }
    .state.on { color: var(--sw-ok); border-color: var(--sw-ok); }
    .critere { display: block; padding: 8px 10px; border-radius: 8px; background: var(--sw-bg); border: 1px solid var(--sw-border); word-break: break-all; }
    .rule-sentence { font-size: 13px; color: var(--sw-text); line-height: 1.8; }
  `,
})
export class AlerteDetailPage {
  readonly id = input.required({ transform: numberAttribute });

  protected readonly P = P;
  protected readonly label = enumLabel;
  private readonly api = inject(AlertesApi);
  private readonly incidentsApi = inject(IncidentsApi);
  private readonly systemesApi = inject(SystemesApi);
  private readonly reglesApi = inject(ReglesApi);
  private readonly auth = inject(AuthStore);
  private readonly dialog = inject(MatDialog);
  private readonly notifier = inject(Notifier);
  private readonly breadcrumbs = inject(BreadcrumbStore);
  protected readonly refresh = inject(RefreshStore);

  protected readonly canCreate = computed(() => this.auth.has(P.INCIDENT_CREATE));
  protected readonly canReadLogs = computed(() => this.auth.has(P.LOG_READ));

  protected readonly alerte = rxResource({ params: () => this.id(), stream: ({ params }) => this.api.get(params, silent()) });
  protected readonly incident = rxResource({
    params: () => (this.auth.has(P.INCIDENT_READ) ? (this.alerte.value()?.incidentId ?? undefined) : undefined),
    stream: ({ params }) => this.incidentsApi.get(params, silent()),
  });
  protected readonly systeme = rxResource({
    params: () => (this.auth.has(P.SYSTEM_READ) ? (this.alerte.value()?.systemeId ?? undefined) : undefined),
    stream: ({ params }) => this.systemesApi.get(params, silent()),
  });
  protected readonly regle = rxResource({
    params: () => (this.auth.has(P.RULE_READ) ? (this.alerte.value()?.regleId ?? undefined) : undefined),
    stream: ({ params }) => this.reglesApi.get(params, silent()),
  });

  constructor() {
    reloadOnRefresh(this.alerte);
    effect(() => this.breadcrumbs.setLeaf(`Alerte #${this.id()}`));
  }

  protected isNotFound(e: unknown): boolean {
    return e instanceof ApiError && e.status === 404;
  }

  protected inspect(id: string): void {
    openLogInspector(this.dialog, { id });
  }

  protected createIncident(): void {
    const a = this.alerte.value();
    if (!a) return;
    openCreateIncident(this.dialog, a).afterClosed().subscribe((incident) => {
      if (!incident) return;
      this.notifier.success(`${incident.reference} créé et lié à l’alerte.`, 'Incident créé');
      this.refresh.refresh();
    });
  }
}

