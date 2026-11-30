import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { render, screen, waitFor, act } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter, useLocation } from 'react-router-dom';
import { ThemeProvider, createTheme } from '@mui/material/styles';
import { I18nextProvider } from 'react-i18next';
import i18n from 'i18next';
import { http, HttpResponse } from 'msw';
import { useEffect, useState } from 'react';

import { server } from '@/test/mocks/server';
import { SessionExpiredHandler } from './SessionExpiredHandler';
import { apiClient } from '@/lib/api-client';

// Initialize i18next for tests
i18n.init({
  lng: 'en',
  resources: {
    en: {
      translation: {
        auth: {
          sessionExpired: 'Your session has expired',
          redirectingToLogin: 'Redirecting to login...',
        },
      },
    },
  },
});

const theme = createTheme();

/** Builds an unsigned JWT with the given payload, for exp-claim tests only. */
function makeJwt(payload: Record<string, unknown>): string {
  const toBase64Url = (obj: Record<string, unknown>): string =>
    btoa(JSON.stringify(obj)).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
  return `${toBase64Url({ alg: 'none', typ: 'JWT' })}.${toBase64Url(payload)}.signature`;
}

// Helper to capture current location
function LocationDisplay() {
  const location = useLocation();
  return <div data-testid="location">{location.pathname}</div>;
}

function createWrapper(initialEntries: string[] = ['/dashboard']) {
  const queryClient = new QueryClient({
    defaultOptions: {
      queries: { retry: false },
      mutations: { retry: false },
    },
  });

  return function Wrapper({ children }: { children: React.ReactNode }) {
    return (
      <QueryClientProvider client={queryClient}>
        <MemoryRouter initialEntries={initialEntries}>
          <ThemeProvider theme={theme}>
            <I18nextProvider i18n={i18n}>
              {children}
              <LocationDisplay />
            </I18nextProvider>
          </ThemeProvider>
        </MemoryRouter>
      </QueryClientProvider>
    );
  };
}

