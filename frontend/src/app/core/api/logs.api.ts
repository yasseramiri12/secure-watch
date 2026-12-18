import { HttpClient, HttpContext } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { API_BASE_URL, params } from './api-base';
import { GraylogSearchPage, LogDto, ResultatAnalyseDto } from './models';

/** /api/logs (LogResource) and /api/analyses (AnalyseResource) — Graylog-backed. */
@Injectable({ providedIn: 'root' })
export class LogsApi {
  private readonly http = inject(HttpClient);
  private readonly base = inject(API_BASE_URL);

  /** Paged security events. `debut`/`fin` are ISO instants; backend defaults to the last window. */
  searchEvents(q: { requete?: string; debut?: string; fin?: string; offset: number; limit: number }) {
    return this.http.get<GraylogSearchPage>(`${this.base}/logs/evenements`, { params: params(q) });
  }

  details(idMessage: string, context?: HttpContext) {
    return this.http.get<LogDto>(`${this.base}/logs/${encodeURIComponent(idMessage)}`, { context });
  }

  runAnalysis() {
    return this.http.post<ResultatAnalyseDto>(`${this.base}/analyses/lancer`, null);
  }
}
