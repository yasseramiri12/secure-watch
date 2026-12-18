import { Component, inject, input, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatTooltipModule } from '@angular/material/tooltip';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { AuthStore } from '../../core/auth/auth.store';
import { ApiError } from '../../core/http/error.interceptor';
import { ThemeStore } from '../../core/state/theme.store';
import { LogoComponent } from '../../layout/logo';

@Component({
  selector: 'sw-login',
  imports: [
    ReactiveFormsModule, MatFormFieldModule, MatInputModule, MatButtonModule, MatIconModule, MatTooltipModule,
    MatProgressSpinnerModule, LogoComponent,
  ],
  templateUrl: './login.page.html',
  styleUrl: './login.page.scss',
})
export class LoginPage {
  /** Query params bound by withComponentInputBinding(). */
  readonly raison = input<string>();
  readonly retour = input<string>();

  private readonly auth = inject(AuthStore);
  private readonly router = inject(Router);
  protected readonly theme = inject(ThemeStore);
  protected readonly form = inject(NonNullableFormBuilder).group({
    nomUtilisateur: ['', Validators.required],
    motDePasse: ['', Validators.required],
  });
  protected readonly loading = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly showPwd = signal(false);
  protected readonly capsLock = signal(false);

  protected onKey(e: KeyboardEvent): void {
    this.capsLock.set(typeof e.getModifierState === 'function' && e.getModifierState('CapsLock'));
  }

  async submit(): Promise<void> {
    if (this.loading()) return;
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.loading.set(true);
    this.error.set(null);
    try {
      await this.auth.login(this.form.getRawValue());
      const target = this.retour();
      // Only allow internal redirects (prevents open-redirect via ?retour=).
      await this.router.navigateByUrl(target && target.startsWith('/') && !target.startsWith('//') ? target : '/');
    } catch (e) {
      // Same message for unknown user, wrong password, disabled or locked account (no user enumeration).
      if (e instanceof ApiError && (e.status === 401 || e.status === 400)) {
        this.error.set('Identifiants invalides ou compte indisponible.');
      } else if (e instanceof ApiError && e.status === 0) {
        this.error.set('Serveur SecureWatch injoignable. Vérifiez votre connexion ou réessayez plus tard.');
      } else {
        this.error.set('La connexion a échoué. Réessayez dans un instant.');
      }
      this.form.controls.motDePasse.reset();
    } finally {
      this.loading.set(false);
    }
  }
}
