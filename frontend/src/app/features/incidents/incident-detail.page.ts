import { Component, computed, effect, inject, input, linkedSignal, numberAttribute, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { rxResource } from '@angular/core/rxjs-interop';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Observable, filter, of } from 'rxjs';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatTooltipModule } from '@angular/material/tooltip';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatDialog } from '@angular/material/dialog';
import { UtilisateursApi } from '../../core/api/admin.api';
import { AlertesApi } from '../../core/api/alertes.api';
import { IncidentsApi } from '../../core/api/incidents.api';
import { HistoriqueIncidentDto, PRIORITES_INCIDENT, PrioriteIncident, StatutIncident } from '../../core/api/models';
import { AuthStore } from '../../core/auth/auth.store';
import { P } from '../../core/auth/permissions';
import { ApiError } from '../../core/http/error.interceptor';
import { silent } from '../../core/http/http-context';
import { Notifier } from '../../core/http/notifier';
import { BreadcrumbStore } from '../../core/state/breadcrumb.store';
import { RefreshStore, reloadOnRefresh } from '../../core/state/refresh.store';
import { AvatarComponent } from '../../shared/avatar';
import { BadgeComponent, enumLabel } from '../../shared/badges';
import { confirm } from '../../shared/confirm.dialog';
import { CopyButtonComponent } from '../../shared/copy-button';
import { EmptyStateComponent } from '../../shared/empty-state';
import { openLogInspector } from '../../shared/log-inspector.drawer';
import { RelativeTimePipe } from '../../shared/relative-time.pipe';
import { ServerDatePipe } from '../../shared/server-date.pipe';
import { SkeletonComponent } from '../../shared/skeleton';

/** Status changes allowed through PUT /statut (CLOTURE goes through POST /cloturer). */
const STATUTS_MODIFIABLES: StatutIncident[] = ['OUVERT', 'EN_COURS', 'RESOLU'];
/** Commentaire.CONTENU is VARCHAR(2000). */
export const COMMENT_MAX = 2000;

export interface TimelineEntry {
  key: string;
  icon: string;
  tone: 'accent' | 'crit' | 'high' | 'med' | 'low' | 'neutral';
  title: string;
  from: string | null;
  to: string | null;
  /** Values are enum codes rendered as badges (statut / priorité). */
  enumValues: boolean;
  date: string;
  author: string | null;
}

/** Builds the visual timeline: a synthetic "creation" entry followed by the server history (ASC). */
export function buildTimeline(
  incident: { dateCreation: string; alerteId: number | null },
  history: readonly HistoriqueIncidentDto[],
): TimelineEntry[] {
  const entries: TimelineEntry[] = [
    {
      key: 'creation',
      icon: 'add_circle',
      tone: 'accent',
      title: incident.alerteId ? `Incident ouvert depuis l’alerte #${incident.alerteId}` : 'Incident ouvert',
      from: null,
      to: null,
      enumValues: false,
      date: incident.dateCreation,
      author: null,
    },
  ];
  for (const h of history) {
    const base = { key: `h${h.id}`, from: h.ancienneValeur, to: h.nouvelleValeur, date: h.dateAction, author: h.auteurNomUtilisateur };
    switch (h.action) {
      case 'ASSIGNATION':
        entries.push({ ...base, icon: 'person_add', tone: 'med', title: h.ancienneValeur ? 'Réassigné' : 'Assigné', enumValues: false });
        break;
      case 'CHANGEMENT_STATUT':
        entries.push({ ...base, icon: 'swap_horiz', tone: 'high', title: 'Statut modifié', enumValues: true });
        break;
      case 'CHANGEMENT_PRIORITE':
        entries.push({ ...base, icon: 'flag', tone: 'high', title: 'Priorité modifiée', enumValues: true });
        break;
      case 'CLOTURE':
        entries.push({ ...base, icon: 'lock', tone: 'neutral', title: 'Incident clôturé', enumValues: true });
        break;
      default:
        entries.push({ ...base, icon: 'history', tone: 'neutral', title: h.action, enumValues: false });
    }
  }
  return entries;
}

