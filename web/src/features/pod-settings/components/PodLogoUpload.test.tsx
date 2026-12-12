import { describe, it, expect, beforeEach } from 'vitest';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { http, HttpResponse } from 'msw';
import type { ReactNode } from 'react';
import { server } from '@/test/mocks/server';
import { mockPodSettings } from '@/test/mocks/handlers';
import { FeedbackProvider } from '@/shared/hooks/FeedbackProvider';
import { PodLogoUpload } from './PodLogoUpload';
import { podSettingsKeys } from '../hooks';

const MEGABYTE = 1024 * 1024;

function renderUploader(ui: ReactNode = <PodLogoUpload />) {
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
  queryClient.setQueryData(podSettingsKeys.all, mockPodSettings);

  render(
    <QueryClientProvider client={queryClient}>
      <FeedbackProvider>{ui}</FeedbackProvider>
    </QueryClientProvider>
  );
  return queryClient;
}

function fileInput(): HTMLInputElement {
  const input = document.querySelector<HTMLInputElement>('input[type="file"]');
  if (!input) throw new Error('file input not rendered');
  return input;
}

describe('PodLogoUpload', () => {
  beforeEach(() => {
    server.resetHandlers();
  });

  it('should upload the chosen file and show the new logo', async () => {
    const queryClient = renderUploader();

    await userEvent.upload(fileInput(), new File(['x'], 'logo.png', { type: 'image/png' }));

    await waitFor(() =>
      expect(screen.getByRole('img', { name: /pod logo/i })).toHaveAttribute(
        'src',
        'http://localhost:8080/uploads/mock-logo.png'
      )
    );
    expect(queryClient.getQueryData(podSettingsKeys.all)).toMatchObject({
      logoUrl: 'http://localhost:8080/uploads/mock-logo.png',
    });
    expect(await screen.findByText(/logo updated/i)).toBeInTheDocument();
    expect(screen.getByText('logo.png')).toBeInTheDocument();
  });

  it('should reject a file that is not an image', async () => {
    let uploads = 0;
    server.use(
      http.post('*/pod/logo', () => {
        uploads += 1;
        return HttpResponse.json({ logoUrl: 'x' });
      })
    );
    renderUploader();

    await userEvent.upload(fileInput(), new File(['x'], 'notes.pdf', { type: 'application/pdf' }), {
      applyAccept: false,
    });

    expect(await screen.findByText(/not an image/i)).toBeInTheDocument();
    expect(uploads).toBe(0);
  });

  it('should reject a file larger than five megabytes', async () => {
    let uploads = 0;
    server.use(
      http.post('*/pod/logo', () => {
        uploads += 1;
        return HttpResponse.json({ logoUrl: 'x' });
      })
    );
    renderUploader();

    const big = new File([new Uint8Array(5 * MEGABYTE + 1)], 'big.png', { type: 'image/png' });
    await userEvent.upload(fileInput(), big);

    expect(await screen.findByText(/larger than 5MB/i)).toBeInTheDocument();
    expect(uploads).toBe(0);
    expect(screen.getByRole('img', { name: /pod logo/i })).toHaveAttribute(
      'src',
      mockPodSettings.logoUrl
    );
  });

  it('should disable the button while the upload is in flight', async () => {
    server.use(http.post('*/pod/logo', () => new Promise(() => {})));
    renderUploader();

    await userEvent.upload(fileInput(), new File(['x'], 'logo.png', { type: 'image/png' }));

    const button = await screen.findByRole('button', { name: /uploading/i });
    expect(button).toBeDisabled();
  });

  it('should show the server message when the upload fails', async () => {
    server.use(
      http.post('*/pod/logo', () =>
        HttpResponse.json(
          { code: 'validation_error', message: 'The file is not a valid image.' },
          { status: 400 }
        )
      )
    );
    renderUploader();

    await userEvent.upload(fileInput(), new File(['x'], 'logo.png', { type: 'image/png' }));

    expect(await screen.findByText('The file is not a valid image.')).toBeInTheDocument();
    expect(screen.getByRole('img', { name: /pod logo/i })).toHaveAttribute(
      'src',
      mockPodSettings.logoUrl
    );
  });
});
