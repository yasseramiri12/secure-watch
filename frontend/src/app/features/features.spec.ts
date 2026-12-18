import { HistoriqueIncidentDto } from '../core/api/models';
import { buildTimeline } from './incidents/incident-detail.page';
import { resolveWindow } from './logs/logs.page';
import { humanDuration } from './regles/regle-form.dialog';

describe('incident timeline', () => {
  it('starts with a synthetic creation entry and keeps the server order', () => {
    const h = (id: number, action: string, from: string | null, to: string): HistoriqueIncidentDto => ({
      id, action, ancienneValeur: from, nouvelleValeur: to, dateAction: `2026-12-18T10:0${id}:00`, auteurId: 1, auteurNomUtilisateur: 'admin',
    });
    const t = buildTimeline({ dateCreation: '2026-12-18T10:00:00', alerteId: 7 }, [
      h(1, 'ASSIGNATION', null, 'analyste'),
      h(2, 'CHANGEMENT_STATUT', 'OUVERT', 'EN_COURS'),
      h(3, 'ASSIGNATION', 'analyste', 'manager'),
      h(4, 'CLOTURE', 'EN_COURS', 'CLOTURE'),
    ]);
    expect(t.map((e) => e.title)).toEqual([
      'Incident ouvert depuis l’alerte #7', 'Assigné', 'Statut modifié', 'Réassigné', 'Incident clôturé',
    ]);
    expect(t[2].enumValues).toBe(true);
    expect(t[1].enumValues).toBe(false);
    expect(t[4].icon).toBe('lock');
  });
});

describe('logs window', () => {
  it('relative ranges end now; custom ranges are passed through', () => {
    const now = new Date('2026-12-18T12:00:00Z');
    expect(resolveWindow('15m', undefined, undefined, now)).toEqual({ debut: '2026-12-18T11:45:00.000Z', fin: '2026-12-18T12:00:00.000Z' });
    expect(resolveWindow('7j', undefined, undefined, now).debut).toBe('2026-12-11T12:00:00.000Z');
    expect(resolveWindow('custom', 'a', 'b', now)).toEqual({ debut: 'a', fin: 'b' });
  });
});

describe('humanDuration', () => {
  it('formats rule windows', () => {
    expect(humanDuration(45)).toBe('45 s');
    expect(humanDuration(90)).toBe('1 min 30 s');
    expect(humanDuration(3600)).toBe('1 h');
    expect(humanDuration(90061)).toBe('1 j 1 h 1 min 1 s');
    expect(humanDuration(0)).toBe('—');
  });
});
