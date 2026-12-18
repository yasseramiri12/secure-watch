import { GraylogMessageDto, LogDto, NiveauLog } from '../api/models';

/** One display model for both shapes the backend returns for a Graylog event. */
export interface LogView {
  id: string;
  timestamp: string; // UTC LocalDateTime
  source: string | null;
  message: string | null;
  niveau: NiveauLog | null;
  fields: Record<string, string>;
}

/** GET /api/logs/{idMessage} -> model.Log */
export function fromLog(log: LogDto): LogView {
  return {
    id: log.idGraylog,
    timestamp: log.horodatage,
    source: log.source,
    message: log.message,
    niveau: log.niveau,
    fields: { ...(log.champsSupplementaires ?? {}) },
  };
}

/**
 * GET /api/logs/evenements -> GraylogMessageDto.
 * Merges the extracted fields exactly like GraylogMessageDto.versLog() does on the server.
 */
export function fromGraylogMessage(m: GraylogMessageDto): LogView {
  const fields: Record<string, string> = { ...(m.additionalFields ?? {}) };
  const put = (k: string, v: string | number | null | undefined) => {
    if (v !== null && v !== undefined && String(v).trim() !== '' && !(k in fields)) fields[k] = String(v);
  };
  put('source_ip', m.sourceIp);
  put('username', m.username);
  put('facility', m.facility);
  put('syslog_level', m.syslogLevel);
  put('graylog_index', m.index);
  return { id: m.idGraylog, timestamp: m.timestamp, source: m.source, message: m.message, niveau: m.severity, fields };
}
