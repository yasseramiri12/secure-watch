import { Component, computed, inject, signal } from '@angular/core';
import { formatDate, KeyValuePipe } from '@angular/common';
import { rxResource } from '@angular/core/rxjs-interop';
import { MAT_DIALOG_DATA, MatDialog, MatDialogModule } from '@angular/material/dialog';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { map, of } from 'rxjs';
import { LogsApi } from '../core/api/logs.api';
import { silent } from '../core/http/http-context';
import { ApiError } from '../core/http/error.interceptor';
import { parseServerUtc } from '../core/util/dates';
import { LogView, fromLog } from '../core/util/log-view';
import { BadgeComponent } from './badges';
import { CopyButtonComponent } from './copy-button';
import { EmptyStateComponent } from './empty-state';
import { SkeletonComponent } from './skeleton';

/** Either an already loaded event (journaux) or a Graylog message id to fetch (alertes, incidents). */
export type LogInspectorData = { view: LogView } | { id: string };

/**
 * Right-hand drawer showing a full Graylog event: level, timestamps (local + UTC), source,
 * complete message and every additional field, with copy actions and a field filter.
 */
@Component({
  selector: 'sw-log-inspector',
  imports: [
    KeyValuePipe, MatDialogModule, MatButtonModule, MatIconModule, MatFormFieldModule, MatInputModule,
    BadgeComponent, CopyButtonComponent, EmptyStateComponent, SkeletonComponent,
  ],
  template: `
    <header class="dh">
      <div class="dh-title">
        <mat-icon>plagiarism</mat-icon>
        <div>
          <h2>Inspecteur d’événement</h2>
          <span class="sw-mono sw-muted">{{ requestedId() }}</span>
        </div>
      </div>
      <button mat-icon-button mat-dialog-close aria-label="Fermer l’inspecteur"><mat-icon>close</mat-icon></button>
    </header>

    <div class="db">
      @if (log.isLoading()) {
        <sw-skeleton variant="block" [rows]="8" [cols]="2" [height]="36" />
      } @else if (log.error()) {
        <sw-empty-state icon="cloud_off" tone="error" title="Événement indisponible" [message]="errorMessage()" />
      } @else if (log.value(); as l) {
        <section class="meta">
          <div class="meta-row"><span>Niveau</span><sw-badge [value]="l.niveau" /></div>
          <div class="meta-row"><span>Horodatage</span><span class="sw-mono">{{ local(l.timestamp) }}</span></div>
          <div class="meta-row"><span>UTC</span><span class="sw-mono sw-muted">{{ l.timestamp }}Z</span></div>
          <div class="meta-row"><span>Source</span><span class="sw-mono">{{ l.source ?? '—' }}</span><sw-copy [value]="l.source" what="Source" /></div>
          <div class="meta-row"><span>ID Graylog</span><span class="sw-mono">{{ l.id }}</span><sw-copy [value]="l.id" what="Identifiant" /></div>
        </section>

        <section>
          <div class="sec-head"><h3>Message</h3><sw-copy [value]="l.message" what="Message" /></div>
          <pre class="msg sw-mono">{{ l.message ?? '—' }}</pre>
        </section>

        <section>
          <div class="sec-head">
            <h3>Champs ({{ fieldCount() }})</h3>
            <mat-form-field class="filter" subscriptSizing="dynamic">
              <mat-icon matPrefix>filter_list</mat-icon>
              <input matInput placeholder="Filtrer les champs" [value]="filter()" (input)="filter.set($any($event.target).value)" aria-label="Filtrer les champs" />
            </mat-form-field>
          </div>
          <dl class="fields">
            @for (f of filteredFields() | keyvalue; track f.key) {
              <dt class="sw-mono">{{ f.key }}</dt>
              <dd><span class="sw-mono">{{ f.value }}</span><sw-copy [value]="f.value" [what]="f.key" /></dd>
            } @empty {
              <p class="sw-muted">Aucun champ.</p>
            }
          </dl>
        </section>
      }
    </div>
  `,
  styles: `
    :host { display: flex; flex-direction: column; height: 100%; background: var(--sw-surface); }
    .dh { display: flex; justify-content: space-between; align-items: center; padding: 16px 20px; border-bottom: 1px solid var(--sw-border); }
    .dh-title { display: flex; gap: 12px; align-items: center; }
    .dh-title mat-icon { color: var(--sw-accent); }
    h2 { margin: 0; font-size: 16px; }
    .db { flex: 1; overflow: auto; padding: 16px 20px 32px; display: flex; flex-direction: column; gap: 20px; }
    .meta { display: grid; gap: 8px; padding: 14px; border: 1px solid var(--sw-border); border-radius: 10px; background: var(--sw-surface-2); }
    .meta-row { display: grid; grid-template-columns: 110px auto auto; justify-content: start; align-items: center; gap: 8px; min-height: 28px; }
    .meta-row > span:first-child { color: var(--sw-muted); font-size: 12px; text-transform: uppercase; letter-spacing: .05em; }
    .sec-head { display: flex; justify-content: space-between; align-items: center; gap: 12px; margin-bottom: 8px; }
    h3 { margin: 0; font-size: 13px; text-transform: uppercase; letter-spacing: .06em; color: var(--sw-muted); }
    .msg { margin: 0; padding: 14px; white-space: pre-wrap; word-break: break-word; border-radius: 10px;
      background: var(--sw-bg); border: 1px solid var(--sw-border); color: var(--sw-text-strong); line-height: 1.55; }
    .filter { width: 220px; }
    .fields { display: grid; grid-template-columns: minmax(120px, 34%) 1fr; margin: 0; border: 1px solid var(--sw-border); border-radius: 10px; overflow: hidden; }
    dt, dd { padding: 8px 12px; border-bottom: 1px solid var(--sw-border); margin: 0; }
    dt { color: var(--sw-muted); background: var(--sw-surface-2); word-break: break-all; }
    dd { display: flex; justify-content: space-between; align-items: center; gap: 8px; word-break: break-all; }
  `,
})
export class LogInspectorDrawer {
  private readonly data = inject<LogInspectorData>(MAT_DIALOG_DATA);
  private readonly api = inject(LogsApi);
  protected readonly filter = signal('');

