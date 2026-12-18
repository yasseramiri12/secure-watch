import { Component, computed, inject, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ErrorStateMatcher, ShowOnDirtyErrorStateMatcher } from '@angular/material/core';
import { MAT_DIALOG_DATA, MatDialog, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatSlideToggleModule } from '@angular/material/slide-toggle';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { Observable, map } from 'rxjs';
import { ReglesApi } from '../../core/api/referentiel.api';
import { NIVEAUX_LOG, RegleDetectionDto, RegleDetectionRequest, SEVERITES_ALERTE } from '../../core/api/models';
import { ApiError } from '../../core/http/error.interceptor';
import { silent } from '../../core/http/http-context';
import { BadgeComponent, enumLabel } from '../../shared/badges';

/** "90" -> "1 min 30 s" */
export function humanDuration(seconds: number): string {
  if (!Number.isFinite(seconds) || seconds < 1) return '—';
  const s = Math.trunc(seconds);
  const parts: string[] = [];
  const d = Math.floor(s / 86400), h = Math.floor((s % 86400) / 3600), m = Math.floor((s % 3600) / 60), r = s % 60;
  if (d) parts.push(`${d} j`);
  if (h) parts.push(`${h} h`);
  if (m) parts.push(`${m} min`);
  if (r || !parts.length) parts.push(`${r} s`);
  return parts.join(' ');
}

const WINDOW_PRESETS = [
  { label: '1 min', s: 60 }, { label: '5 min', s: 300 }, { label: '15 min', s: 900 }, { label: '1 h', s: 3600 },
];

/**
 * Create / edit dialog. Validation mirrors the RegleDetection entity (seuil ≥ 1, fenêtre ≥ 1 s, column lengths)
 * and is shown as soon as a field is edited (ShowOnDirtyErrorStateMatcher). The dialog saves itself and closes with the DTO.
 */
@Component({
  selector: 'sw-regle-form',
  imports: [
    ReactiveFormsModule, MatDialogModule, MatFormFieldModule, MatInputModule, MatSelectModule, MatSlideToggleModule,
    MatButtonModule, MatIconModule, MatProgressSpinnerModule, BadgeComponent,
  ],
  providers: [{ provide: ErrorStateMatcher, useClass: ShowOnDirtyErrorStateMatcher }],
  template: `
    <h2 mat-dialog-title class="sw-dialog-title"><mat-icon>rule</mat-icon>{{ data ? 'Modifier la règle' : 'Nouvelle règle de détection' }}</h2>
    <mat-dialog-content>
      @if (error()) { <div class="sw-banner error" role="alert"><mat-icon>error</mat-icon><span>{{ error() }}</span></div> }
      <form [formGroup]="form" class="sw-form-grid" id="regleForm" (ngSubmit)="submit()">
        <mat-form-field class="sw-span-all">
          <mat-label>Nom</mat-label>
          <input matInput formControlName="nom" required maxlength="100" cdkFocusInitial />
          @if (form.controls.nom.hasError('required')) { <mat-error>Le nom est obligatoire.</mat-error> }
          @if (form.controls.nom.hasError('maxlength')) { <mat-error>100 caractères maximum.</mat-error> }
        </mat-form-field>

        <mat-form-field class="sw-span-all">
          <mat-label>Critère recherché</mat-label>
          <input matInput formControlName="critere" required maxlength="1000" class="sw-mono" spellcheck="false" />
          <mat-hint>Texte recherché dans le message, la source et les champs de l’événement</mat-hint>
          @if (form.controls.critere.hasError('required')) { <mat-error>Le critère est obligatoire.</mat-error> }
          @if (form.controls.critere.hasError('maxlength')) { <mat-error>1000 caractères maximum.</mat-error> }
        </mat-form-field>

        <mat-form-field>
          <mat-label>Seuil (occurrences)</mat-label>
          <input matInput type="number" min="1" step="1" formControlName="seuil" required />
          @if (form.controls.seuil.hasError('required')) { <mat-error>Obligatoire.</mat-error> }
          @else if (form.controls.seuil.hasError('min')) { <mat-error>Le seuil doit être ≥ 1.</mat-error> }
          @else if (form.controls.seuil.hasError('pattern')) { <mat-error>Nombre entier attendu.</mat-error> }
        </mat-form-field>

        <mat-form-field>
          <mat-label>Fenêtre (secondes)</mat-label>
          <input matInput type="number" min="1" step="1" formControlName="fenetreSecondes" required />
          <mat-hint>{{ duration() }}</mat-hint>
          @if (form.controls.fenetreSecondes.hasError('required')) { <mat-error>Obligatoire.</mat-error> }
          @else if (form.controls.fenetreSecondes.hasError('min')) { <mat-error>La fenêtre doit être ≥ 1 s.</mat-error> }
          @else if (form.controls.fenetreSecondes.hasError('pattern')) { <mat-error>Nombre entier attendu.</mat-error> }
        </mat-form-field>

        <div class="presets sw-span-all" role="group" aria-label="Fenêtres courantes">
          @for (p of presets; track p.s) {
            <button type="button" class="sw-chip" [class.active]="values().fenetreSecondes === p.s" (click)="setWindow(p.s)">{{ p.label }}</button>
          }
        </div>

        <mat-form-field>
          <mat-label>Niveau minimal des logs</mat-label>
          <mat-select formControlName="niveauMinimal">
            @for (n of niveaux; track n) { <mat-option [value]="n">{{ label(n) }}</mat-option> }
          </mat-select>
        </mat-form-field>
        <mat-form-field>
          <mat-label>Sévérité de l’alerte générée</mat-label>
          <mat-select formControlName="severiteAlerte">
            @for (s of severites; track s) { <mat-option [value]="s">{{ label(s) }}</mat-option> }
          </mat-select>
        </mat-form-field>

        <mat-form-field class="sw-span-all">
          <mat-label>Description</mat-label>
          <textarea matInput rows="2" formControlName="description" maxlength="255"></textarea>
          <mat-hint align="end">{{ values().description.length }} / 255</mat-hint>
        </mat-form-field>

        <mat-slide-toggle formControlName="active" class="sw-span-all">Règle active (évaluée à chaque analyse)</mat-slide-toggle>
      </form>

      <div class="preview" aria-live="polite">
        <mat-icon>auto_awesome</mat-icon>
        <p>
          @if (form.valid) {
            Si <strong>{{ values().seuil }}</strong> événement(s) de niveau ≥ <strong>{{ label(values().niveauMinimal) }}</strong>
            contenant <code>{{ values().critere }}</code> surviennent en <strong>{{ duration() }}</strong>,
            une alerte <sw-badge [value]="values().severiteAlerte" /> est générée
            @if (values().severiteAlerte === 'CRITIQUE') { et un incident <sw-badge value="URGENTE" /> est ouvert automatiquement }.
            @if (!values().active) { <em>(règle inactive)</em> }
          } @else {
            Complétez le formulaire pour voir l’effet de la règle.
          }
        </p>
      </div>
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button mat-dialog-close>Annuler</button>
      <button mat-flat-button type="submit" form="regleForm" [disabled]="form.invalid || saving()">
        @if (saving()) { <mat-spinner diameter="16" /> } {{ data ? 'Enregistrer' : 'Créer la règle' }}
      </button>
    </mat-dialog-actions>
  `,
  styles: `
    form { padding-top: 8px; }
    .sw-banner { margin-bottom: 12px; }
    .presets { display: flex; gap: 6px; flex-wrap: wrap; margin: -4px 0 12px; }
    .preview { display: flex; gap: 12px; padding: 12px 14px; margin-top: 12px; border-radius: 10px; background: var(--sw-surface-2);
      border: 1px dashed var(--sw-border-strong); }
    .preview mat-icon { color: var(--sw-accent); flex: none; }
    .preview p { margin: 0; line-height: 1.9; }
    .preview code { padding: 1px 6px; border-radius: 4px; background: var(--sw-bg); border: 1px solid var(--sw-border); word-break: break-all; }
    mat-spinner { display: inline-block; margin-right: 6px; }
  `,
})
export class RegleFormDialog {
  protected readonly data = inject<RegleDetectionDto | null>(MAT_DIALOG_DATA);
  private readonly ref = inject<MatDialogRef<RegleFormDialog, RegleDetectionDto>>(MatDialogRef);
  private readonly api = inject(ReglesApi);
  protected readonly niveaux = NIVEAUX_LOG;
  protected readonly severites = SEVERITES_ALERTE;
  protected readonly presets = WINDOW_PRESETS;
  protected readonly label = enumLabel;
  protected readonly saving = signal(false);
  protected readonly error = signal<string | null>(null);