describe('SessionExpiredHandler', () => {
  beforeEach(() => {
    // Set up localStorage as if user is logged in
    localStorage.setItem('accessToken', 'valid-token');
    localStorage.setItem('refreshToken', 'valid-refresh-token');
    localStorage.setItem('admin', JSON.stringify({ id: '1', email: 'admin@test.com' }));
    vi.useFakeTimers({ shouldAdvanceTime: true });
  });

  afterEach(() => {
    localStorage.clear();
    vi.useRealTimers();
    server.resetHandlers();
  });

  describe('when API returns 401', () => {
    it('should display session expired message', async () => {
      // Override handler to return 401
      server.use(
        http.get('*/issues', () => {
          return HttpResponse.json(
            { message: 'Token expired' },
            { status: 401 }
          );
        })
      );

      const Wrapper = createWrapper();
      render(
        <Wrapper>
          <SessionExpiredHandler />
          <TestComponent />
        </Wrapper>
      );

      // Wait for the session expired message to appear
      await waitFor(
        () => {
          expect(screen.getByText(/session has expired/i)).toBeInTheDocument();
        },
        { timeout: 3000 }
      );
    });

    it('should show redirecting message', async () => {
      server.use(
        http.get('*/issues', () => {
          return HttpResponse.json(
            { message: 'Token expired' },
            { status: 401 }
          );
        })
      );

      const Wrapper = createWrapper();
      render(
        <Wrapper>
          <SessionExpiredHandler />
          <TestComponent />
        </Wrapper>
      );

      await waitFor(
        () => {
          expect(screen.getByText(/redirecting to login/i)).toBeInTheDocument();
        },
        { timeout: 3000 }
      );
    });

    it('should redirect to login page after delay', async () => {
      server.use(
        http.get('*/issues', () => {
          return HttpResponse.json(
            { message: 'Token expired' },
            { status: 401 }
          );
        })
      );

      const Wrapper = createWrapper();
      render(
        <Wrapper>
          <SessionExpiredHandler />
          <TestComponent />
        </Wrapper>
      );

      // Initially should be on dashboard
      expect(screen.getByTestId('location')).toHaveTextContent('/dashboard');

      // Wait for session expired to trigger
      await waitFor(
        () => {
          expect(screen.getByText(/session has expired/i)).toBeInTheDocument();
        },
        { timeout: 3000 }
      );

      // Advance timer to trigger redirect
      await act(async () => {
        vi.advanceTimersByTime(2500);
      });

      // Should be redirected to login
      await waitFor(() => {
        expect(screen.getByTestId('location')).toHaveTextContent('/login');
      });
    });

    it('should clear auth data from localStorage', async () => {
      server.use(
        http.get('*/issues', () => {
          return HttpResponse.json(
            { message: 'Token expired' },
            { status: 401 }
          );
        })
      );

      const Wrapper = createWrapper();
      render(
        <Wrapper>
          <SessionExpiredHandler />
          <TestComponent />
        </Wrapper>
      );

      await waitFor(
        () => {
          expect(screen.getByText(/session has expired/i)).toBeInTheDocument();
        },
        { timeout: 3000 }
      );

      // Auth data should be cleared (by api-client interceptor)
      expect(localStorage.getItem('accessToken')).toBeNull();
      expect(localStorage.getItem('refreshToken')).toBeNull();
      expect(localStorage.getItem('admin')).toBeNull();
    });

    it('should only show one notification for multiple concurrent 401 errors', async () => {
      server.use(
        http.get('*/issues', () => {
          return HttpResponse.json({ message: 'Token expired' }, { status: 401 });
        }),
        http.get('*/members', () => {
          return HttpResponse.json({ message: 'Token expired' }, { status: 401 });
        })
      );

      const Wrapper = createWrapper();
      render(
        <Wrapper>
          <SessionExpiredHandler />
          <TestComponentMultipleRequests />
        </Wrapper>
      );

      await waitFor(
        () => {
          expect(screen.getByText(/session has expired/i)).toBeInTheDocument();
        },
        { timeout: 3000 }
      );

      // Should only have one snackbar
      const messages = screen.getAllByText(/session has expired/i);
      expect(messages).toHaveLength(1);
    });
  });

  describe('when API returns 403 (Forbidden)', () => {
    it('should not display session expired message without a support grant (#114)', async () => {
      // A syntactically valid, unexpired JWT: a role-only 403 for a token
      // like this must not end the session.
      const validToken = makeJwt({ sub: '1', exp: Math.floor(Date.now() / 1000) + 3600 });
      localStorage.setItem('accessToken', validToken);

      server.use(
        http.get('*/admin/dashboard', () => {
          return HttpResponse.json(
            { error: 'Forbidden', message: 'Access Denied' },
            { status: 403 }
          );
        })
      );

      const Wrapper = createWrapper();
      render(
        <Wrapper>
          <SessionExpiredHandler />
          <TestComponentDashboard />
        </Wrapper>
      );

      // Give the rejected request a chance to be handled.
      await act(async () => {
        await vi.advanceTimersByTimeAsync(500);
      });

      expect(screen.queryByText(/session has expired/i)).not.toBeInTheDocument();

      // Auth data should be untouched
      expect(localStorage.getItem('accessToken')).toBe(validToken);
    });

    it('should display session expired message and redirect under a support grant', async () => {
      localStorage.setItem(
        'supportGrant',
        JSON.stringify({ grantedRole: 'super_user', expiresAt: '2099-01-01T00:00:00Z' })
      );
      server.use(
        http.get('*/admin/dashboard', () => {
          return HttpResponse.json(
            { error: 'Forbidden', message: 'Access Denied' },
            { status: 403 }
          );
        })
      );

      const Wrapper = createWrapper();
      render(
        <Wrapper>
          <SessionExpiredHandler />
          <TestComponentDashboard />
        </Wrapper>
      );

      await waitFor(
        () => {
          expect(screen.getByText(/session has expired/i)).toBeInTheDocument();
        },
        { timeout: 3000 }
      );

      // Auth data should be cleared
      expect(localStorage.getItem('accessToken')).toBeNull();
    });
  });

  describe('when another tab changes the stored sign-in (#140)', () => {
    function dispatchTokenChange(oldValue: string, newValue: string): void {
      localStorage.setItem('accessToken', newValue);
      window.dispatchEvent(
        new StorageEvent('storage', {
          key: 'accessToken',
          oldValue,
          newValue,
          storageArea: localStorage,
        })
      );
    }

    it('should show the message and redirect to login when another tab signs in as a different admin', async () => {
      const chiefToken = makeJwt({ sub: 'chief-1' });
      localStorage.setItem('accessToken', chiefToken);

      const Wrapper = createWrapper();
      render(
        <Wrapper>
          <SessionExpiredHandler />
        </Wrapper>
      );

      act(() => {
        dispatchTokenChange(chiefToken, makeJwt({ sub: 'admin-2' }));
      });

      expect(await screen.findByText(/session has expired/i)).toBeInTheDocument();

      await act(async () => {
        vi.advanceTimersByTime(2500);
      });

      await waitFor(() => {
        expect(screen.getByTestId('location')).toHaveTextContent('/login');
      });
    });

    it('should not show the message when another tab signs in as the same admin', async () => {
      const chiefToken = makeJwt({ sub: 'chief-1' });
      localStorage.setItem('accessToken', chiefToken);

      const Wrapper = createWrapper();
      render(
        <Wrapper>
          <SessionExpiredHandler />
        </Wrapper>
      );

      act(() => {
        dispatchTokenChange(chiefToken, makeJwt({ sub: 'chief-1', iat: 2 }));
      });

      await act(async () => {
        await vi.advanceTimersByTimeAsync(2500);
      });

      expect(screen.queryByText(/session has expired/i)).not.toBeInTheDocument();
      expect(screen.getByTestId('location')).toHaveTextContent('/dashboard');
    });
  });

  describe('when a revoked support grant answers 401 (#140)', () => {
    it('should return a support user to login when the revoked grant answers 401', async () => {
      localStorage.setItem('accessToken', makeJwt({ sub: 'grant-1' }));
      localStorage.setItem(
        'supportGrant',
        JSON.stringify({ grantedRole: 'pod_admin', expiresAt: '2099-01-01T00:00:00Z' })
      );
      server.use(
        http.get('*/support-access/grants/current', () =>
          HttpResponse.json(
            { error: { code: 'UNAUTHENTICATED', message: 'Authentication required' } },
            { status: 401 }
          )
        )
      );

      const Wrapper = createWrapper();
      render(
        <Wrapper>
          <SessionExpiredHandler />
        </Wrapper>
      );

      await act(async () => {
        await apiClient.get('/support-access/grants/current').catch(() => undefined);
      });

      expect(await screen.findByText(/session has expired/i)).toBeInTheDocument();
      expect(localStorage.getItem('supportGrant')).toBeNull();

      await act(async () => {
        vi.advanceTimersByTime(2500);
      });

      await waitFor(() => {
        expect(screen.getByTestId('location')).toHaveTextContent('/login');
      });
    });
  });

  describe('when user is on login page', () => {
    it('should NOT show session expired for 401 on login attempt', async () => {
      server.use(
        http.post('*/auth/admin/login', () => {
          return HttpResponse.json(
            { message: 'Invalid credentials' },
            { status: 401 }
          );
        })
      );

      const Wrapper = createWrapper(['/login']);
      render(
        <Wrapper>
          <SessionExpiredHandler />
          <TestLoginComponent />
        </Wrapper>
      );

      // Wait a bit to ensure no session expired message appears
      await act(async () => {
        vi.advanceTimersByTime(500);
      });

      expect(screen.queryByText(/session has expired/i)).not.toBeInTheDocument();
    });
  });
});

