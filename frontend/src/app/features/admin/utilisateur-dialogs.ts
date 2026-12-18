import { Component, computed, inject, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ErrorStateMatcher, ShowOnDirtyErrorStateMatcher } from '@angular/material/core';
import { MAT_DIALOG_DATA, MatDialog, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MatTooltipModule } from '@angular/material/tooltip';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { map } from 'rxjs';
import { UtilisateursApi } from '../../core/api/admin.api';
import { UtilisateurDto } from '../../core/api/models';
import { ApiError } from '../../core/http/error.interceptor';
import { silent } from '../../core/http/http-context';
import {
  PASSWORD_MAX, PASSWORD_MIN, generatePassword, matchValidator, passwordPolicy, passwordStrength, uniqueValue,
} from '../../core/util/validators';
import { CopyButtonComponent } from '../../shared/copy-button';

/** A role the current user can see in the pickers. `grantable` = its permissions are a subset of mine. */
export interface RoleOption {
  code: string;
  libelle: string;
  description: string | null;
  grantable: boolean;
}

/** Utilisateur.NOM_UTILISATEUR: 60 chars; letters, digits and . _ - */
const USERNAME = /^[A-Za-z0-9._-]{3,60}$/;
const STRENGTH = ['Très faible', 'Faible', 'Correct', 'Bon', 'Excellent'];

// --------------------------------------------------------------------------------------------------------------
export interface CreateUserData {
  roles: RoleOption[];
  existingUsernames: string[];
  existingEmails: string[];
}

