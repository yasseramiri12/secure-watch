import { Injectable, computed, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { AuthApi } from '../api/auth.api';
import { ConnexionRequest, UtilisateurDto } from '../api/models';
import { Permission } from './permissions';

interface Session {
  token: string;
  expiresAt: number; // epoch ms
  user: UtilisateurDto;
  permissions: string[];
}

const STORAGE_KEY = 'securewatch.session';

/**
 * Single source of truth for the authenticated session (Angular signals).
 *
 * Storage: sessionStorage — survives a reload, scoped to the tab, wiped when it is closed.
 * The JWT is HMAC-signed and validated server-side on every call (JwtAuthenticationMechanism);
 * permissions are fetched from the server and are used ONLY to shape the UI —
 * the backend (@RequirePermission) remains the authority.
 */
@Injectable({ providedIn: 'root' })
export class AuthStore {
  private readonly api = inject(AuthApi);
  private readonly router = inject(Router);
  private readonly session = signal<Session | null>(null);
  private expiryTimer: ReturnType<typeof setTimeout> | undefined;

  readonly user = computed(() => this.session()?.user ?? null);
  readonly token = computed(() => this.session()?.token ?? null);
  readonly isAuthenticated = computed(() => this.session() !== null);
  readonly permissions = computed(() => new Set(this.session()?.permissions ?? []));

  has(...required: Permission[]): boolean {
    const granted = this.permissions();
    return required.every((p) => granted.has(p));
  }

  async login(credentials: ConnexionRequest): Promise<void> {
    const res = await firstValueFrom(this.api.login(credentials));
    // Store the token first so the interceptor can attach it to the permissions call.
    this.set({
      token: res.token,
      expiresAt: Date.now() + res.expireDansSecondes * 1000,
      user: res.utilisateur,
      permissions: [],
    });
    const permissions = await firstValueFrom(this.api.myPermissions());
    this.set({ ...this.session()!, permissions });
  }

  /** Called once at bootstrap (provideAppInitializer): rehydrates and re-validates the session. */
  async restore(): Promise<void> {
    const raw = sessionStorage.getItem(STORAGE_KEY);
    if (!raw) return;
    let stored: Session;
    try {
      stored = JSON.parse(raw) as Session;
    } catch {
      sessionStorage.removeItem(STORAGE_KEY);
      return;
    }
    if (!stored.token || stored.expiresAt <= Date.now()) {
      this.clear();
      return;
    }
    this.set(stored);
    try {
      // Server may have disabled/locked the account or changed its roles since.
      const [user, permissions] = await Promise.all([
        firstValueFrom(this.api.me()),
        firstValueFrom(this.api.myPermissions()),
      ]);
      this.set({ ...stored, user, permissions });
    } catch {
      this.clear();
    }
  }

  /** Re-reads /auth/me after a profile change (name, email). */
  async reloadUser(): Promise<void> {
    const current = this.session();
    if (!current) return;
    const user = await firstValueFrom(this.api.me());
    this.set({ ...current, user });
  }

  /** Re-reads the effective permissions after a change to one of the user's roles. */
  async reloadPermissions(): Promise<void> {
    const current = this.session();
    if (!current) return;
    const permissions = await firstValueFrom(this.api.myPermissions());
    this.set({ ...current, permissions });
  }

  logout(reason?: 'expiree'): void {
    const returnUrl = this.router.url.startsWith('/login') ? undefined : this.router.url;
    this.clear();
    void this.router.navigate(['/login'], {
      queryParams: { raison: reason, retour: reason ? returnUrl : undefined },
    });
  }

  private set(s: Session): void {
    this.session.set(s);
    sessionStorage.setItem(STORAGE_KEY, JSON.stringify(s));
    clearTimeout(this.expiryTimer);
    this.expiryTimer = setTimeout(() => this.logout('expiree'), Math.max(0, s.expiresAt - Date.now()));
  }

  private clear(): void {
    clearTimeout(this.expiryTimer);
    this.session.set(null);
    sessionStorage.removeItem(STORAGE_KEY);
  }
}
