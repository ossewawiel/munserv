import { useMemo } from 'react';

import { usePodSectors, usePodWards } from '@/features/pod-settings/hooks';
import { useAuth } from '@/shared/hooks/useAuth';
import { hasPermission, isAdminRole, SUPER_USER_ROLE } from '@/shared/types/admin';

/**
 * Setup step identifiers for tracking incomplete configuration
 */
export type SetupStep = 'pod_name' | 'pod_boundaries' | 'wards_sectors' | 'first_admin';

/**
 * Pod setup status
 */
export interface PodSetupStatus {
  /** Whether all required setup steps are complete */
  isComplete: boolean;
  /** List of missing setup steps */
  missingSteps: SetupStep[];
  /** List of configured wards (for navigation submenu) */
  wards: Array<{ id: string; name: string }>;
  /** List of configured sectors (for navigation submenu) */
  sectors: Array<{ id: string; name: string }>;
}

/**
 * Derived setup state for UI consumption
 */
export interface PodSetupState {
  /** Raw setup status */
  status: PodSetupStatus | null;
  /** Whether the pod setup is complete enough to show full navigation */
  isSetupComplete: boolean;
  /** Whether to show ward/sector dashboard submenus */
  showAreaDashboards: boolean;
  /** Whether to show pod administrators menu */
  showPodAdmins: boolean;
  /** Whether the current user is a pod-level admin */
  isPodLevel: boolean;
  /** Loading state */
  isLoading: boolean;
}

// The backend never marks the boundary, area and first-admin steps done yet (#338).
const SETUP_ASSUMED_COMPLETE = { isComplete: true, missingSteps: [] as SetupStep[] };

/**
 * Hook to get pod setup status for navigation and UI decisions.
 * Only returns data for users with pod_admin or higher permissions.
 * Wards and sectors come from the server; setup completion is assumed.
 */
export function usePodSetup(): PodSetupState {
  const { admin } = useAuth();
  // Super users and pod-level admins can see pod setup
  const isPodLevel = Boolean(
    admin &&
      (admin.role === SUPER_USER_ROLE ||
        (isAdminRole(admin.role) && hasPermission(admin.role, 'pod_admin')))
  );

  const wards = usePodWards({ enabled: isPodLevel });
  const sectors = usePodSectors({ enabled: isPodLevel });
  const isLoading = isPodLevel && (wards.isLoading || sectors.isLoading);

  const state = useMemo<PodSetupState>(() => {
    if (!isPodLevel) {
      return {
        status: null,
        isSetupComplete: false,
        showAreaDashboards: false,
        showPodAdmins: false,
        isPodLevel: false,
        isLoading: false,
      };
    }

    const status: PodSetupStatus = {
      ...SETUP_ASSUMED_COMPLETE,
      wards: wards.data ?? [],
      sectors: sectors.data ?? [],
    };

    // Show area dashboards when areas are configured
    const showAreaDashboards = status.wards.length > 0 || status.sectors.length > 0;

    // Show pod admins when setup is complete (pod chief can manage admins)
    const showPodAdmins = status.isComplete;

    return {
      status,
      isSetupComplete: status.isComplete,
      showAreaDashboards,
      showPodAdmins,
      isPodLevel: true,
      isLoading,
    };
  }, [isPodLevel, wards.data, sectors.data, isLoading]);

  return state;
}
