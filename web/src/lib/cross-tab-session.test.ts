import { describe, it, expect, vi, beforeEach, afterEach, type Mock } from 'vitest';

import { authEvents, type AuthEvent } from './auth-events';
import { watchCrossTabSession } from './cross-tab-session';

/** Builds an unsigned JWT with the given payload. */
function makeJwt(payload: Record<string, unknown>): string {
  const toBase64Url = (obj: Record<string, unknown>): string =>
    btoa(JSON.stringify(obj)).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
  return `${toBase64Url({ alg: 'none', typ: 'JWT' })}.${toBase64Url(payload)}.signature`;
}

function dispatchStorage(key: string | null, oldValue: string | null, newValue: string | null): void {
  window.dispatchEvent(
    new StorageEvent('storage', { key, oldValue, newValue, storageArea: localStorage })
  );
}

describe('watchCrossTabSession', () => {
  const chiefToken = makeJwt({ sub: 'chief-1' });
  let listener: Mock<(event: AuthEvent) => void>;
  let unsubscribe: () => void;
  let stopWatching: () => void;

  beforeEach(() => {
    listener = vi.fn<(event: AuthEvent) => void>();
    unsubscribe = authEvents.subscribe(listener);
    stopWatching = watchCrossTabSession();
  });

  afterEach(() => {
    stopWatching();
    unsubscribe();
    localStorage.clear();
  });

  it('should end the session when another tab removes the token', () => {
    dispatchStorage('accessToken', chiefToken, null);

    expect(listener).toHaveBeenCalledTimes(1);
    expect(listener.mock.calls[0][0]).toMatchObject({ type: 'session-expired' });
  });

  it('should end the session when another tab clears storage', () => {
    dispatchStorage(null, null, null);

    expect(listener).toHaveBeenCalledTimes(1);
  });

  it('should end the session when another tab stores a token for another subject', () => {
    dispatchStorage('accessToken', chiefToken, makeJwt({ sub: 'admin-2' }));

    expect(listener).toHaveBeenCalledTimes(1);
  });

  it('should keep the session when another tab stores a token for the same subject', () => {
    dispatchStorage('accessToken', chiefToken, makeJwt({ sub: 'chief-1', iat: 2 }));

    expect(listener).not.toHaveBeenCalled();
  });

  it('should ignore other keys', () => {
    dispatchStorage('admin', '{}', null);
    dispatchStorage('i18nextLng', 'en', 'af');

    expect(listener).not.toHaveBeenCalled();
  });

  it('should stop listening after cleanup', () => {
    stopWatching();

    dispatchStorage('accessToken', chiefToken, null);

    expect(listener).not.toHaveBeenCalled();
  });
});
