import { Component, computed, inject } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { rxResource } from '@angular/core/rxjs-interop';
import { ChartConfiguration } from 'chart.js';
import { of } from 'rxjs';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { AlertesApi } from '../../core/api/alertes.api';
import { IncidentsApi } from '../../core/api/incidents.api';
import { SEVERITES_ALERTE, STATUTS_INCIDENT } from '../../core/api/models';
import { AuthStore } from '../../core/auth/auth.store';
import { IfPermissionDirective } from '../../core/auth/if-permission.directive';
import { P } from '../../core/auth/permissions';
import { AnalysisStore } from '../../core/state/analysis.store';
import { RefreshStore, reloadOnRefresh } from '../../core/state/refresh.store';
import { SocCountersStore } from '../../core/state/soc-counters.store';
import { AvatarComponent } from '../../shared/avatar';
import { BadgeComponent, enumLabel } from '../../shared/badges';
import { ChartComponent, cssVar } from '../../shared/chart';
import { EmptyStateComponent } from '../../shared/empty-state';
import { KpiCardComponent } from '../../shared/kpi-card';
import { PageHeaderComponent } from '../../shared/page-header';
import { RelativeTimePipe } from '../../shared/relative-time.pipe';
import { SkeletonComponent } from '../../shared/skeleton';
import { ThemeStore } from '../../core/state/theme.store';

const SEVERITY_TOKENS = ['--sw-low', '--sw-med', '--sw-high', '--sw-crit'];
const STATUS_TOKENS = ['--sw-crit', '--sw-high', '--sw-low', '--sw-neutral'];

@Component({
  selector: 'sw-dashboard',
  imports: [
    RouterLink, MatButtonModule, MatIconModule, MatProgressSpinnerModule, IfPermissionDirective,
    AvatarComponent, BadgeComponent, ChartComponent, EmptyStateComponent, KpiCardComponent, PageHeaderComponent,
    RelativeTimePipe, SkeletonComponent,
  ],
  templateUrl: './dashboard.page.html',
  styleUrl: './dashboard.page.scss',
})
export class DashboardPage {
  protected readonly P = P;
  protected readonly auth = inject(AuthStore);
  protected readonly counters = inject(SocCountersStore);
  protected readonly analysis = inject(AnalysisStore);
  protected readonly refresh = inject(RefreshStore);
  private readonly theme = inject(ThemeStore);
  private readonly router = inject(Router);
  private readonly alertesApi = inject(AlertesApi);
  private readonly incidentsApi = inject(IncidentsApi);

  /** Feeds: only endpoints the user may call. */
  protected readonly criticalFeed = rxResource({
    params: () => this.auth.has(P.ALERT_READ),
    stream: ({ params }) => (params ? this.alertesApi.list({ severite: 'CRITIQUE', debut: 0, taille: 6 }) : of([])),
  });
  protected readonly incidentFeed = rxResource({
    params: () => this.auth.has(P.INCIDENT_READ),
    stream: ({ params }) => (params ? this.incidentsApi.list({ debut: 0, taille: 6 }) : of([])),
  });

  protected readonly greeting = computed(() => {
    const u = this.auth.user();
    const h = new Date(this.refresh.now()).getHours();
    const hello = h < 6 || h >= 18 ? 'Bonsoir' : 'Bonjour';
    return `${hello}${u?.prenom ? ', ' + u.prenom : ''}`;
  });

  protected readonly severityChart = computed<ChartConfiguration | null>(() => {
    const s = this.counters.alertStats.value();
    if (!s) return null;
    this.theme.theme();
    return {
      type: 'doughnut',
      data: {
        labels: SEVERITES_ALERTE.map(enumLabel),
        datasets: [{
          data: SEVERITES_ALERTE.map((k) => s[k] ?? 0),
          backgroundColor: SEVERITY_TOKENS.map(cssVar),
          borderColor: cssVar('--sw-surface'),
          borderWidth: 3,
          hoverOffset: 6,
        }],
      },
      options: {
        cutout: '68%',
        plugins: { legend: { position: 'right', labels: { usePointStyle: true, pointStyle: 'circle', padding: 14 } } },
      },
    };
  });

  protected readonly statusChart = computed<ChartConfiguration | null>(() => {
    const s = this.counters.incidentStats.value();
    if (!s) return null;
    this.theme.theme();
    const colors = STATUS_TOKENS.map(cssVar);
    return {
      type: 'bar',
      data: {
        labels: STATUTS_INCIDENT.map(enumLabel),
        datasets: [{
          data: STATUTS_INCIDENT.map((k) => s[k] ?? 0),
          backgroundColor: colors.map((c) => c + '33'),
          borderColor: colors,
          borderWidth: 1.5,
          borderRadius: 6,
          maxBarThickness: 48,
        }],
      },
      options: {
        plugins: { legend: { display: false } },
        scales: {
          y: { beginAtZero: true, ticks: { precision: 0 }, grid: { color: cssVar('--sw-border') } },
          x: { grid: { display: false } },
        },
      },
    };
  });

  protected readonly severityTotal = computed(() => this.counters.totalAlerts() ?? 0);

  constructor() {
    reloadOnRefresh(this.criticalFeed, this.incidentFeed);
  }

  protected openSeverity(index: number): void {
    void this.router.navigate(['/alertes'], { queryParams: { severite: SEVERITES_ALERTE[index] } });
  }

  protected openStatus(index: number): void {
    void this.router.navigate(['/incidents'], { queryParams: { statut: STATUTS_INCIDENT[index] } });
  }
}
