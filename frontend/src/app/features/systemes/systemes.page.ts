import { Component, computed, inject, input } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { rxResource } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatTooltipModule } from '@angular/material/tooltip';
import { MatDialog } from '@angular/material/dialog';
import { SystemesApi } from '../../core/api/referentiel.api';
import { SystemeDto } from '../../core/api/models';
import { AuthStore } from '../../core/auth/auth.store';
import { IfPermissionDirective } from '../../core/auth/if-permission.directive';
import { P } from '../../core/auth/permissions';
import { Notifier } from '../../core/http/notifier';
import { RefreshStore, reloadOnRefresh } from '../../core/state/refresh.store';
import { CopyButtonComponent } from '../../shared/copy-button';
import { EmptyStateComponent } from '../../shared/empty-state';
import { PageHeaderComponent } from '../../shared/page-header';
import { SkeletonComponent } from '../../shared/skeleton';
import { openSystemeForm, typeInfo } from './systeme-form.dialog';

@Component({
  selector: 'sw-systemes',
  imports: [
    RouterLink, MatButtonModule, MatIconModule, MatFormFieldModule, MatInputModule, MatTooltipModule, IfPermissionDirective,
    CopyButtonComponent, EmptyStateComponent, PageHeaderComponent, SkeletonComponent,
  ],
  template: `
    <sw-page-header title="Systèmes surveillés" icon="dns"
                    subtitle="Hôtes référencés : une alerte est rattachée au système dont le nom d’hôte ou l’IP correspond à la source.">
      <button mat-flat-button *swIfPermission="P.SYSTEM_MANAGE" (click)="edit(null)"><mat-icon>add</mat-icon> Ajouter un système</button>
    </sw-page-header>

    <div class="sw-card toolbar-card">
      <div class="sw-toolbar">
        <div class="sw-chip-group" role="group" aria-label="Filtrer par type">
          <button type="button" class="sw-chip" [class.active]="!type()" (click)="setType(null)">Tous <span class="sw-chip-count">{{ all().length }}</span></button>
          @for (t of typesPresent(); track t.type) {
            <button type="button" class="sw-chip" [class.active]="type() === t.type" (click)="setType(t.type)">
              <mat-icon class="chip-icon">{{ info(t.type).icon }}</mat-icon>{{ info(t.type).label }} <span class="sw-chip-count">{{ t.count }}</span>
            </button>
          }
        </div>
        <span class="sw-grow"></span>
        <mat-form-field subscriptSizing="dynamic" class="search">
          <mat-icon matPrefix>search</mat-icon>
          <input matInput placeholder="Nom, hôte, IP…" [value]="q() ?? ''" (input)="setQuery($any($event.target).value)" aria-label="Rechercher un système" />
          @if (q()) { <button matSuffix mat-icon-button aria-label="Effacer" (click)="setQuery('')"><mat-icon>close</mat-icon></button> }
        </mat-form-field>
      </div>
    </div>

    @if (systemes.error()) {
      <div class="sw-card">
        <sw-empty-state tone="error" icon="cloud_off" title="Impossible de charger les systèmes">
          <button mat-stroked-button (click)="systemes.reload()"><mat-icon>refresh</mat-icon> Réessayer</button>
        </sw-empty-state>
      </div>
    } @else if (!systemes.hasValue()) {
      <div class="grid">@for (i of [1, 2, 3, 4, 5, 6]; track i) { <div class="sw-card"><sw-skeleton variant="block" [rows]="3" [cols]="2" [height]="30" /></div> }</div>
    } @else if (rows().length === 0) {
      <div class="sw-card">
        @if (all().length === 0) {
          <sw-empty-state icon="dns" title="Aucun système référencé" message="Référencez vos serveurs et équipements pour rattacher les alertes à leur origine.">
            <button mat-flat-button *swIfPermission="P.SYSTEM_MANAGE" (click)="edit(null)"><mat-icon>add</mat-icon> Ajouter un système</button>
          </sw-empty-state>
        } @else {
          <sw-empty-state icon="search_off" title="Aucun système ne correspond">
            <button mat-stroked-button (click)="setQuery(''); setType(null)">Réinitialiser les filtres</button>
          </sw-empty-state>
        }
      </div>
    } @else {
      <div class="grid">
        @for (s of rows(); track s.id) {
          <article class="sw-card sys">
            <header>
              <span class="type-icon"><mat-icon>{{ info(s.typeSysteme).icon }}</mat-icon></span>
              <div class="title">
                <h3 class="sw-ellipsis">{{ s.nom }}</h3>
                <span class="type">{{ info(s.typeSysteme).label }}</span>
              </div>
              @if (canManage()) {
                <button mat-icon-button (click)="edit(s)" [attr.aria-label]="'Modifier ' + s.nom" matTooltip="Modifier"><mat-icon>edit</mat-icon></button>
              }
            </header>
            <dl>
              <dt>Hôte</dt>
              <dd><span class="sw-mono host sw-ellipsis">{{ s.nomHote }}</span><sw-copy [value]="s.nomHote" what="Nom d’hôte" /></dd>
              <dt>IP</dt>
              <dd>
                @if (s.adresseIP) { <span class="sw-mono">{{ s.adresseIP }}</span><sw-copy [value]="s.adresseIP" what="Adresse IP" /> }
                @else { <span class="sw-muted">—</span> }
              </dd>
            </dl>
            <p class="desc">{{ s.description || 'Sans description' }}</p>
            @if (canReadLogs()) {
              <footer>
                <a mat-button [routerLink]="['/journaux']" [queryParams]="{ requete: 'source:' + s.nomHote, plage: '24h' }">
                  <mat-icon>manage_search</mat-icon> Journaux 24 h
                </a>
              </footer>
            }
          </article>
        }
      </div>
    }
  `,
  styles: `
    :host { display: flex; flex-direction: column; gap: 16px; }
    .toolbar-card .sw-toolbar { border-bottom: 0; }
    .search { width: 300px; max-width: 100%; }
    .search mat-icon[matPrefix] { margin: 0 4px 0 10px; color: var(--sw-muted); }
    .chip-icon { font-size: 16px; width: 16px; height: 16px; }
    .grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(300px, 1fr)); gap: 14px; }
    .sys { display: flex; flex-direction: column; padding: 16px; gap: 12px; transition: border-color .15s; overflow: hidden; }
    .sys:hover { border-color: var(--sw-border-strong); }
    .sys header { display: flex; gap: 12px; align-items: center; }
    .type-icon { display: grid; place-items: center; width: 40px; height: 40px; border-radius: 10px; flex: none;
      background: var(--sw-accent-soft); color: var(--sw-accent); border: 1px solid var(--sw-border); }
    .title { flex: 1; min-width: 0; }
    h3 { margin: 0; font-size: 15px; font-weight: 600; }
    .type { font-size: 12px; color: var(--sw-muted); }
    dl { display: grid; grid-template-columns: 40px 1fr; gap: 4px 10px; margin: 0; align-items: center; }
    dt { color: var(--sw-muted); font-size: 12px; }
    dd { margin: 0; display: flex; align-items: center; gap: 2px; min-width: 0; }
    .host { color: var(--sw-text-strong); }
    .desc { margin: 0; font-size: 13px; color: var(--sw-muted); flex: 1; }
    footer { border-top: 1px solid var(--sw-border); margin: 0 -16px -16px; padding: 4px 8px; }
  `,
})
export class SystemesPage {
  readonly q = input<string>();
  readonly type = input<string>();

