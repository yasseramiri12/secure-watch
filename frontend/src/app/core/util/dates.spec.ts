import { parseServerLocal, parseServerUtc } from './dates';

describe('server date parsing', () => {
  it('treats Graylog LocalDateTime as UTC', () => {
    expect(parseServerUtc('2026-12-18T10:00:00')!.toISOString()).toBe('2026-12-18T10:00:00.000Z');
  });

  it('keeps an explicit offset untouched', () => {
    expect(parseServerUtc('2026-12-18T10:00:00+01:00')!.toISOString()).toBe('2026-12-18T09:00:00.000Z');
  });

  it('treats entity LocalDateTime as wall-clock time', () => {
    const d = parseServerLocal('2026-12-18T10:30:00')!;
    expect([d.getHours(), d.getMinutes()]).toEqual([10, 30]);
  });

  it('returns null for empty or invalid values', () => {
    expect(parseServerLocal(null)).toBeNull();
    expect(parseServerUtc('pas-une-date')).toBeNull();
  });
});
