/**
 * Decodes a JWT's base64url payload, without a library and without
 * verifying the signature. Returns `null` if the token is malformed or
 * the payload is not a JSON object.
 */
export function decodeJwtPayload(token: string): Record<string, unknown> | null {
  const parts = token.split('.');
  if (parts.length !== 3) {
    return null;
  }
  try {
    const base64 = parts[1].replace(/-/g, '+').replace(/_/g, '/');
    const padded = base64.padEnd(base64.length + ((4 - (base64.length % 4)) % 4), '=');
    const payload: unknown = JSON.parse(atob(padded));
    if (typeof payload === 'object' && payload !== null && !Array.isArray(payload)) {
      return payload as Record<string, unknown>;
    }
    return null;
  } catch {
    return null;
  }
}

/**
 * Returns the token's `sub` claim (the admin id, or the grant id for a
 * support grant token), or `null` when it is missing, not a string, or
 * the token cannot be decoded.
 */
export function decodeJwtSubject(token: string): string | null {
  const subject = decodeJwtPayload(token)?.sub;
  return typeof subject === 'string' ? subject : null;
}
