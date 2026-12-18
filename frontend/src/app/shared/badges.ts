import { Component, computed, input } from '@angular/core';
import { NiveauLog, PrioriteIncident, SeveriteAlerte, StatutIncident } from '../core/api/models';

type BadgeValue = SeveriteAlerte | StatutIncident | PrioriteIncident | NiveauLog | null | undefined;
export type Tone = 'crit' | 'high' | 'med' | 'low' | 'neutral';

const LABELS: Record<string, string> = {
  FAIBLE: 'Faible', MOYENNE: 'Moyenne', ELEVEE: 'Élevée', CRITIQUE: 'Critique',
  OUVERT: 'Ouvert', EN_COURS: 'En cours', RESOLU: 'Résolu', CLOTURE: 'Clôturé',
  BASSE: 'Basse', NORMALE: 'Normale', HAUTE: 'Haute', URGENTE: 'Urgente',
  DEBOGAGE: 'Débogage', INFORMATION: 'Info', AVERTISSEMENT: 'Avertissement', ERREUR: 'Erreur',
};

const STATUSES = new Set(['OUVERT', 'EN_COURS', 'RESOLU', 'CLOTURE']);

/** Strict security palette: CRITIQUE/URGENTE red (pulsing), ELEVEE/HAUTE amber, MOYENNE/NORMALE blue, FAIBLE/BASSE green. */
export function toneOf(v: BadgeValue): Tone {
  switch (v) {
    case 'CRITIQUE': case 'URGENTE': case 'ERREUR': case 'OUVERT': return 'crit';
    case 'ELEVEE': case 'HAUTE': case 'AVERTISSEMENT': case 'EN_COURS': return 'high';
    case 'MOYENNE': case 'NORMALE': case 'INFORMATION': return 'med';
    case 'FAIBLE': case 'BASSE': case 'RESOLU': return 'low';
    default: return 'neutral';
  }
}

export function enumLabel(v: string | null | undefined): string {
  return v ? (LABELS[v] ?? v) : '—';
}

/**
 * Severity / priority / log level -> filled pill; incident status -> outlined pill with a dot.
 * CRITIQUE and URGENTE pulse gently (disabled under prefers-reduced-motion).
 */
@Component({
  selector: 'sw-badge',
  template: `<span class="sw-badge" [class.status]="isStatus()" [class.pulse]="pulse()" [attr.data-tone]="tone()"><i></i>{{ label() }}</span>`,
  styles: `
    :host { display: inline-flex; }
    .sw-badge {
      display: inline-flex; align-items: center; gap: 6px; height: 22px; padding: 0 9px; border-radius: 6px;
      font-size: 11.5px; font-weight: 600; letter-spacing: .02em; white-space: nowrap;
      color: var(--c); background: var(--bg); border: 1px solid var(--bd);
    }
    i { width: 6px; height: 6px; border-radius: 50%; background: var(--c); display: none; }
    .status { background: transparent; border-radius: 999px; }
    .status i { display: inline-block; }
    .pulse { animation: sw-pulse 1.8s ease-out infinite; }
    [data-tone='crit']    { --c: var(--sw-crit);    --bg: var(--sw-crit-bg);    --bd: var(--sw-crit-border); }
    [data-tone='high']    { --c: var(--sw-high);    --bg: var(--sw-high-bg);    --bd: var(--sw-high-border); }
    [data-tone='med']     { --c: var(--sw-med);     --bg: var(--sw-med-bg);     --bd: var(--sw-med-border); }
    [data-tone='low']     { --c: var(--sw-low);     --bg: var(--sw-low-bg);     --bd: var(--sw-low-border); }
    [data-tone='neutral'] { --c: var(--sw-neutral); --bg: var(--sw-neutral-bg); --bd: var(--sw-neutral-border); }
  `,
})
export class BadgeComponent {
  readonly value = input.required<BadgeValue>();
  readonly label = computed(() => enumLabel(this.value()));
  readonly tone = computed(() => toneOf(this.value()));
  readonly isStatus = computed(() => STATUSES.has(this.value() ?? ''));
  readonly pulse = computed(() => this.value() === 'CRITIQUE' || this.value() === 'URGENTE');
}