  private readonly int = Validators.pattern(/^\d+$/);
  protected readonly form = inject(NonNullableFormBuilder).group({
    nom: [this.data?.nom ?? '', [Validators.required, Validators.maxLength(100)]],
    critere: [this.data?.critere ?? '', [Validators.required, Validators.maxLength(1000)]],
    seuil: [this.data?.seuil ?? 5, [Validators.required, Validators.min(1), this.int]],
    fenetreSecondes: [this.data?.fenetreSecondes ?? 60, [Validators.required, Validators.min(1), this.int]],
    niveauMinimal: [this.data?.niveauMinimal ?? NIVEAUX_LOG[2], Validators.required],
    severiteAlerte: [this.data?.severiteAlerte ?? SEVERITES_ALERTE[1], Validators.required],
    description: [this.data?.description ?? '', Validators.maxLength(255)],
    active: [this.data?.active ?? true],
  });
  protected readonly values = toSignal(this.form.valueChanges.pipe(map(() => this.form.getRawValue())), {
    initialValue: this.form.getRawValue(),
  });
  protected readonly duration = computed(() => humanDuration(Number(this.values().fenetreSecondes)));

  protected setWindow(s: number): void {
    this.form.controls.fenetreSecondes.setValue(s);
    this.form.controls.fenetreSecondes.markAsDirty();
  }

  submit(): void {
    if (this.form.invalid || this.saving()) return;
    const v = this.form.getRawValue();
    const body: RegleDetectionRequest = {
      ...v,
      nom: v.nom.trim(),
      critere: v.critere.trim(),
      seuil: Number(v.seuil),
      fenetreSecondes: Number(v.fenetreSecondes),
      description: v.description.trim() || null,
    };
    this.saving.set(true);
    this.error.set(null);
    const call: Observable<RegleDetectionDto> = this.data ? this.api.update(this.data.id, body, silent()) : this.api.create(body, silent());
    call.subscribe({
      next: (r) => this.ref.close(r),
      error: (e: unknown) => {
        this.saving.set(false);
        this.error.set(e instanceof ApiError ? e.message : 'Enregistrement impossible.');
      },
    });
  }
}

export function openRegleForm(dialog: MatDialog, regle: RegleDetectionDto | null) {
  return dialog.open<RegleFormDialog, RegleDetectionDto | null, RegleDetectionDto>(RegleFormDialog, {
    data: regle,
    width: '680px',
    maxWidth: '95vw',
  });
}
