import { describe, it, expect, beforeEach, vi } from 'vitest';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { http, HttpResponse } from 'msw';
import type { ReactNode } from 'react';

import { server } from '@/test/mocks/server';
import type { Message } from '@/shared/types/message';
import { MessagesPage } from './MessagesPage';

vi.mock('@/components/templates/DashboardLayout', () => ({
  DashboardLayout: ({ children }: { children: ReactNode }) => <div>{children}</div>,
}));

vi.mock('@/components/molecules/Breadcrumbs', () => ({
  Breadcrumbs: () => null,
}));

vi.mock('react-i18next', () => ({
  useTranslation: () => ({
    t: (key: string, fallback?: string) => fallback || key,
  }),
}));

const WELCOME_TASKS = [
  'Change your temporary password.',
  'Complete your profile (optional, you can skip it).',
  'Open Messages to see what needs your attention.',
] as const;

const welcome: Message = {
  id: 'msg-welcome',
  type: 'admin_welcome',
  title: 'Welcome to MunServ',
  body: 'Welcome, Jane Ward. Your administrator account is ready. Complete the tasks below to get started.',
  recipientId: 'admin-1',
  recipientType: 'admin',
  senderType: 'system',
  status: 'unread',
  actionType: 'acknowledge',
  createdAt: '2026-01-19T11:00:00Z',
  metadata: { tasks: [...WELCOME_TASKS], role: 'pod_admin' },
};

const stepdownRequest: Message = {
  id: 'msg-stepdown',
  type: 'ground_admin_stepdown_request',
  title: 'Step-down request',
  body: 'Sipho Dlamini asks to step down as ground admin.',
  recipientId: 'admin-1',
  recipientType: 'admin',
  senderType: 'member',
  status: 'read',
  actionType: 'approve_reject',
  createdAt: '2026-01-19T12:00:00Z',
};

// Ids sent to PATCH /messages/:id/read; reset in beforeEach.
let readCalls: string[] = [];

function renderPage() {
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });

  return render(
    <QueryClientProvider client={queryClient}>
      <MemoryRouter initialEntries={['/messages']}>
        <Routes>
          <Route path="/messages" element={<MessagesPage />} />
          <Route path="/messages/:id" element={<MessagesPage />} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>
  );
}

describe('MessagesPage', () => {
  beforeEach(() => {
    readCalls = [];
    server.use(
      http.get('*/messages', () =>
        HttpResponse.json({ items: [welcome], total: 1, page: 1, unreadCount: 1 })
      ),
      http.get('*/messages/:id', () => HttpResponse.json(welcome)),
      http.patch('*/messages/:id/read', ({ params }) => {
        readCalls.push(String(params.id));
        return HttpResponse.json({ ...welcome, status: 'read' });
      })
    );
  });

  it('should list the welcome message for a new administrator', async () => {
    renderPage();

    expect(
      await screen.findByRole('button', { name: /Welcome to MunServ/ })
    ).toBeInTheDocument();
  });

  it('should show the first tasks when the welcome message opens', async () => {
    renderPage();

    expect(
      await screen.findByRole('heading', { name: 'Welcome to MunServ' })
    ).toBeInTheDocument();
    expect(screen.getByText('Your first tasks')).toBeInTheDocument();
    for (const task of WELCOME_TASKS) {
      expect(screen.getByText(task)).toBeInTheDocument();
    }
    expect(screen.getByRole('button', { name: 'Dismiss' })).toBeInTheDocument();
  });

  it('should mark the welcome message read when it is opened', async () => {
    const user = userEvent.setup();
    renderPage();

    await user.click(await screen.findByRole('button', { name: /Welcome to MunServ/ }));

    await waitFor(() => expect(readCalls).toContain('msg-welcome'));
  });

  it('should reject a step-down request with the reason', async () => {
    let current: Message = stepdownRequest;
    let actionBody: unknown;
    server.use(
      http.get('*/messages', () =>
        HttpResponse.json({ items: [current], total: 1, page: 1, unreadCount: 0 })
      ),
      http.get('*/messages/:id', () => HttpResponse.json(current)),
      http.post('*/messages/:id/action', async ({ request }) => {
        actionBody = await request.json();
        current = { ...stepdownRequest, status: 'actioned', actionResult: 'rejected' };
        return HttpResponse.json(current);
      })
    );
    const user = userEvent.setup();
    renderPage();

    await user.click(await screen.findByRole('button', { name: 'Reject' }));
    await user.type(screen.getByLabelText('Please provide a reason'), 'Not eligible');
    await user.click(screen.getByRole('button', { name: 'Confirm' }));

    await waitFor(() =>
      expect(actionBody).toEqual({ action: 'reject', note: 'Not eligible' })
    );
    await waitFor(() =>
      expect(screen.queryByRole('button', { name: 'Reject' })).not.toBeInTheDocument()
    );
    expect(screen.getByText('rejected')).toBeInTheDocument();
  });
});
