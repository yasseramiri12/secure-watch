import { Injectable, inject, signal } from '@angular/core';
import { ActivatedRouteSnapshot, NavigationEnd, NavigationStart, Router } from '@angular/router';
import { filter } from 'rxjs';

export interface Crumb {
  label: string;
  url: string | null;
}

/**
 * Builds the topbar breadcrumb from the routes' OWN `data.section` / `data.breadcrumb`
 * (routeConfig.data, so values inherited through paramsInheritanceStrategy are not repeated).
 * Detail pages refine the last crumb with `setLeaf('INC-2026-0042')`.
 */
@Injectable({ providedIn: 'root' })
export class BreadcrumbStore {
  private readonly router = inject(Router);
  readonly crumbs = signal<Crumb[]>([]);
  /** Leaf label and the path it belongs to: a late setLeaf() from a page being left can never leak onto the next one. */
  private readonly leaf = signal<{ label: string; path: string } | null>(null);

  constructor() {
    this.router.events.pipe(filter((e) => e instanceof NavigationStart)).subscribe(() => this.leaf.set(null));
    this.router.events.pipe(filter((e) => e instanceof NavigationEnd)).subscribe(() => this.rebuild());
  }

  /** Rebuild from the current router state (used when the store is created after the first navigation). */
  refresh(): void {
    this.rebuild();
  }

  setLeaf(label: string | null): void {
    this.leaf.set(label ? { label, path: this.currentPath() } : null);
    this.rebuild();
  }

  private currentPath(): string {
    return this.router.routerState.snapshot.url.split(/[?#]/)[0];
  }

  private rebuild(): void {
    const crumbs = buildCrumbs(this.router.routerState.snapshot.root);
    const leaf = this.leaf();
    if (leaf && leaf.path === this.currentPath() && crumbs.length) crumbs[crumbs.length - 1] = { label: leaf.label, url: null };
    if (crumbs.length) crumbs[crumbs.length - 1] = { ...crumbs[crumbs.length - 1], url: null };
    this.crumbs.set(crumbs);
  }
}

export function buildCrumbs(root: ActivatedRouteSnapshot): Crumb[] {
  const crumbs: Crumb[] = [];
  const segments: string[] = [];
  let node: ActivatedRouteSnapshot | null = root;
  while (node) {
    segments.push(...node.url.map((s) => s.path));
    const own = node.routeConfig?.data;
    if (own?.['section']) crumbs.push({ label: own['section'] as string, url: null });
    if (own?.['breadcrumb']) crumbs.push({ label: own['breadcrumb'] as string, url: '/' + segments.join('/') });
    node = node.firstChild;
  }
  return crumbs;
}