// Test component that triggers an API call
function TestComponent() {
  const [, setError] = useState<Error | null>(null);

  useEffect(() => {
    const fetchIssues = async () => {
      try {
        await apiClient.get('/issues');
      } catch (err) {
        setError(err as Error);
      }
    };

    fetchIssues();
  }, []);

  return <div>Test Component</div>;
}

// Test component that triggers multiple API calls
function TestComponentMultipleRequests() {
  const [, setError] = useState<Error | null>(null);

  useEffect(() => {
    const fetchData = async () => {
      try {
        await Promise.all([
          apiClient.get('/issues'),
          apiClient.get('/members'),
        ]);
      } catch (err) {
        setError(err as Error);
      }
    };

    fetchData();
  }, []);

  return <div>Test Component</div>;
}

// Test component that simulates login attempt
function TestLoginComponent() {
  const [, setError] = useState<Error | null>(null);

  useEffect(() => {
    const attemptLogin = async () => {
      try {
        await apiClient.post('/auth/admin/login', {
          email: 'test@test.com',
          password: 'wrong',
        });
      } catch (err) {
        setError(err as Error);
      }
    };

    attemptLogin();
  }, []);

  return <div>Login Component</div>;
}

// Test component that triggers dashboard API call
function TestComponentDashboard() {
  const [, setError] = useState<Error | null>(null);

  useEffect(() => {
    const fetchDashboard = async () => {
      try {
        await apiClient.get('/admin/dashboard');
      } catch (err) {
        setError(err as Error);
      }
    };

    fetchDashboard();
  }, []);

  return <div>Dashboard Component</div>;
}
