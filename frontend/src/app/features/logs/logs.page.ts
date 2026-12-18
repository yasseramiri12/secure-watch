import { Component, computed, effect, inject, input, numberAttribute, untracked } from '@angular/core';
import { Router } from '@angular/router';
import { rxResource } from '@angular/core/rxjs-interop';
import { FormControl, NonNullableFormBuilder, ReactiveFormsModule } from '@angular/forms';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatTooltipModule } from '@angular/material/tooltip';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatDialog } from '@angular/material/dialog';
import { LogsApi } from '../../core/api/logs.api';
import { GraylogMessageDto } from '../../core/api/models';
import { ApiError } from '../../core/http/error.interceptor';
import { RefreshStore, reloadOnRefresh } from '../../core/state/refresh.store';
import { toIsoInstant } from '../../core/util/dates';
import { fromGraylogMessage } from '../../core/util/log-view';
import { BadgeComponent } from '../../shared/badges';
import { EmptyStateComponent } from '../../shared/empty-state';
import { openLogInspector } from '../../shared/log-inspector.drawer';
import { PageHeaderComponent } from '../../shared/page-header';
import { ServerDatePipe } from '../../shared/server-date.pipe';
import { SkeletonComponent } from '../../shared/skeleton';

export const RANGES = [
  { key: '15m', label: '15 min', long: '15 dernières minutes', minutes: 15 },
  { key: '1h', label: '1 h', long: 'Dernière heure', minutes: 60 },
  { key: '24h', label: '24 h', long: 'Dernières 24 heures', minutes: 1440 },
  { key: '7j', label: '7 j', long: '7 derniers jours', minutes: 10080 },
] as const;
export type RangeKey = (typeof RANGES)[number]['key'] | 'custom';
/** LogResource.LIMITE_MAX = 500 */
const LIMITS = [25, 50, 100, 200, 500];

/** Resolves the [debut, fin] window sent to /logs/evenements (ISO instants, UTC). */
export function resolveWindow(plage: RangeKey, debut: string | undefined, fin: string | undefined, now: Date) {
  if (plage === 'custom') return { debut, fin };
  const minutes = RANGES.find((r) => r.key === plage)?.minutes ?? 60;
  return { debut: toIsoInstant(new Date(now.getTime() - minutes * 60_000)), fin: toIsoInstant(now) };
}

