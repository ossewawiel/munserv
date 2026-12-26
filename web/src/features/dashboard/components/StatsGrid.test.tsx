import '@/lib/i18n';
import { describe, expect, it } from 'vitest';
import { render, screen } from '@testing-library/react';

import { StatsGrid } from './StatsGrid';
import type { DashboardStats } from '../types';

const stats: DashboardStats['stats'] = {
  totalOpen: 10,
  reportedThisWeek: 5,
  avgResolutionDays: 6.2,
  byState: { reported: 3, confirmed: 2, in_progress: 4, fixed: 1 },
  byType: { pothole: 4, water_leak: 3, street_light: 3 },
};

describe('StatsGrid', () => {
  it('shows the average days to fix from the server', () => {
    render(<StatsGrid stats={stats} />);

    expect(screen.getByText('6.2')).toBeInTheDocument();
  });
});
