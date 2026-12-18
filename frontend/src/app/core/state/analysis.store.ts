import { Injectable, inject, signal } from '@angular/core';
import { LogsApi } from '../api/logs.api';
import { ResultatAnalyseDto } from '../api/models';
import { Notifier } from '../http/notifier';
import { RefreshStore } from './refresh.store';

export interface LastAnalysis {
  result: ResultatAnalyseDto;
  at: Date;
}

/** Manual Graylog analysis (POST /api/analyses/lancer), shared by the topbar and the dashboard. */
@Injectable()
export class AnalysisStore {
  private readonly api = inject(LogsApi);
  private readonly notifier = inject(Notifier);
  private readonly refresh = inject(RefreshStore);

  readonly running = signal(false);
  readonly last = signal<LastAnalysis | null>(null);

  run(): void {
    if (this.running()) return;
    this.running.set(true);
    this.api.runAnalysis().subscribe({
      next: (result) => {
        this.running.set(false);
        this.last.set({ result, at: new Date() });
        this.notifier.success(summarize(result), 'Analyse Graylog terminée');
        this.refresh.refresh();
      },
      error: () => this.running.set(false),
    });
  }
}

export function summarize(r: ResultatAnalyseDto): string {
  return (
    `${r.logsAnalyses} logs analysés · ${r.reglesDeclenchees} règle(s) déclenchée(s) · ` +
    `${r.alertesGenerees} alerte(s) · ${r.incidentsCrees} incident(s)`
  );
}
