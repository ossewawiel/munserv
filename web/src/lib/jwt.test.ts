import { describe, it, expect } from 'vitest';

import { decodeJwtPayload, decodeJwtSubject } from './jwt';

/** Builds an unsigned JWT with the given payload. */
function makeJwt(payload: Record<string, unknown>): string {
  const toBase64Url = (obj: Record<string, unknown>): string =>
    btoa(JSON.stringify(obj)).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
  return `${toBase64Url({ alg: 'none', typ: 'JWT' })}.${toBase64Url(payload)}.signature`;
}

describe('jwt', () => {
  it('should read the subject of a token', () => {
    const token = makeJwt({ sub: 'admin-1', exp: 123 });

    expect(decodeJwtSubject(token)).toBe('admin-1');
    expect(decodeJwtPayload(token)).toEqual({ sub: 'admin-1', exp: 123 });
  });

  it('should return null for a malformed token', () => {
    expect(decodeJwtPayload('not-a-token')).toBeNull();
    expect(decodeJwtPayload('a.%%%.c')).toBeNull();
    expect(decodeJwtSubject('not-a-token')).toBeNull();
  });

  it('should return null when sub is missing', () => {
    expect(decodeJwtSubject(makeJwt({ exp: 123 }))).toBeNull();
    expect(decodeJwtSubject(makeJwt({ sub: 42 }))).toBeNull();
  });
});