@Component({
  selector: 'sw-create-user-dialog',
  imports: [
    ReactiveFormsModule, MatDialogModule, MatFormFieldModule, MatInputModule, MatButtonModule, MatIconModule, MatCheckboxModule,
    MatTooltipModule, MatProgressSpinnerModule, CopyButtonComponent,
  ],
  providers: [{ provide: ErrorStateMatcher, useClass: ShowOnDirtyErrorStateMatcher }],
  template: `
    <h2 mat-dialog-title class="sw-dialog-title"><mat-icon>person_add</mat-icon>Nouvel utilisateur</h2>
    <mat-dialog-content>
      @if (error()) { <div class="sw-banner error" role="alert"><mat-icon>error</mat-icon><span>{{ error() }}</span></div> }
      <form [formGroup]="form" id="createUserForm" (ngSubmit)="submit()">
        <h3 class="sw-section-title">Identité</h3>
        <div class="sw-form-grid">
          <mat-form-field>
            <mat-label>Prénom</mat-label><input matInput formControlName="prenom" required maxlength="60" cdkFocusInitial />
            @if (form.controls.prenom.hasError('required')) { <mat-error>Obligatoire.</mat-error> }
          </mat-form-field>
          <mat-form-field>
            <mat-label>Nom</mat-label><input matInput formControlName="nom" required maxlength="60" />
            @if (form.controls.nom.hasError('required')) { <mat-error>Obligatoire.</mat-error> }
          </mat-form-field>
          <mat-form-field>
            <mat-label>Nom d’utilisateur</mat-label>
            <input matInput formControlName="nomUtilisateur" required maxlength="60" class="sw-mono" autocomplete="off" autocapitalize="none" spellcheck="false" />
            <mat-hint>Identifiant de connexion, non modifiable ensuite</mat-hint>
            @if (form.controls.nomUtilisateur.hasError('required')) { <mat-error>Obligatoire.</mat-error> }
            @else if (form.controls.nomUtilisateur.hasError('pattern')) { <mat-error>3 à 60 caractères : lettres, chiffres, . _ -</mat-error> }
            @else if (form.controls.nomUtilisateur.hasError('notUnique')) { <mat-error>Ce nom d’utilisateur est déjà utilisé.</mat-error> }
          </mat-form-field>
          <mat-form-field>
            <mat-label>Adresse e-mail</mat-label><input matInput type="email" formControlName="email" required maxlength="100" autocomplete="off" />
            @if (form.controls.email.hasError('required')) { <mat-error>Obligatoire.</mat-error> }
            @else if (form.controls.email.hasError('email')) { <mat-error>Adresse e-mail invalide.</mat-error> }
            @else if (form.controls.email.hasError('notUnique')) { <mat-error>Cette adresse est déjà utilisée.</mat-error> }
          </mat-form-field>
        </div>

        <h3 class="sw-section-title">Mot de passe initial</h3>
        <div class="sw-form-grid">
          <mat-form-field>
            <mat-label>Mot de passe</mat-label>
            <input matInput [type]="show() ? 'text' : 'password'" formControlName="motDePasse" required [attr.maxlength]="max" autocomplete="new-password" class="sw-mono" />
            <button mat-icon-button matSuffix type="button" (click)="show.set(!show())" [attr.aria-label]="show() ? 'Masquer' : 'Afficher'">
              <mat-icon>{{ show() ? 'visibility_off' : 'visibility' }}</mat-icon>
            </button>
            <mat-hint>{{ min }} à {{ max }} caractères · robustesse : {{ pwd().length ? strength() : '—' }}</mat-hint>
            @if (form.controls.motDePasse.hasError('required')) { <mat-error>Obligatoire.</mat-error> }
            @else if (form.controls.motDePasse.hasError('passwordTooShort')) { <mat-error>Au moins {{ min }} caractères.</mat-error> }
            @else if (form.controls.motDePasse.hasError('passwordTooLong')) { <mat-error>{{ max }} caractères maximum.</mat-error> }
            @else if (form.controls.motDePasse.hasError('passwordBlank')) { <mat-error>Pas uniquement des espaces.</mat-error> }
          </mat-form-field>
          <mat-form-field>
            <mat-label>Confirmation</mat-label>
            <input matInput [type]="show() ? 'text' : 'password'" formControlName="confirmation" required autocomplete="new-password" class="sw-mono" />
            @if (form.controls.confirmation.hasError('required')) { <mat-error>Obligatoire.</mat-error> }
          </mat-form-field>
        </div>
        <div class="pwd-tools">
          <button mat-stroked-button type="button" (click)="generate()"><mat-icon>casino</mat-icon> Générer un mot de passe sûr</button>
          @if (generated()) { <sw-copy [value]="form.controls.motDePasse.value" what="Mot de passe" /><span class="sw-muted small">Transmettez-le par un canal sûr.</span> }
          @if (form.hasError('mismatch') && form.controls.confirmation.dirty) { <span class="err"><mat-icon>error</mat-icon>Les mots de passe ne correspondent pas.</span> }
        </div>

        <h3 class="sw-section-title">Rôles</h3>
        @if (data.roles.length) {
          <div class="roles">
            @for (r of data.roles; track r.code) {
              <label class="role" [class.off]="!r.grantable" [matTooltip]="r.grantable ? '' : 'Ce rôle accorde des permissions que vous ne possédez pas.'">
                <mat-checkbox [checked]="selected().has(r.code)" [disabled]="!r.grantable" (change)="toggleRole(r.code, $event.checked)" />
                <span><strong class="sw-mono">{{ r.code }}</strong><small>{{ r.libelle }}</small></span>
              </label>
            }
          </div>
        } @else {
          <p class="sw-muted small">Aucun rôle disponible : le compte sera créé sans rôle (aucun accès).</p>
        }
        @if (!selected().size) { <p class="sw-muted small warn"><mat-icon>info</mat-icon>Sans rôle, l’utilisateur ne pourra accéder à aucun écran.</p> }
      </form>
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button mat-dialog-close>Annuler</button>
      <button mat-flat-button type="submit" form="createUserForm" [disabled]="form.invalid || saving()">
        @if (saving()) { <mat-spinner diameter="16" /> } Créer le compte
      </button>
    </mat-dialog-actions>
  `,
  styles: `
    form { padding-top: 4px; }
    .sw-banner { margin-bottom: 12px; }
    .sw-section-title { margin: 12px 0 8px; }
    .pwd-tools { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; margin: -4px 0 8px; }
    .small { font-size: 12px; }
    .err { display: inline-flex; align-items: center; gap: 4px; color: var(--sw-crit); font-size: 12px; }
    .err mat-icon, .warn mat-icon { font-size: 16px; width: 16px; height: 16px; }
    .warn { display: flex; align-items: center; gap: 6px; margin: 8px 0 0; }
    .roles { display: grid; grid-template-columns: repeat(auto-fill, minmax(220px, 1fr)); gap: 8px; }
    .role { display: flex; align-items: center; gap: 4px; padding: 6px 8px; border-radius: 10px; border: 1px solid var(--sw-border); cursor: pointer; }
    .role:hover { border-color: var(--sw-border-strong); }
    .role.off { opacity: .55; cursor: not-allowed; }
    .role span { display: flex; flex-direction: column; }
    .role small { color: var(--sw-muted); }
    mat-spinner { display: inline-block; margin-right: 6px; }
  `,
})
export class CreateUserDialog {
  protected readonly data = inject<CreateUserData>(MAT_DIALOG_DATA);
  private readonly ref = inject<MatDialogRef<CreateUserDialog, UtilisateurDto>>(MatDialogRef);
  private readonly api = inject(UtilisateursApi);
  protected readonly min = PASSWORD_MIN;
  protected readonly max = PASSWORD_MAX;
  protected readonly show = signal(false);
  protected readonly generated = signal(false);
  protected readonly saving = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly selected = signal(new Set<string>());