  protected readonly requestedId = computed(() => ('id' in this.data ? this.data.id : this.data.view.id));

  protected readonly log = rxResource({
    stream: () =>
      'view' in this.data
        ? of(this.data.view)
        : this.api.details(this.data.id, silent()).pipe(map(fromLog)),
  });

  protected readonly fieldCount = computed(() => Object.keys(this.log.value()?.fields ?? {}).length);
  protected readonly filteredFields = computed(() => {
    const f = this.filter().trim().toLowerCase();
    const fields = this.log.value()?.fields ?? {};
    if (!f) return fields;
    return Object.fromEntries(Object.entries(fields).filter(([k, v]) => k.toLowerCase().includes(f) || v.toLowerCase().includes(f)));
  });

  protected errorMessage(): string {
    const e = this.log.error();
    if (e instanceof ApiError) {
      if (e.status === 404) return 'Cet événement n’est plus disponible dans Graylog (rétention ou index supprimé).';
      return e.message;
    }
    return 'Impossible de charger l’événement.';
  }

  protected local(ts: string): string {
    const d = parseServerUtc(ts);
    return d ? formatDate(d, 'dd/MM/yyyy HH:mm:ss.SSS', 'fr-FR') : '—';
  }
}

export function openLogInspector(dialog: MatDialog, data: LogInspectorData) {
  return dialog.open(LogInspectorDrawer, {
    data,
    panelClass: 'sw-drawer-panel',
    position: { right: '0', top: '0' },
    height: '100vh',
    width: 'min(720px, 100vw)',
    maxWidth: '100vw',
    autoFocus: 'dialog',
    enterAnimationDuration: 0,
  });
}
