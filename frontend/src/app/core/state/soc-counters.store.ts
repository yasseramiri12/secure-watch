import { Injectable, computed, inject } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { forkJoin, map, of } from 'rxjs';
import { AlertesApi } from '../api/alertes.api';
import { IncidentsApi } from '../api/incidents.api';
import { ReglesApi, SystemesApi } from '../api/referentiel.api';
import { AuthStore } from '../auth/auth.store';
import { P } from '../auth/permissions';
import { reloadOnRefresh } from './refresh.store';

/** Max page size accepted by /alertes and /incidents (AlerteRepository / IncidentRepository). */
const PAGE_MAX = 100;

/**
 * Session-scoped SOC counters shared by the sidebar badges and the dashboard KPIs.
 * Each counter only calls endpoints the user may call:
 *  - with STATS_READ: /alertes/statistiques and /incidents/statistiques (exact numbers);
 *  - without it: bounded list calls (badge shows "99+" past the page limit).
 */
@Injectable()
export class SocCountersStore {
  private readonly auth = inject(AuthStore);
  private readonly alertesApi = inject(AlertesApi);
  private readonly incidentsApi = inject(IncidentsApi);
  private readonly systemesApi = inject(SystemesApi);
  private readonly reglesApi = inject(ReglesApi);

  readonly canStats = computed(() => this.auth.has(P.STATS_READ));

  readonly alertStats = rxResource({
    params: () => this.canStats(),
    stream: ({ params }) => (params ? this.alertesApi.stats() : of(null)),
  });
  readonly incidentStats = rxResource({
    params: () => this.canStats(),
    stream: ({ params }) => (params ? this.incidentsApi.stats() : of(null)),
  });

  /** Fallback counters when STATS_READ is missing. */
  private readonly fallback = rxResource({
    params: () => ({
      stats: this.canStats(),
      alerts: this.auth.has(P.ALERT_READ),
      incidents: this.auth.has(P.INCIDENT_READ),
    }),
    stream: ({ params }) => {
      if (params.stats) return of(null);
      return forkJoin({
        critical: params.alerts
          ? this.alertesApi.list({ severite: 'CRITIQUE', debut: 0, taille: PAGE_MAX }).pipe(map((l) => l.length))
          : of(null),
        open: params.incidents
          ? this.incidentsApi.list({ statut: 'OUVERT', debut: 0, taille: PAGE_MAX }).pipe(map((l) => l.length))
          : of(null),
        inProgress: params.incidents
          ? this.incidentsApi.list({ statut: 'EN_COURS', debut: 0, taille: PAGE_MAX }).pipe(map((l) => l.length))
          : of(null),
      });
    },
  });

  readonly systemes = rxResource({
    params: () => this.auth.has(P.SYSTEM_READ),
    stream: ({ params }) => (params ? this.systemesApi.list() : of(null)),
  });
  readonly regles = rxResource({
    params: () => this.auth.has(P.RULE_READ),
    stream: ({ params }) => (params ? this.reglesApi.list() : of(null)),
  });

  readonly totalAlerts = computed(() => sum(this.alertStats.value()));
  readonly criticalAlerts = computed<number | null>(() => {
    const s = this.alertStats.value();
    if (s) return s.CRITIQUE ?? 0;
    return this.fallback.value()?.critical ?? null;
  });
  readonly openIncidents = computed<number | null>(() => {
    const s = this.incidentStats.value();
    if (s) return s.OUVERT ?? 0;
    return this.fallback.value()?.open ?? null;
  });
  readonly inProgressIncidents = computed<number | null>(() => {
    const s = this.incidentStats.value();
    if (s) return s.EN_COURS ?? 0;
    return this.fallback.value()?.inProgress ?? null;
  });
  /** OUVERT + EN_COURS */
  readonly activeIncidents = computed<number | null>(() => {
    const o = this.openIncidents();
    const e = this.inProgressIncidents();
    return o === null && e === null ? null : (o ?? 0) + (e ?? 0);
  });
  readonly systemCount = computed(() => this.systemes.value()?.length ?? null);
  readonly activeRules = computed(() => this.regles.value()?.filter((r) => r.active).length ?? null);
  readonly totalRules = computed(() => this.regles.value()?.length ?? null);
  /** True while the stats behind a capped list count may be truncated. */
  readonly capped = computed(() => !this.canStats());

  constructor() {
    reloadOnRefresh(this.alertStats, this.incidentStats, this.fallback, this.systemes, this.regles);
  }
}

function sum(stats: Partial<Record<string, number>> | null | undefined): number | null {
  if (!stats) return null;
  return Object.values(stats).reduce<number>((a, b) => a + (b ?? 0), 0);
}

/** "99+" once a bounded list count reaches the page limit. */
export function badgeLabel(count: number | null, capped: boolean): string | null {
  if (count === null || count === 0) return null;
  if (capped && count >= PAGE_MAX) return '99+';
  return count > 999 ? '999+' : String(count);
}
