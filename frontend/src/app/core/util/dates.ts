import { IsoLocalDateTime } from '../api/models';

/**
 * The backend serialises java.time.LocalDateTime without an offset.
 *  - Entity dates (alertes, incidents, règles…) are produced with LocalDateTime.now()
 *    in the WildFly JVM time zone  -> parse as LOCAL wall-clock time.
 *  - Graylog timestamps (logs) are produced in UTC                 -> parse as UTC.
 * Until the backend switches to Instant/OffsetDateTime, always go through these helpers.
 */
export function parseServerLocal(value: IsoLocalDateTime | null | undefined): Date | null {
  if (!value) return null;
  const d = new Date(value.length === 10 ? `${value}T00:00:00` : value);
  return isNaN(d.getTime()) ? null : d;
}

export function parseServerUtc(value: IsoLocalDateTime | null | undefined): Date | null {
  if (!value) return null;
  const hasOffset = /([zZ]|[+-]\d{2}:?\d{2})$/.test(value);
  const d = new Date(hasOffset ? value : `${value}Z`);
  return isNaN(d.getTime()) ? null : d;
}

/** Serialises a Date for the /logs query parameters (accepted: ISO instant). */
export function toIsoInstant(d: Date): string {
  return d.toISOString();
}
