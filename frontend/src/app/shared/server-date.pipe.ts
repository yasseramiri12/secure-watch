import { Pipe, PipeTransform } from '@angular/core';
import { formatDate } from '@angular/common';
import { parseServerLocal, parseServerUtc } from '../core/util/dates';

/**
 * {{ alerte.dateGeneration | serverDate }}            entity date (server wall-clock)
 * {{ log.timestamp | serverDate: 'utc' }}             Graylog date (UTC -> browser time)
 */
@Pipe({ name: 'serverDate' })
export class ServerDatePipe implements PipeTransform {
  transform(value: string | null | undefined, source: 'local' | 'utc' = 'local', format = 'dd/MM/yyyy HH:mm:ss'): string {
    const d = source === 'utc' ? parseServerUtc(value) : parseServerLocal(value);
    return d ? formatDate(d, format, 'fr-FR') : '—';
  }
}