@Component({
  selector: 'sw-incident-detail',
  imports: [
    RouterLink, ReactiveFormsModule, MatButtonModule, MatIconModule, MatFormFieldModule, MatInputModule, MatSelectModule,
    MatTooltipModule, MatProgressBarModule, AvatarComponent, BadgeComponent, CopyButtonComponent, EmptyStateComponent,
    RelativeTimePipe, ServerDatePipe, SkeletonComponent,
  ],
  templateUrl: './incident-detail.page.html',
  styleUrl: './incident-detail.page.scss',
})
export class IncidentDetailPage {
  readonly id = input.required({ transform: numberAttribute });

  protected readonly P = P;
  protected readonly label = enumLabel;
  protected readonly statuts = STATUTS_MODIFIABLES;
  protected readonly priorites = PRIORITES_INCIDENT;
  protected readonly commentMax = COMMENT_MAX;
  private readonly api = inject(IncidentsApi);
  private readonly alertesApi = inject(AlertesApi);
  private readonly usersApi = inject(UtilisateursApi);
  protected readonly auth = inject(AuthStore);
  private readonly dialog = inject(MatDialog);
  private readonly notifier = inject(Notifier);
  private readonly breadcrumbs = inject(BreadcrumbStore);
  protected readonly refresh = inject(RefreshStore);

  protected readonly incident = rxResource({ params: () => this.id(), stream: ({ params }) => this.api.get(params, silent()) });
  protected readonly comments = rxResource({ params: () => this.id(), stream: ({ params }) => this.api.comments(params) });
  protected readonly history = rxResource({ params: () => this.id(), stream: ({ params }) => this.api.history(params) });
  protected readonly alerte = rxResource({
    params: () => (this.auth.has(P.ALERT_READ) ? (this.incident.value()?.alerteId ?? undefined) : undefined),
    stream: ({ params }) => this.alertesApi.get(params, silent()),
  });
  /** The assignee picker needs USER_READ (INCIDENT_MANAGER, ADMIN); "M'assigner" only needs INCIDENT_ASSIGN. */
  private readonly users = rxResource({
    params: () => this.auth.has(P.INCIDENT_ASSIGN, P.USER_READ),
    stream: ({ params }) => (params ? this.usersApi.list() : of([])),
  });
  protected readonly activeUsers = computed(() => (this.users.value() ?? []).filter((u) => u.actif));

  protected readonly closed = computed(() => this.incident.value()?.statut === 'CLOTURE');
  protected readonly canUpdate = computed(() => this.auth.has(P.INCIDENT_UPDATE) && !this.closed());
  protected readonly canAssign = computed(() => this.auth.has(P.INCIDENT_ASSIGN) && !this.closed());
  protected readonly canPickAssignee = computed(() => this.canAssign() && this.auth.has(P.USER_READ));
  protected readonly canClose = computed(() => this.auth.has(P.INCIDENT_CLOSE) && !this.closed());
  protected readonly canComment = computed(() => this.auth.has(P.INCIDENT_UPDATE) && !this.closed());
  protected readonly assignedToMe = computed(() => {
    const i = this.incident.value();
    return !!i && i.assigneAId === this.auth.user()?.id;
  });
  protected readonly busy = signal(false);
  protected readonly assigneeName = computed(
    () => this.activeUsers().find((u) => u.id === this.assigneModel())?.nomUtilisateur ?? this.incident.value()?.assigneANomUtilisateur ?? '',
  );

  /** Select models follow the server value and can be rolled back after a refused change. */
  protected readonly statutModel = linkedSignal(() => this.incident.value()?.statut ?? null);
  protected readonly prioriteModel = linkedSignal(() => this.incident.value()?.priorite ?? null);
  protected readonly assigneModel = linkedSignal(() => this.incident.value()?.assigneAId ?? null);

