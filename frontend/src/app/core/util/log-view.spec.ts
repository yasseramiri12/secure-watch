import { GraylogMessageDto, LogDto } from '../api/models';
import { fromGraylogMessage, fromLog } from './log-view';

describe('log-view', () => {
  it('maps model.Log as is', () => {
    const log: LogDto = {
      idGraylog: 'abc', horodatage: '2026-12-18T10:00:00', source: 'fw', message: 'deny', niveau: 'AVERTISSEMENT',
      champsSupplementaires: { source_ip: '10.0.0.1' },
    };
    expect(fromLog(log)).toEqual({
      id: 'abc', timestamp: '2026-12-18T10:00:00', source: 'fw', message: 'deny', niveau: 'AVERTISSEMENT', fields: { source_ip: '10.0.0.1' },
    });
  });

  it('merges extracted fields like GraylogMessageDto.versLog() (putIfAbsent, blanks ignored)', () => {
    const m: GraylogMessageDto = {
      idGraylog: 'id1', index: 'graylog_0', timestamp: '2026-12-18T10:00:00', source: 'srv', message: 'm',
      sourceIp: '192.168.1.5', username: '  ', facility: 'auth', syslogLevel: 4, severity: 'AVERTISSEMENT',
      additionalFields: { facility: 'sshd', action: 'login' },
    };
    const v = fromGraylogMessage(m);
    expect(v.niveau).toBe('AVERTISSEMENT');
    expect(v.fields).toEqual({
      action: 'login', facility: 'sshd', source_ip: '192.168.1.5', syslog_level: '4', graylog_index: 'graylog_0',
    });
    expect('username' in v.fields).toBe(false);
  });
});
