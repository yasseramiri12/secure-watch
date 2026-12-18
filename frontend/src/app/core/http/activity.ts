import { HttpInterceptorFn } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { finalize } from 'rxjs';

/** Counts in-flight HTTP calls to drive the global activity indicator in the topbar. */
@Injectable({ providedIn: 'root' })
export class HttpActivity {
  private readonly pending = signal(0);
  readonly busy = computed(() => this.pending() > 0);
  start(): void {
    this.pending.update((n) => n + 1);
  }
  stop(): void {
    this.pending.update((n) => Math.max(0, n - 1));
  }
}

export const activityInterceptor: HttpInterceptorFn = (req, next) => {
  const activity = inject(HttpActivity);
  activity.start();
  return next(req).pipe(finalize(() => activity.stop()));
};