  protected readonly timeline = computed(() => {
    const i = this.incident.value();
    return i ? buildTimeline(i, this.history.value() ?? []) : [];
  });

  protected readonly commentForm = inject(NonNullableFormBuilder).group({
    contenu: ['', [Validators.required, Validators.maxLength(COMMENT_MAX)]],
  });
  protected readonly commentLength = signal(0);

  constructor() {
    reloadOnRefresh(this.incident, this.comments, this.history);
    effect(() => this.breadcrumbs.setLeaf(this.incident.value()?.reference ?? `Incident #${this.id()}`));
    this.commentForm.controls.contenu.valueChanges.subscribe((v) => this.commentLength.set(v.length));
    effect(() => {
      const ctl = this.commentForm.controls.contenu;
      if (this.canComment()) ctl.enable({ emitEvent: false });
      else ctl.disable({ emitEvent: false });
    });
  }

  protected isNotFound(e: unknown): boolean {
    return e instanceof ApiError && e.status === 404;
  }

  protected isMine(auteurId: number): boolean {
    return auteurId === this.auth.user()?.id;
  }

  setStatus(statut: StatutIncident): void {
    const previous = this.incident.value()?.statut ?? null;
    this.statutModel.set(statut);
    this.mutate(this.api.setStatus(this.id(), statut), `Statut : ${enumLabel(statut)}`, () => this.statutModel.set(previous));
  }

  setPriority(priorite: PrioriteIncident): void {
    const previous = this.incident.value()?.priorite ?? null;
    this.prioriteModel.set(priorite);
    this.mutate(this.api.setPriority(this.id(), priorite), `Priorité : ${enumLabel(priorite)}`, () => this.prioriteModel.set(previous));
  }

  assign(analysteId: number): void {
    const previous = this.incident.value()?.assigneAId ?? null;
    this.assigneModel.set(analysteId);
    const name = this.activeUsers().find((u) => u.id === analysteId)?.nomUtilisateur ?? 'l’analyste';
    this.mutate(this.api.assign(this.id(), analysteId), `Incident assigné à ${name}.`, () => this.assigneModel.set(previous));
  }

  assignToMe(): void {
    const me = this.auth.user();
    if (!me) return;
    this.mutate(this.api.assign(this.id(), me.id), 'Incident assigné à vous-même.');
  }

  close(): void {
    const i = this.incident.value();
    if (!i) return;
    confirm(this.dialog, {
      title: `Clôturer ${i.reference} ?`,
      message: 'Un incident clôturé est figé : statut, priorité, assignation et commentaires ne pourront plus être modifiés.',
      confirm: 'Clôturer définitivement',
      danger: true,
      icon: 'lock',
    })
      .pipe(filter(Boolean))
      .subscribe(() => this.mutate(this.api.close(this.id()), `${i.reference} clôturé.`));
  }

  addComment(): void {
    const contenu = this.commentForm.getRawValue().contenu.trim();
    if (!contenu || this.commentForm.invalid || this.busy()) return;
    this.busy.set(true);
    this.api.addComment(this.id(), contenu).subscribe({
      next: () => {
        this.busy.set(false);
        this.commentForm.reset();
        this.comments.reload();
      },
      error: () => this.busy.set(false),
    });
  }

  protected onComposerKey(e: KeyboardEvent): void {
    if (e.key === 'Enter' && (e.ctrlKey || e.metaKey)) {
      e.preventDefault();
      this.addComment();
    }
  }

  protected inspect(id: string): void {
    openLogInspector(this.dialog, { id });
  }

  private mutate(call: Observable<void>, message: string, rollback?: () => void): void {
    this.busy.set(true);
    call.subscribe({
      next: () => {
        this.busy.set(false);
        this.notifier.success(message);
        // Reloads this incident (history included) and the session counters (sidebar badges, KPIs).
        this.refresh.refresh();
      },
      error: () => {
        this.busy.set(false);
        rollback?.();
      },
    });
  }
}
