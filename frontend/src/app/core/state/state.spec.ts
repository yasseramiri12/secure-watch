import { registerLocaleData } from '@angular/common';
import localeFr from '@angular/common/locales/fr';
import { TestBed } from '@angular/core/testing';
import { ActivatedRouteSnapshot } from '@angular/router';
import { relativeTime } from '../../shared/relative-time.pipe';
import { summarize } from './analysis.store';
import { buildCrumbs } from './breadcrumb.store';
import { badgeLabel } from './soc-counters.store';
import { ThemeStore, readStoredTheme } from './theme.store';

registerLocaleData(localeFr); // as in app.config.ts

describe('ThemeStore', () => {
  beforeEach(() => localStorage.clear());

  it('defaults to the dark SOC theme and remembers the choice', () => {
    expect(readStoredTheme()).toBe('dark');
    const store = TestBed.inject(ThemeStore);
    TestBed.tick();
    expect(document.documentElement.classList.contains('theme-dark')).toBe(true);
    store.toggle();
    TestBed.tick();
    expect(document.documentElement.classList.contains('theme-light')).toBe(true);
    expect(document.documentElement.classList.contains('theme-dark')).toBe(false);
    expect(localStorage.getItem('securewatch.theme')).toBe('light');
    expect(readStoredTheme()).toBe('light');
  });
});

describe('counters and labels', () => {
  it('badgeLabel hides zero and caps bounded list counts', () => {
    expect(badgeLabel(null, false)).toBeNull();
    expect(badgeLabel(0, true)).toBeNull();
    expect(badgeLabel(7, true)).toBe('7');
    expect(badgeLabel(100, true)).toBe('99+');
    expect(badgeLabel(100, false)).toBe('100');
    expect(badgeLabel(1500, false)).toBe('999+');
  });

  it('summarize renders the four analysis counters', () => {
    expect(summarize({ logsAnalyses: 120, reglesDeclenchees: 2, alertesGenerees: 3, incidentsCrees: 1 })).toBe(
      '120 logs analysés · 2 règle(s) déclenchée(s) · 3 alerte(s) · 1 incident(s)',
    );
  });

  it('relativeTime formats server local dates in French', () => {
    const base = '2026-12-18T10:00:00';
    const t = new Date(base).getTime();
    expect(relativeTime(base, t + 10_000)).toBe('à l’instant');
    expect(relativeTime(base, t + 5 * 60_000)).toBe('il y a 5 minutes');
    expect(relativeTime(base, t + 3 * 3_600_000)).toBe('il y a 3 heures');
    expect(relativeTime(base, t + 30 * 86_400_000)).toBe('18/12/2026');
    expect(relativeTime(null, t)).toBe('—');
  });
});

describe('buildCrumbs', () => {
  const node = (path: string[], data: Record<string, string> | undefined, child: unknown = null) =>
    ({ url: path.map((p) => ({ path: p })), routeConfig: data ? { data } : {}, firstChild: child }) as unknown as ActivatedRouteSnapshot;

  it('uses each route’s own section/breadcrumb and links intermediate crumbs', () => {
    const leaf = node(['42'], { breadcrumb: 'Détail' });
    const list = node(['incidents'], { section: 'Supervision', breadcrumb: 'Incidents' }, leaf);
    const shell = node([], undefined, list);
    const root = node([], undefined, shell);
    expect(buildCrumbs(root)).toEqual([
      { label: 'Supervision', url: null },
      { label: 'Incidents', url: '/incidents' },
      { label: 'Détail', url: '/incidents/42' },
    ]);
  });
});
