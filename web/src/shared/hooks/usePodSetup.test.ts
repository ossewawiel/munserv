import { createElement, type ReactNode } from 'react';
import { renderHook, waitFor } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { http, HttpResponse, delay } from 'msw';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { server } from '@/test/mocks/server';
import type { AdminRole } from '@/shared/types/admin';
import { usePodSetup } from './usePodSetup';

vi.mock('@/shared/hooks/useAuth', () => ({
  useAuth: vi.fn(),
}));

import { useAuth } from '@/shared/hooks/useAuth';

const mockUseAuth = vi.mocked(useAuth);

function signInAs(role: AdminRole | null): void {
  mockUseAuth.mockReturnValue({
    supportGrant: null,
    admin: role
      ? { id: '1', email: 'test@test.com', displayName: 'Test', sectorId: 's1', role }
      : null,
    isAuthenticated: role !== null,
    login: vi.fn(),
    logout: vi.fn(),
    hasPermission: vi.fn(),
  });
}

function createWrapper(): (props: { children: ReactNode }) => ReactNode {
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false } },
  });
  return function Wrapper({ children }: { children: ReactNode }) {
    return createElement(QueryClientProvider, { client: queryClient }, children);
  };
}

describe('usePodSetup', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  describe('when user is not at pod level', () => {
    it('should return empty state for sector_admin', () => {
      signInAs('sector_admin');

      const { result } = renderHook(() => usePodSetup(), { wrapper: createWrapper() });

      expect(result.current.isPodLevel).toBe(false);
      expect(result.current.status).toBeNull();
      expect(result.current.isSetupComplete).toBe(false);
      expect(result.current.showAreaDashboards).toBe(false);
      expect(result.current.showPodAdmins).toBe(false);
    });

    it('should return empty state for sector_chief', () => {
      signInAs('sector_chief');

      const { result } = renderHook(() => usePodSetup(), { wrapper: createWrapper() });

      expect(result.current.isPodLevel).toBe(false);
      expect(result.current.status).toBeNull();
    });

    it('should return empty state for ward_chief', () => {
      signInAs('ward_chief');

      const { result } = renderHook(() => usePodSetup(), { wrapper: createWrapper() });

      expect(result.current.isPodLevel).toBe(false);
    });

    it('should not request wards when user is sector admin', async () => {
      let wardRequests = 0;
      let sectorRequests = 0;
      server.use(
        http.get('*/pod/wards', () => {
          wardRequests += 1;
          return HttpResponse.json({ items: [] });
        }),
        http.get('*/sectors', () => {
          sectorRequests += 1;
          return HttpResponse.json({ items: [] });
        })
      );
      signInAs('sector_admin');

      const { result } = renderHook(() => usePodSetup(), { wrapper: createWrapper() });

      await new Promise((resolve) => setTimeout(resolve, 20));

      expect(result.current.isLoading).toBe(false);
      expect(wardRequests).toBe(0);
      expect(sectorRequests).toBe(0);
    });
  });

  describe('when user is at pod level', () => {
    it('should return full state for pod_admin', async () => {
      signInAs('pod_admin');

      const { result } = renderHook(() => usePodSetup(), { wrapper: createWrapper() });

      await waitFor(() => expect(result.current.isLoading).toBe(false));

      expect(result.current.isPodLevel).toBe(true);
      expect(result.current.status).not.toBeNull();
      expect(result.current.isSetupComplete).toBe(true);
      expect(result.current.showAreaDashboards).toBe(true);
      expect(result.current.showPodAdmins).toBe(true);
    });

    it('should return full state for pod_chief', async () => {
      signInAs('pod_chief');

      const { result } = renderHook(() => usePodSetup(), { wrapper: createWrapper() });

      await waitFor(() => expect(result.current.isLoading).toBe(false));

      expect(result.current.isPodLevel).toBe(true);
      expect(result.current.status).not.toBeNull();
      expect(result.current.isSetupComplete).toBe(true);
    });

    it("should return the pod's wards from the server", async () => {
      signInAs('pod_chief');

      const { result } = renderHook(() => usePodSetup(), { wrapper: createWrapper() });

      await waitFor(() => expect(result.current.isLoading).toBe(false));

      expect(result.current.status?.wards).toEqual([
        { id: '550e8400-e29b-41d4-a716-446655440030', name: 'Test Ward North' },
      ]);
    });

    it('should return sectors from the server as id and name', async () => {
      signInAs('pod_chief');

      const { result } = renderHook(() => usePodSetup(), { wrapper: createWrapper() });

      await waitFor(() => expect(result.current.isLoading).toBe(false));

      expect(result.current.status?.sectors).toEqual([
        { id: 'sector-1', name: 'Ward 42' },
        { id: 'sector-2', name: 'Ward 43' },
      ]);
    });

    it('should hide area dashboards when pod has no wards or sectors', async () => {
      server.use(
        http.get('*/pod/wards', () => HttpResponse.json({ items: [] })),
        http.get('*/sectors', () => HttpResponse.json({ items: [] }))
      );
      signInAs('pod_admin');

      const { result } = renderHook(() => usePodSetup(), { wrapper: createWrapper() });

      await waitFor(() => expect(result.current.isLoading).toBe(false));

      expect(result.current.status?.wards).toEqual([]);
      expect(result.current.status?.sectors).toEqual([]);
      expect(result.current.showAreaDashboards).toBe(false);
      expect(result.current.showPodAdmins).toBe(true);
    });

    it('should keep pod admins visible while lists load', async () => {
      server.use(
        http.get('*/pod/wards', async () => {
          await delay('infinite');
          return HttpResponse.json({ items: [] });
        }),
        http.get('*/sectors', async () => {
          await delay('infinite');
          return HttpResponse.json({ items: [] });
        })
      );
      signInAs('pod_chief');

      const { result } = renderHook(() => usePodSetup(), { wrapper: createWrapper() });

      expect(result.current.isLoading).toBe(true);
      expect(result.current.status).toEqual({
        isComplete: true,
        missingSteps: [],
        wards: [],
        sectors: [],
      });
      expect(result.current.isSetupComplete).toBe(true);
      expect(result.current.showPodAdmins).toBe(true);
    });
  });

  describe('when user is not authenticated', () => {
    it('should return empty state', () => {
      signInAs(null);

      const { result } = renderHook(() => usePodSetup(), { wrapper: createWrapper() });

      expect(result.current.isPodLevel).toBe(false);
      expect(result.current.status).toBeNull();
    });
  });
});
