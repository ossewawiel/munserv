import { describe, it, expect, vi, beforeEach } from 'vitest';
import { renderHook, waitFor } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import type { ReactNode } from 'react';
import { http, HttpResponse } from 'msw';
import { server } from '@/test/mocks/server';
import {
  usePodSettings,
  useUpdatePodSettings,
  usePodWards,
  usePodSectors,
  useUploadPodLogo,
  podSettingsKeys,
} from './hooks';
import { mockPodSettings } from '@/test/mocks/handlers';

function createTestQueryClient() {
  return new QueryClient({
    defaultOptions: {
      queries: { retry: false },
      mutations: { retry: false },
    },
  });
}

function createWrapper(queryClient: QueryClient) {
  return function Wrapper({ children }: { children: ReactNode }) {
    return <QueryClientProvider client={queryClient}>{children}</QueryClientProvider>;
  };
}

describe('pod-settings hooks', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    server.resetHandlers();
  });

  describe('usePodSettings', () => {
    it('should load the pod settings', async () => {
      const queryClient = createTestQueryClient();
      const { result } = renderHook(() => usePodSettings(), {
        wrapper: createWrapper(queryClient),
      });

      await waitFor(() => expect(result.current.isSuccess).toBe(true));

      expect(result.current.data?.name).toBe(mockPodSettings.name);
    });

    it('should not fetch when disabled', async () => {
      const queryClient = createTestQueryClient();
      const { result } = renderHook(() => usePodSettings({ enabled: false }), {
        wrapper: createWrapper(queryClient),
      });

      expect(result.current.isFetching).toBe(false);
      expect(result.current.data).toBeUndefined();
      expect(result.current.fetchStatus).toBe('idle');
    });
  });

  describe('usePodWards', () => {
    it('should return wards when enabled', async () => {
      const queryClient = createTestQueryClient();
      const { result } = renderHook(() => usePodWards({ enabled: true }), {
        wrapper: createWrapper(queryClient),
      });

      await waitFor(() => expect(result.current.isSuccess).toBe(true));

      expect(result.current.data).toEqual([
        { id: '550e8400-e29b-41d4-a716-446655440030', name: 'Test Ward North' },
      ]);
    });

    it('should not request wards when disabled', async () => {
      let requests = 0;
      server.use(
        http.get('*/pod/wards', () => {
          requests += 1;
          return HttpResponse.json({ items: [] });
        })
      );
      const queryClient = createTestQueryClient();
      const { result } = renderHook(() => usePodWards({ enabled: false }), {
        wrapper: createWrapper(queryClient),
      });

      await new Promise((resolve) => setTimeout(resolve, 20));

      expect(result.current.fetchStatus).toBe('idle');
      expect(result.current.data).toBeUndefined();
      expect(requests).toBe(0);
    });
  });

  describe('usePodSectors', () => {
    it('should return sectors as id and name', async () => {
      const queryClient = createTestQueryClient();
      const { result } = renderHook(() => usePodSectors({ enabled: true }), {
        wrapper: createWrapper(queryClient),
      });

      await waitFor(() => expect(result.current.isSuccess).toBe(true));

      expect(result.current.data).toEqual([
        { id: 'sector-1', name: 'Ward 42' },
        { id: 'sector-2', name: 'Ward 43' },
      ]);
    });
  });

  describe('useUpdatePodSettings', () => {
    it('should replace the cached settings after an update', async () => {
      const queryClient = createTestQueryClient();
      queryClient.setQueryData(podSettingsKeys.all, mockPodSettings);

      const { result } = renderHook(() => useUpdatePodSettings(), {
        wrapper: createWrapper(queryClient),
      });

      result.current.mutate({ name: 'Ward 42' });

      await waitFor(() =>
        expect(queryClient.getQueryData(podSettingsKeys.all)).toEqual({
          name: 'Ward 42',
          displayName: 'Munserv Pod Ward 42',
          logoUrl: mockPodSettings.logoUrl,
        })
      );
    });
  });

  describe('useUploadPodLogo', () => {
    const logoFile = new File(['x'], 'logo.png', { type: 'image/png' });

    it('should save the uploaded logo url to the pod settings', async () => {
      let patchBody: unknown;
      server.use(
        http.patch('*/pod/settings', async ({ request }) => {
          patchBody = await request.json();
          return HttpResponse.json({
            ...mockPodSettings,
            logoUrl: 'http://localhost:8080/uploads/mock-logo.png',
          });
        })
      );
      const queryClient = createTestQueryClient();
      queryClient.setQueryData(podSettingsKeys.all, mockPodSettings);
      const { result } = renderHook(() => useUploadPodLogo(), {
        wrapper: createWrapper(queryClient),
      });

      result.current.mutate(logoFile);

      await waitFor(() => expect(result.current.isSuccess).toBe(true));
      expect(patchBody).toEqual({ logoUrl: 'http://localhost:8080/uploads/mock-logo.png' });
      expect(queryClient.getQueryData<{ logoUrl: string }>(podSettingsKeys.all)?.logoUrl).toBe(
        'http://localhost:8080/uploads/mock-logo.png'
      );
    });

    it('should leave the cached settings unchanged when the upload fails', async () => {
      server.use(
        http.post('*/pod/logo', () =>
          HttpResponse.json({ code: 'internal_error', message: 'boom' }, { status: 500 })
        )
      );
      const queryClient = createTestQueryClient();
      queryClient.setQueryData(podSettingsKeys.all, mockPodSettings);
      const { result } = renderHook(() => useUploadPodLogo(), {
        wrapper: createWrapper(queryClient),
      });

      result.current.mutate(logoFile);

      await waitFor(() => expect(result.current.isError).toBe(true));
      expect(queryClient.getQueryData(podSettingsKeys.all)).toEqual(mockPodSettings);
    });
  });
});
