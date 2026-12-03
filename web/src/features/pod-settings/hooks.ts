import { useQuery, useMutation, useQueryClient, type UseQueryResult, type UseMutationResult } from '@tanstack/react-query';
import { authApi } from '@/features/auth/api';
import type { Sector } from '@/features/auth/types';
import { podSettingsApi } from './api';
import type { PodSettings, PodWard, UpdatePodSettingsRequest } from './types';

const AREA_LIST_STALE_TIME_MS = 5 * 60 * 1000;

export const podSettingsKeys = {
  all: ['pod', 'settings'] as const,
  wards: ['pod', 'wards'] as const,
};

/** Shared with `useSectors` in `features/auth/hooks.ts` so both read one cache entry. */
const sectorsKey = ['sectors'] as const;

interface UsePodSettingsOptions {
  enabled?: boolean;
}

interface UsePodAreaOptions {
  enabled: boolean;
}

export interface PodArea {
  id: string;
  name: string;
}

export function usePodSettings(options?: UsePodSettingsOptions): UseQueryResult<PodSettings> {
  return useQuery({
    queryKey: podSettingsKeys.all,
    queryFn: () => podSettingsApi.getSettings(),
    retry: false,
    enabled: options?.enabled ?? true,
  });
}

export function usePodWards({ enabled }: UsePodAreaOptions): UseQueryResult<PodWard[]> {
  return useQuery({
    queryKey: podSettingsKeys.wards,
    queryFn: () => podSettingsApi.listWards(),
    staleTime: AREA_LIST_STALE_TIME_MS,
    enabled,
  });
}

function toPodAreas(sectors: Sector[]): PodArea[] {
  return sectors.map(({ id, name }) => ({ id, name }));
}

export function usePodSectors({ enabled }: UsePodAreaOptions): UseQueryResult<PodArea[]> {
  return useQuery({
    queryKey: sectorsKey,
    queryFn: () => authApi.getSectors(),
    select: toPodAreas,
    enabled,
  });
}

export const podLogoUploadKey = ['pod', 'logo-upload'] as const;

export function useUploadPodLogo(): UseMutationResult<PodSettings, Error, File> {
  const queryClient = useQueryClient();

  return useMutation({
    mutationKey: podLogoUploadKey,
    mutationFn: async (file: File) => {
      const { logoUrl } = await podSettingsApi.uploadLogo(file);
      return podSettingsApi.updateSettings({ logoUrl });
    },
    onSuccess: (settings) => {
      queryClient.setQueryData(podSettingsKeys.all, settings);
    },
  });
}

export function useUpdatePodSettings(): UseMutationResult<
  PodSettings,
  Error,
  UpdatePodSettingsRequest
> {
  const queryClient = useQueryClient();

  return useMutation({
    mutationFn: (request: UpdatePodSettingsRequest) => podSettingsApi.updateSettings(request),
    onSuccess: (response) => {
      queryClient.setQueryData(podSettingsKeys.all, response);
    },
  });
}