  protected readonly form = inject(NonNullableFormBuilder).group(
    {
      prenom: ['', [Validators.required, Validators.maxLength(60)]],
      nom: ['', [Validators.required, Validators.maxLength(60)]],
      nomUtilisateur: ['', [Validators.required, Validators.pattern(USERNAME), uniqueValue(() => this.data.existingUsernames)]],
      email: ['', [Validators.required, Validators.email, Validators.maxLength(100), uniqueValue(() => this.data.existingEmails)]],
      motDePasse: ['', [Validators.required, passwordPolicy]],
      confirmation: ['', Validators.required],
    },
    { validators: matchValidator('motDePasse', 'confirmation') },
  );
  protected readonly pwd = toSignal(this.form.controls.motDePasse.valueChanges.pipe(map((v) => v ?? '')), { initialValue: '' });
  protected readonly strength = computed(() => STRENGTH[passwordStrength(this.pwd())]);

  protected generate(): void {
    const p = generatePassword();
    this.form.patchValue({ motDePasse: p, confirmation: p });
    this.form.controls.motDePasse.markAsDirty();
    this.show.set(true);
    this.generated.set(true);
  }

  protected toggleRole(code: string, on: boolean): void {
    this.selected.update((s) => {
      const n = new Set(s);
      if (on) n.add(code);
      else n.delete(code);
      return n;
    });
  }

  submit(): void {
    if (this.form.invalid || this.saving()) return;
    const v = this.form.getRawValue();
    this.saving.set(true);
    this.error.set(null);
    this.api
      .create(
        {
          nomUtilisateur: v.nomUtilisateur.trim(),
          prenom: v.prenom.trim(),
          nom: v.nom.trim(),
          email: v.email.trim(),
          motDePasse: v.motDePasse,
          roles: [...this.selected()],
        },
        silent(),
      )
      .subscribe({
        next: (u) => this.ref.close(u),
        error: (e: unknown) => {
          this.saving.set(false);
          this.error.set(e instanceof ApiError ? e.message : 'Création impossible.');
        },
      });
  }
}

export function openCreateUser(dialog: MatDialog, data: CreateUserData) {
  return dialog.open<CreateUserDialog, CreateUserData, UtilisateurDto>(CreateUserDialog, { data, width: '720px', maxWidth: '95vw' });
}

// --------------------------------------------------------------------------------------------------------------
export interface EditProfileData {
  user: UtilisateurDto;
  existingEmails: string[];
}

