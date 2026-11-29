import type { ReactElement } from 'react';
import type { Decorator, Meta, StoryObj } from '@storybook/react-vite';
import { Routes, Route } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { http, HttpResponse } from 'msw';

import type { AdminUser } from '@/features/auth/types';
import { worker } from '@/test/mocks/browser';
import { ReportsPage } from './ReportsPage';

const podChief: AdminUser = {
  id: 'admin-1',
  email: 'chief@ward42.example.com',
  displayName: 'Thandi Mokoena',
  sectorId: null,
  role: 'pod_chief',
};

const WARD_ID = '550e8400-e29b-41d4-a716-446655440030';

function withAuth(): Decorator {
  return (Story): ReactElement => {
    localStorage.setItem('accessToken', 'storybook-token');
    localStorage.setItem('admin', JSON.stringify(podChief));

    const queryClient = new QueryClient({
      defaultOptions: {
        queries: {
          retry: false,
          staleTime: Infinity,
          refetchOnMount: false,
          refetchOnWindowFocus: false,
        },
      },
    });

    return (
      <QueryClientProvider client={queryClient}>
        <Story />
      </QueryClientProvider>
    );
  };
}

const meta = {
  title: 'Features/Reports/ReportsPage',
  component: ReportsPage,
  // The Reports menu in the baselines names these two sectors.
  beforeEach: () => {
    worker.use(
      http.get('*/sectors', () =>
        HttpResponse.json({
          items: [
            {
              id: '550e8400-e29b-41d4-a716-446655440001',
              name: 'Ward 42 - Northcliff',
              center: { latitude: -26.2041, longitude: 28.0473 },
            },
            {
              id: '550e8400-e29b-41d4-a716-446655440002',
              name: 'Ward 43 - Fairlands',
              center: { latitude: -26.21, longitude: 28.05 },
            },
          ],
        })
      )
    );
  },
} satisfies Meta<typeof ReportsPage>;

export default meta;
type Story = StoryObj<typeof meta>;

export const General: Story = {
  args: { scope: 'pod' },
  parameters: { router: { initialEntries: ['/reports/general'] } },
  decorators: [withAuth()],
  render: () => (
    <Routes>
      <Route path="/reports/general" element={<ReportsPage scope="pod" />} />
    </Routes>
  ),
};

export const WardScope: Story = {
  args: { scope: 'ward' },
  parameters: { router: { initialEntries: [`/reports/ward/${WARD_ID}?tab=issues`] } },
  decorators: [withAuth()],
  render: () => (
    <Routes>
      <Route path="/reports/ward/:wardId" element={<ReportsPage scope="ward" />} />
    </Routes>
  ),
};
