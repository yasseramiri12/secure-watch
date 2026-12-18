import { AbstractControl, ValidationErrors, ValidatorFn } from '@angular/forms';

/** Mirrors PolitiqueMotDePasse: 12..128 characters, not only whitespace. */
export const PASSWORD_MIN = 12;
export const PASSWORD_MAX = 128;

export const passwordPolicy: ValidatorFn = (c: AbstractControl): ValidationErrors | null => {
  const v = (c.value as string | null) ?? '';
  if (!v) return null; // "required" reports emptiness
  if (v.length < PASSWORD_MIN) return { passwordTooShort: { min: PASSWORD_MIN, actual: v.length } };
  if (v.length > PASSWORD_MAX) return { passwordTooLong: { max: PASSWORD_MAX } };
  if (!v.trim()) return { passwordBlank: true };
  return null;
};

/** Group validator: `confirmKey` must equal `key`. Error is set on the group as { mismatch: true }. */
export function matchValidator(key: string, confirmKey: string): ValidatorFn {
  return (group: AbstractControl): ValidationErrors | null => {
    const a = group.get(key)?.value;
    const b = group.get(confirmKey)?.value;
    return a && b && a !== b ? { mismatch: true } : null;
  };
}

/** Group validator: `key` must differ from `otherKey` (new password ≠ current one). */
export function differentFrom(key: string, otherKey: string): ValidatorFn {
  return (group: AbstractControl): ValidationErrors | null => {
    const a = group.get(key)?.value;
    const b = group.get(otherKey)?.value;
    return a && b && a === b ? { sameAsCurrent: true } : null;
  };
}

/**
 * Case-insensitive uniqueness against values already known client-side
 * (the server remains the authority and answers 409 on conflict).
 */
export function uniqueValue(existing: () => readonly string[]): ValidatorFn {
  return (c: AbstractControl): ValidationErrors | null => {
    const v = ((c.value as string | null) ?? '').trim().toLowerCase();
    if (!v) return null;
    return existing().some((e) => e.trim().toLowerCase() === v) ? { notUnique: true } : null;
  };
}

/** UserService.creerRole: ^[A-Z][A-Z0-9_]{2,49}$ */
export const ROLE_CODE_PATTERN = /^[A-Z][A-Z0-9_]{2,49}$/;

/** Informative strength score 0..4 (length + character classes); not a policy. */
export function passwordStrength(v: string): number {
  if (!v) return 0;
  let score = v.length >= PASSWORD_MIN ? 1 : 0;
  if (v.length >= 16) score++;
  const classes = [/[a-z]/, /[A-Z]/, /\d/, /[^A-Za-z0-9]/].filter((r) => r.test(v)).length;
  if (classes >= 3) score++;
  if (classes === 4 && v.length >= 14) score++;
  return Math.min(score, 4);
}

/** Random password satisfying the policy (crypto RNG, 20 chars, all classes). */
export function generatePassword(length = 20): string {
  const sets = ['abcdefghijkmnopqrstuvwxyz', 'ABCDEFGHJKLMNPQRSTUVWXYZ', '23456789', '!@#$%^&*-_=+?'];
  const all = sets.join('');
  const rnd = (n: number) => {
    const a = new Uint32Array(1);
    crypto.getRandomValues(a);
    return a[0] % n;
  };
  const chars = sets.map((s) => s[rnd(s.length)]);
  while (chars.length < length) chars.push(all[rnd(all.length)]);
  for (let i = chars.length - 1; i > 0; i--) {
    const j = rnd(i + 1);
    [chars[i], chars[j]] = [chars[j], chars[i]];
  }
  return chars.join('');
}
