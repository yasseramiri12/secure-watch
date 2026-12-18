import { DestroyRef, Injectable, effect, inject, signal, untracked } from '@angular/core';

const AUTO_KEY = 'securewatch.autoRefresh';
export const AUTO_REFRESH_MS = 60_000;

/**
 * Session-scoped refresh bus (provided by the Shell, destroyed at logout).
 *  - `tick` increments on manual refresh, after an analysis, and every 60 s when auto-refresh is on;
 *    pages call `reloadOnRefresh(...)` to reload their resources without flicker.
 *  - `now` is a coarse clock (15 s) for relative times ("il y a 2 min").
 */
@Injectable()
export class RefreshStore {
  readonly tick = signal(0);
  readonly lastRefresh = signal(new Date());
  readonly now = signal(Date.now());
  readonly auto = signal(readAuto());

  constructor() {
    const clock = setInterval(() => this.now.set(Date.now()), 15_000);
    const auto = setInterval(() => {
      if (this.auto() && document.visibilityState === 'visible') this.refresh();
    }, AUTO_REFRESH_MS);
    inject(DestroyRef).onDestroy(() => {
      clearInterval(clock);
      clearInterval(auto);
    });
    effect(() => {
      try {
        localStorage.setItem(AUTO_KEY, String(this.auto()));
      } catch {
        /* ignore */
      }
    });
  }

  refresh(): void {
    this.lastRefresh.set(new Date());
    this.now.set(Date.now());
    this.tick.update((t) => t + 1);
  }
}

function readAuto(): boolean {
  try {
    return localStorage.getItem(AUTO_KEY) !== 'false';
  } catch {
    return true;
  }
}

interface Reloadable {
  reload(): boolean;
}

/**
 * Call in an injection context (field initializer / constructor) of a page:
 *   reloadOnRefresh(this.alertes, this.stats);
 * Uses resource.reload() so the current value stays on screen while refreshing.
 */
export function reloadOnRefresh(...resources: Reloadable[]): void {
  const store = inject(RefreshStore, { optional: true });
  if (!store) return;
  let first = true;
  effect(() => {
    store.tick();
    if (first) {
      first = false;
      return;
    }
    untracked(() => resources.forEach((r) => r.reload()));
  });
}
