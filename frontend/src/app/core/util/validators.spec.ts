import { FormControl, FormGroup } from '@angular/forms';
import {
  PASSWORD_MAX, PASSWORD_MIN, ROLE_CODE_PATTERN, differentFrom, generatePassword, matchValidator, passwordPolicy, passwordStrength,
  uniqueValue,
} from './validators';

describe('validators', () => {
  const pwd = (v: string) => passwordPolicy(new FormControl(v));

  it('passwordPolicy mirrors PolitiqueMotDePasse (12..128, not blank)', () => {
    expect(pwd('')).toBeNull(); // emptiness is reported by Validators.required
    expect(pwd('a'.repeat(PASSWORD_MIN - 1))).toEqual({ passwordTooShort: { min: PASSWORD_MIN, actual: PASSWORD_MIN - 1 } });
    expect(pwd('a'.repeat(PASSWORD_MIN))).toBeNull();
    expect(pwd('a'.repeat(PASSWORD_MAX))).toBeNull();
    expect(pwd('a'.repeat(PASSWORD_MAX + 1))).toEqual({ passwordTooLong: { max: PASSWORD_MAX } });
    expect(pwd(' '.repeat(14))).toEqual({ passwordBlank: true });
  });

  it('matchValidator and differentFrom work at group level', () => {
    const g = new FormGroup(
      { old: new FormControl('Ancien-Passw0rd!'), neu: new FormControl('Nouveau-Passw0rd!'), conf: new FormControl('x') },
      { validators: [matchValidator('neu', 'conf'), differentFrom('neu', 'old')] },
    );
    expect(g.hasError('mismatch')).toBe(true);
    g.controls.conf.setValue('Nouveau-Passw0rd!');
    expect(g.hasError('mismatch')).toBe(false);
    g.controls.neu.setValue('Ancien-Passw0rd!');
    expect(g.hasError('sameAsCurrent')).toBe(true);
  });

  it('uniqueValue is case-insensitive and trimmed', () => {
    const v = uniqueValue(() => ['srv-web-01', 'FW-EDGE']);
    expect(v(new FormControl(' SRV-WEB-01 '))).toEqual({ notUnique: true });
    expect(v(new FormControl('fw-edge'))).toEqual({ notUnique: true });
    expect(v(new FormControl('srv-db-01'))).toBeNull();
    expect(v(new FormControl(''))).toBeNull();
  });

  it('ROLE_CODE_PATTERN mirrors UserService.FORMAT_CODE_ROLE', () => {
    expect(ROLE_CODE_PATTERN.test('SOC_N2')).toBe(true);
    expect(ROLE_CODE_PATTERN.test('AB')).toBe(false);
    expect(ROLE_CODE_PATTERN.test('soc_n2')).toBe(false);
    expect(ROLE_CODE_PATTERN.test('2SOC')).toBe(false);
    expect(ROLE_CODE_PATTERN.test('A' + 'B'.repeat(49))).toBe(true);
    expect(ROLE_CODE_PATTERN.test('A' + 'B'.repeat(50))).toBe(false);
  });

  it('generatePassword satisfies the policy and scores high', () => {
    for (let i = 0; i < 20; i++) {
      const p = generatePassword();
      expect(pwd(p)).toBeNull();
      expect(p).toMatch(/[a-z]/);
      expect(p).toMatch(/[A-Z]/);
      expect(p).toMatch(/\d/);
      expect(p).toMatch(/[^A-Za-z0-9]/);
      expect(passwordStrength(p)).toBe(4);
    }
    expect(passwordStrength('')).toBe(0);
    expect(passwordStrength('short')).toBe(0);
  });
});
