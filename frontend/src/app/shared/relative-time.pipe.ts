import { Pipe, PipeTransform } from '@angular/core';
import { formatDate } from '@angular/common';
import { parseServerLocal, parseServerUtc } from '../core/util/dates';

const RTF = new Intl.RelativeTimeFormat('fr', { numeric: 'auto' });

/**
 * {{ a.dateGeneration | ago: refresh.now() }}              entity date (server wall-clock)
 * {{ m.timestamp | ago: refresh.now() : 'utc' }}           Graylog date
 * Pass the coarse clock as `now` so the label updates without an impure pipe.
 */
@Pipe({ name: 'ago' })
export class RelativeTimePipe implements PipeTransform {
  transform(value: string | Date | null | undefined, now: number = Date.now(), source: 'local' | 'utc' = 'local'): string {
    return relativeTime(value, now, source);
  }
}

export function relativeTime(value: string | Date | null | undefined, now: number, source: 'local' | 'utc' = 'local'): string {
  const d = value instanceof Date ? value : source === 'utc' ? parseServerUtc(value) : parseServerLocal(value);
  if (!d) return '—';
  const s = Math.round((d.getTime() - now) / 1000);
  const abs = Math.abs(s);
  if (abs < 45) return 'à l’instant';
  if (abs < 3600) return RTF.format(Math.round(s / 60), 'minute');
  if (abs < 86400) return RTF.format(Math.round(s / 3600), 'hour');
  if (abs < 7 * 86400) return RTF.format(Math.round(s / 86400), 'day');
  return formatDate(d, 'dd/MM/yyyy', 'fr-FR');
}