  protected readonly P = P;
  protected readonly info = typeInfo;
  private readonly api = inject(SystemesApi);
  private readonly auth = inject(AuthStore);
  private readonly router = inject(Router);
  private readonly dialog = inject(MatDialog);
  private readonly notifier = inject(Notifier);
  private readonly refresh = inject(RefreshStore);
  protected readonly canManage = computed(() => this.auth.has(P.SYSTEM_MANAGE));
  protected readonly canReadLogs = computed(() => this.auth.has(P.LOG_READ));

  protected readonly systemes = rxResource({ stream: () => this.api.list() });
  protected readonly all = computed(() => this.systemes.value() ?? []);
  protected readonly typesPresent = computed(() => {
    const counts = new Map<string, number>();
    for (const s of this.all()) counts.set(s.typeSysteme, (counts.get(s.typeSysteme) ?? 0) + 1);
    return [...counts].map(([type, count]) => ({ type, count })).sort((a, b) => b.count - a.count);
  });
  protected readonly rows = computed(() => {
    const q = (this.q() ?? '').trim().toLowerCase();
    const t = this.type();
    return this.all().filter(
      (s) => (!t || s.typeSysteme === t) && (!q || [s.nom, s.nomHote, s.adresseIP, s.description].some((v) => v?.toLowerCase().includes(q))),
    );
  });

  constructor() {
    reloadOnRefresh(this.systemes);
  }

  protected setType(t: string | null): void {
    void this.router.navigate([], { queryParams: { type: t }, queryParamsHandling: 'merge', replaceUrl: true });
  }

  protected setQuery(q: string): void {
    void this.router.navigate([], { queryParams: { q: q || null }, queryParamsHandling: 'merge', replaceUrl: true });
  }

  protected edit(s: SystemeDto | null): void {
    const existingHosts = this.all().filter((x) => x.id !== s?.id).map((x) => x.nomHote);
    openSystemeForm(this.dialog, { systeme: s, existingHosts }).afterClosed().subscribe((saved) => {
      if (!saved) return;
      this.notifier.success(s ? `Système « ${saved.nom} » mis à jour.` : `Système « ${saved.nom} » ajouté.`);
      this.refresh.refresh();
    });
  }
}