@Component({
  selector: 'sw-edit-profile-dialog',
  imports: [ReactiveFormsModule, MatDialogModule, MatFormFieldModule, MatInputModule, MatButtonModule, MatIconModule, MatProgressSpinnerModule],
  providers: [{ provide: ErrorStateMatcher, useClass: ShowOnDirtyErrorStateMatcher }],
  template: `
    <h2 mat-dialog-title class="sw-dialog-title"><mat-icon>badge</mat-icon>Modifier le profil</h2>
    <mat-dialog-content>
      <p class="who">Compte <span class="sw-mono">{{ data.user.nomUtilisateur }}</span></p>
      @if (error()) { <div class="sw-banner error" role="alert"><mat-icon>error</mat-icon><span>{{ error() }}</span></div> }
      <form [formGroup]="form" class="sw-form-grid" id="editProfileForm" (ngSubmit)="submit()">
        <mat-form-field>
          <mat-label>Prénom</mat-label><input matInput formControlName="prenom" required maxlength="60" cdkFocusInitial />
          @if (form.controls.prenom.hasError('required')) { <mat-error>Obligatoire.</mat-error> }
        </mat-form-field>
        <mat-form-field>
          <mat-label>Nom</mat-label><input matInput formControlName="nom" required maxlength="60" />
          @if (form.controls.nom.hasError('required')) { <mat-error>Obligatoire.</mat-error> }
        </mat-form-field>
        <mat-form-field class="sw-span-all">
          <mat-label>Adresse e-mail</mat-label><input matInput type="email" formControlName="email" required maxlength="100" />
          @if (form.controls.email.hasError('required')) { <mat-error>Obligatoire.</mat-error> }
          @else if (form.controls.email.hasError('email')) { <mat-error>Adresse e-mail invalide.</mat-error> }
          @else if (form.controls.email.hasError('notUnique')) { <mat-error>Cette adresse est déjà utilisée.</mat-error> }
        </mat-form-field>
      </form>
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button mat-dialog-close>Annuler</button>
      <button mat-flat-button type="submit" form="editProfileForm" [disabled]="form.invalid || form.pristine || saving()">
        @if (saving()) { <mat-spinner diameter="16" /> } Enregistrer
      </button>
    </mat-dialog-actions>
  `,
  styles: `.who { margin: 0 0 12px; color: var(--sw-muted); } .sw-banner { margin-bottom: 12px; } mat-spinner { display: inline-block; margin-right: 6px; }`,
})
export class EditProfileDialog {
  protected readonly data = inject<EditProfileData>(MAT_DIALOG_DATA);
  private readonly ref = inject<MatDialogRef<EditProfileDialog, UtilisateurDto>>(MatDialogRef);
  private readonly api = inject(UtilisateursApi);
  protected readonly saving = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly form = inject(NonNullableFormBuilder).group({
    prenom: [this.data.user.prenom ?? '', [Validators.required, Validators.maxLength(60)]],
    nom: [this.data.user.nom ?? '', [Validators.required, Validators.maxLength(60)]],
    email: [this.data.user.email, [Validators.required, Validators.email, Validators.maxLength(100), uniqueValue(() => this.data.existingEmails)]],
  });

  submit(): void {
    if (this.form.invalid || this.saving()) return;
    const v = this.form.getRawValue();
    this.saving.set(true);
    this.error.set(null);
    this.api.updateProfile(this.data.user.id, { prenom: v.prenom.trim(), nom: v.nom.trim(), email: v.email.trim() }, silent()).subscribe({
      next: (u) => this.ref.close(u),
      error: (e: unknown) => {
        this.saving.set(false);
        this.error.set(e instanceof ApiError ? e.message : 'Mise à jour impossible.');
      },
    });
  }
}

export function openEditProfile(dialog: MatDialog, data: EditProfileData) {
  return dialog.open<EditProfileDialog, EditProfileData, UtilisateurDto>(EditProfileDialog, { data, width: '560px', maxWidth: '95vw' });
}
