import { authEvents } from './auth-events';
import { decodeJwtSubject } from './jwt';

const ACCESS_TOKEN_KEY = 'accessToken';

/**
 * True when a stored-token change made by another tab means this tab no
 * longer acts as the admin it signed in as: the token was removed, or it
 * now belongs to another subject. A missing or undecodable token counts
 * as another subject.
 */
function endsThisTabsSession(oldValue: string | null, newValue: string | null): boolean {
  if (oldValue === null || newValue === null) {
    return true;
  }
  const oldSubject = decodeJwtSubject(oldValue);
  const newSubject = decodeJwtSubject(newValue);
  return oldSubject === null || newSubject === null || oldSubject !== newSubject;
}

/**
 * Watches `localStorage` changes made by other tabs of this browser. Tabs
 * share one stored sign-in, so when another tab logs out, its session
 * ends, or it signs in as a different admin, this tab emits
 * `session-expired` instead of silently continuing as that admin.
 *
 * Never writes to `localStorage`: the other tab owns the stored token.
 * Returns the function that stops watching.
 */
export function watchCrossTabSession(): () => void {
  const onStorage = (event: StorageEvent): void => {
    if (event.storageArea !== localStorage) {
      return;
    }
    if (event.key !== ACCESS_TOKEN_KEY && event.key !== null) {
      return;
    }
    if (endsThisTabsSession(event.oldValue, event.newValue)) {
      authEvents.emit('session-expired');
    }
  };

  window.addEventListener('storage', onStorage);
  return () => window.removeEventListener('storage', onStorage);
}
