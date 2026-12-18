import { Component, computed, effect, inject, signal } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { BreakpointObserver } from '@angular/cdk/layout';
import { toSignal } from '@angular/core/rxjs-interop';
import { map } from 'rxjs';
import { MatSidenavModule } from '@angular/material/sidenav';
import { MatIconModule } from '@angular/material/icon';
import { MatButtonModule } from '@angular/material/button';
import { MatMenuModule } from '@angular/material/menu';
import { MatTooltipModule } from '@angular/material/tooltip';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatSlideToggleModule } from '@angular/material/slide-toggle';
import { AuthStore } from '../core/auth/auth.store';
import { P } from '../core/auth/permissions';
import { IfPermissionDirective } from '../core/auth/if-permission.directive';
import { HttpActivity } from '../core/http/activity';
import { AnalysisStore } from '../core/state/analysis.store';
import { BreadcrumbStore } from '../core/state/breadcrumb.store';
import { RefreshStore } from '../core/state/refresh.store';
import { SocCountersStore, badgeLabel } from '../core/state/soc-counters.store';
import { ThemeStore } from '../core/state/theme.store';
import { AvatarComponent } from '../shared/avatar';
import { RelativeTimePipe } from '../shared/relative-time.pipe';
import { LogoComponent } from './logo';
import { NAV_GROUPS, NavItem } from './nav';

const COLLAPSE_KEY = 'securewatch.navCollapsed';

@Component({
  selector: 'sw-shell',
  imports: [
    RouterOutlet, RouterLink, RouterLinkActive,
    MatSidenavModule, MatIconModule, MatButtonModule, MatMenuModule, MatTooltipModule,
    MatProgressBarModule, MatProgressSpinnerModule, MatSlideToggleModule,
    IfPermissionDirective, AvatarComponent, LogoComponent, RelativeTimePipe,
  ],
  // Session-scoped state: created at login, destroyed at logout; visible to every child route.
  providers: [RefreshStore, SocCountersStore, AnalysisStore],
  templateUrl: './shell.html',
  styleUrl: './shell.scss',
})
export class Shell {
  protected readonly P = P;
  protected readonly auth = inject(AuthStore);
  protected readonly theme = inject(ThemeStore);
  protected readonly refresh = inject(RefreshStore);
  protected readonly counters = inject(SocCountersStore);
  protected readonly analysis = inject(AnalysisStore);
  protected readonly activity = inject(HttpActivity);
  protected readonly breadcrumbs = inject(BreadcrumbStore);

  protected readonly isHandset = toSignal(
    inject(BreakpointObserver).observe('(max-width: 959px)').pipe(map((r) => r.matches)),
    { initialValue: false },
  );
  protected readonly collapsed = signal(readCollapsed());
  protected readonly rail = computed(() => this.collapsed() && !this.isHandset());

  /** Groups filtered by permission; empty groups disappear. */
  protected readonly groups = computed(() => {
    this.auth.permissions();
    return NAV_GROUPS.map((g) => ({ ...g, items: g.items.filter((i) => !i.permission || this.auth.has(i.permission)) })).filter(
      (g) => g.items.length,
    );
  });

  protected readonly fullName = computed(() => {
    const u = this.auth.user();
    const name = [u?.prenom, u?.nom].filter(Boolean).join(' ');
    return name || u?.nomUtilisateur || '';
  });

  constructor() {
    this.breadcrumbs.refresh();
    effect(() => {
      try {
        localStorage.setItem(COLLAPSE_KEY, String(this.collapsed()));
      } catch {
        /* ignore */
      }
    });
  }

  protected badge(item: NavItem): { text: string; tone: string; aria: string } | null {
    if (item.badge === 'criticalAlerts') {
      const text = badgeLabel(this.counters.criticalAlerts(), this.counters.capped());
      return text ? { text, tone: 'crit', aria: `${text} alertes critiques` } : null;
    }
    if (item.badge === 'activeIncidents') {
      const text = badgeLabel(this.counters.activeIncidents(), this.counters.capped());
      return text ? { text, tone: 'high', aria: `${text} incidents ouverts ou en cours` } : null;
    }
    return null;
  }
}

function readCollapsed(): boolean {
  try {
    return localStorage.getItem(COLLAPSE_KEY) === 'true';
  } catch {
    return false;
  }
}