/** "2026-12-18T10:15" (datetime-local, browser time) <-> ISO instant. */
function localInputToIso(v: string | null): string | undefined {
  if (!v) return undefined;
  const d = new Date(v);
  return isNaN(d.getTime()) ? undefined : d.toISOString();
}
function isoToLocalInput(iso: string | undefined): string {
  if (!iso) return '';
  const d = new Date(iso);
  if (isNaN(d.getTime())) return '';
  const pad = (n: number) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}`;
}

@Component({
  selector: 'sw-logs',
  imports: [
    ReactiveFormsModule, MatFormFieldModule, MatInputModule, MatSelectModule, MatButtonModule, MatIconModule, MatTooltipModule,
    MatPaginatorModule, MatProgressBarModule, BadgeComponent, EmptyStateComponent, PageHeaderComponent, ServerDatePipe,
    SkeletonComponent,
  ],
  templateUrl: './logs.page.html',
  styleUrl: './logs.page.scss',
})
export class LogsPage {
  /** URL state (withComponentInputBinding). `message` opens that Graylog event in the inspector. */
  readonly requete = input<string>();
  readonly plage = input<string>();
  readonly debut = input<string>();
  readonly fin = input<string>();
  readonly offset = input(0, { transform: numberAttribute });
  readonly limit = input(50, { transform: numberAttribute });
  readonly message = input<string>();

  private readonly api = inject(LogsApi);
  private readonly router = inject(Router);
  private readonly dialog = inject(MatDialog);
  protected readonly refresh = inject(RefreshStore);
  protected readonly ranges = RANGES;
  protected readonly limits = LIMITS;
  protected readonly columns = ['timestamp', 'niveau', 'source', 'ip', 'user', 'message'];

  protected readonly plageValue = computed<RangeKey>(() => {
    const p = this.plage();
    return p === 'custom' || RANGES.some((r) => r.key === p) ? (p as RangeKey) : '15m';
  });
  protected readonly limitValue = computed(() => Math.min(500, Math.max(1, Math.trunc(this.limit() || 50))));
  protected readonly offsetValue = computed(() => Math.max(0, Math.trunc(this.offset() || 0)));

  protected readonly form = inject(NonNullableFormBuilder).group({
    requete: '',
    plage: new FormControl<RangeKey>('15m', { nonNullable: true }),
    debut: '',
    fin: '',
    limit: 50,
  });

  protected readonly page = rxResource({
    params: () => ({
      requete: this.requete()?.trim() || undefined,
      plage: this.plageValue(),
      debut: this.debut(),
      fin: this.fin(),
      offset: this.offsetValue(),
      limit: this.limitValue(),
    }),
    stream: ({ params }) => {
      // Relative windows are re-evaluated on every load (manual search, pagination, auto-refresh).
      const w = resolveWindow(params.plage, params.debut, params.fin, new Date());
      return this.api.searchEvents({ requete: params.requete, debut: w.debut, fin: w.fin, offset: params.offset, limit: params.limit });
    },
  });

  protected readonly messages = computed<GraylogMessageDto[]>(() => this.page.value()?.messages ?? []);
  protected readonly rangeLabel = computed(() => {
    if (this.plageValue() !== 'custom') return RANGES.find((r) => r.key === this.plageValue())!.long;
    return 'Période personnalisée';
  });
  protected readonly graylogDown = computed(() => {
    const e = this.page.error();
    return e instanceof ApiError && e.status === 502;
  });

  constructor() {
    reloadOnRefresh(this.page);
    // URL -> form (back/forward, deep links).
    effect(() => {
      const v = {
        requete: this.requete() ?? '',
        plage: this.plageValue(),
        debut: isoToLocalInput(this.debut()),
        fin: isoToLocalInput(this.fin()),
        limit: this.limitValue(),
      };
      untracked(() => this.form.setValue(v, { emitEvent: false }));
    });
    // ?message=<id> opens the inspector (links from alerts / incidents).
    effect(() => {
      const id = this.message();
      if (!id) return;
      untracked(() =>
        openLogInspector(this.dialog, { id })
          .afterClosed()
          .subscribe(() => this.patchUrl({ message: null }, true)),
      );
    });
  }

  protected setRange(key: RangeKey): void {
    this.form.controls.plage.setValue(key);
    if (key === 'custom') {
      if (!this.form.controls.debut.value || !this.form.controls.fin.value) {
        const now = new Date();
        this.form.patchValue({
          debut: isoToLocalInput(new Date(now.getTime() - 3_600_000).toISOString()),
          fin: isoToLocalInput(now.toISOString()),
        });
      }
      return; // wait for "Rechercher"
    }
    this.search();
  }

  protected customInvalid(): string | null {
    const { plage, debut, fin } = this.form.getRawValue();
    if (plage !== 'custom') return null;
    if (!debut || !fin) return 'Indiquez un début et une fin.';
    if (new Date(debut).getTime() >= new Date(fin).getTime()) return 'Le début doit précéder la fin.';
    return null;
  }

  protected search(): void {
    if (this.customInvalid()) return;
    const v = this.form.getRawValue();
    const custom = v.plage === 'custom';
    const next = {
      requete: v.requete.trim() || null,
      plage: v.plage === '15m' ? null : v.plage,
      debut: custom ? (localInputToIso(v.debut) ?? null) : null,
      fin: custom ? (localInputToIso(v.fin) ?? null) : null,
      limit: v.limit === 50 ? null : v.limit,
      offset: null,
    };
    const unchanged =
      (next.requete ?? undefined) === (this.requete()?.trim() || undefined) &&
      v.plage === this.plageValue() &&
      (next.debut ?? undefined) === (custom ? this.debut() : undefined) &&
      (next.fin ?? undefined) === (custom ? this.fin() : undefined) &&
      v.limit === this.limitValue() &&
      this.offsetValue() === 0;
    if (unchanged) this.page.reload();
    else this.patchUrl(next);
  }

  protected clearQuery(): void {
    this.form.controls.requete.setValue('');
    this.search();
  }

  protected paginate(e: PageEvent): void {
    this.patchUrl({ offset: e.pageIndex * e.pageSize || null, limit: e.pageSize === 50 ? null : e.pageSize });
  }

  protected inspect(m: GraylogMessageDto): void {
    openLogInspector(this.dialog, { view: fromGraylogMessage(m) });
  }

  private patchUrl(params: Record<string, string | number | null>, replaceUrl = false): void {
    void this.router.navigate([], { queryParams: params, queryParamsHandling: 'merge', replaceUrl });
  }
}

