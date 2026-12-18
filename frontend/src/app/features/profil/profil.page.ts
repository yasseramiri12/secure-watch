import { Component, ElementRef, computed, inject, signal } from '@angular/core';
import { ActivatedRoute } from '@angular/router';
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ErrorStateMatcher, ShowOnDirtyErrorStateMatcher } from '@angular/material/core';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatTooltipModule } from '@angular/material/tooltip';
import { firstValueFrom, map } from 'rxjs';
import { UtilisateursApi } from '../../core/api/admin.api';
import { AuthApi } from '../../core/api/auth.api';
import { AuthStore } from '../../core/auth/auth.store';
import { P } from '../../core/auth/permissions';
import { categoryOfCode, groupPermissions } from '../../core/auth/permission-catalog';
import { ApiError } from '../../core/http/error.interceptor';
import { silent } from '../../core/http/http-context';
import { Notifier } from '../../core/http/notifier';
import { RefreshStore } from '../../core/state/refresh.store';
import { PASSWORD_MAX, PASSWORD_MIN, differentFrom, matchValidator, passwordPolicy, passwordStrength } from '../../core/util/validators';
import { AvatarComponent } from '../../shared/avatar';
import { PageHeaderComponent } from '../../shared/page-header';
import { RelativeTimePipe } from '../../shared/relative-time.pipe';
import { ServerDatePipe } from '../../shared/server-date.pipe';

const STRENGTH = ['Très faible', 'Faible', 'Correct', 'Bon', 'Excellent'];

@Component({
  selector: 'sw-profil',
  imports: [
    ReactiveFormsModule, MatButtonModule, MatFormFieldModule, MatIconModule, MatInputModule, MatProgressSpinnerModule, MatTooltipModule,
    AvatarComponent, PageHeaderComponent, RelativeTimePipe, ServerDatePipe,
  ],
  providers: [{ provide: ErrorStateMatcher, useClass: ShowOnDirtyErrorStateMatcher }],
  templateUrl: './profil.page.html',
  styleUrl: './profil.page.scss',
})
export class ProfilPage {
  protected readonly P = P;
  protected readonly auth = inject(AuthStore);
  protected readonly refresh = inject(RefreshStore);
  private readonly authApi = inject(AuthApi);
  private readonly usersApi = inject(UtilisateursApi);
  private readonly notifier = inject(Notifier);
  private readonly fb = inject(NonNullableFormBuilder);
  protected readonly min = PASSWORD_MIN;
  protected readonly max = PASSWORD_MAX;

  protected readonly user = this.auth.user;
  protected readonly fullName = computed(() => {
    const u = this.user();
    return [u?.prenom, u?.nom].filter(Boolean).join(' ') || u?.nomUtilisateur || '';
  });
  protected readonly canEditProfile = computed(() => this.auth.has(P.USER_UPDATE));
  protected readonly permissionGroups = computed(() =>
    groupPermissions([...this.auth.permissions()], categoryOfCode, (c) => c),
  );

  // ---- Profile -------------------------------------------------------------
  protected readonly editing = signal(false);
  protected readonly savingProfile = signal(false);
  protected readonly profileError = signal<string | null>(null);
  protected readonly profileForm = this.fb.group({
    prenom: ['', [Validators.required, Validators.maxLength(100)]],
    nom: ['', [Validators.required, Validators.maxLength(100)]],
    email: ['', [Validators.required, Validators.email, Validators.maxLength(255)]],
  });

  // ---- Password ------------------------------------------------------------
  protected readonly savingPwd = signal(false);
  protected readonly pwdError = signal<string | null>(null);
  protected readonly showPwd = signal(false);
  protected readonly pwdForm = this.fb.group(
    {
      ancienMotDePasse: ['', Validators.required],
      nouveauMotDePasse: ['', [Validators.required, passwordPolicy]],
      confirmation: ['', Validators.required],
    },
    { validators: [matchValidator('nouveauMotDePasse', 'confirmation'), differentFrom('nouveauMotDePasse', 'ancienMotDePasse')] },
  );
  private readonly newPwd = toSignal(this.pwdForm.controls.nouveauMotDePasse.valueChanges.pipe(map((v) => v ?? '')), { initialValue: '' });
  protected readonly strength = computed(() => passwordStrength(this.newPwd()));
  protected readonly strengthLabel = computed(() => STRENGTH[this.strength()]);
  protected readonly pwdLength = computed(() => this.newPwd().length);

  constructor() {
    // routerLink fragment="mot-de-passe" (user menu) scrolls to the password card, also when already on /profil.
    const host = inject<ElementRef<HTMLElement>>(ElementRef);
    inject(ActivatedRoute)
      .fragment.pipe(takeUntilDestroyed())
      .subscribe((f) => {
        if (f !== 'mot-de-passe') return;
        setTimeout(() => {
          host.nativeElement.querySelector('#mot-de-passe')?.scrollIntoView({ behavior: 'smooth', block: 'start' });
          host.nativeElement.querySelector<HTMLInputElement>('#mot-de-passe input')?.focus({ preventScroll: true });
        });
      });
  }

  protected startEdit(): void {
    const u = this.user();
    this.profileForm.reset({ prenom: u?.prenom ?? '', nom: u?.nom ?? '', email: u?.email ?? '' });
    this.profileError.set(null);
    this.editing.set(true);
  }

  protected async saveProfile(): Promise<void> {
    const u = this.user();
    if (!u || this.profileForm.invalid || this.savingProfile()) return;
    const v = this.profileForm.getRawValue();
    this.savingProfile.set(true);
    this.profileError.set(null);
    try {
      await firstValueFrom(
        this.usersApi.updateProfile(u.id, { prenom: v.prenom.trim(), nom: v.nom.trim(), email: v.email.trim() }, silent()),
      );
      await this.auth.reloadUser();
      this.editing.set(false);
      this.notifier.success('Votre profil a été mis à jour.');
    } catch (e) {
      this.profileError.set(e instanceof ApiError ? e.message : 'Mise à jour impossible.');
    } finally {
      this.savingProfile.set(false);
    }
  }

  protected async changePassword(): Promise<void> {
    if (this.pwdForm.invalid || this.savingPwd()) {
      this.pwdForm.markAllAsDirty();
      return;
    }
    const v = this.pwdForm.getRawValue();
    this.savingPwd.set(true);
    this.pwdError.set(null);
    try {
      await firstValueFrom(this.authApi.changePassword({ ancienMotDePasse: v.ancienMotDePasse, nouveauMotDePasse: v.nouveauMotDePasse }));
      this.pwdForm.reset();
      this.notifier.success('Mot de passe modifié. Utilisez-le lors de votre prochaine connexion.');
    } catch (e) {
      const msg = e instanceof ApiError ? e.message : 'Modification impossible.';
      if (e instanceof ApiError && e.status === 400 && /actuel/i.test(msg)) {
        // Shown on the field itself; no duplicate banner.
        this.pwdForm.controls.ancienMotDePasse.setErrors({ wrong: true });
        this.pwdForm.controls.ancienMotDePasse.markAsDirty();
      } else {
        this.pwdError.set(msg);
      }
    } finally {
      this.savingPwd.set(false);
    }
  }
}

