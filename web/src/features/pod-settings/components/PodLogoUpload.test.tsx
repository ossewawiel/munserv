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

const UPLOADED_URL = 'http://localhost:8080/uploads/mock-logo.png';
const OVERSIZE_BYTES = 5 * 1024 * 1024 + 1;

function renderWithProviders(ui: ReactNode) {
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
  return render(
    <QueryClientProvider client={queryClient}>
      <FeedbackProvider>{ui}</FeedbackProvider>
    </QueryClientProvider>
  );
}

async function pickFile(file: File): Promise<void> {
  await screen.findByRole('img', { name: /pod logo/i });
  const input = document.querySelector<HTMLInputElement>('input[type="file"]');
  if (!input) throw new Error('file input missing');
  await userEvent.upload(input, file, { applyAccept: false });
}

describe('PodLogoUpload', () => {
  beforeEach(() => {
    server.resetHandlers();
  });

  it('should upload the chosen file and show the new logo', async () => {
    renderWithProviders(<PodLogoUpload />);

    await pickFile(new File(['x'], 'logo.png', { type: 'image/png' }));

    await waitFor(() =>
      expect(screen.getByRole('img', { name: /pod logo/i })).toHaveAttribute('src', UPLOADED_URL)
    );
    expect(await screen.findByText(/logo updated/i)).toBeInTheDocument();
    expect(screen.getByText('logo.png')).toBeInTheDocument();
  });

  it('should reject a file that is not an image', async () => {
    let uploaded = false;
    server.use(
      http.post('*/pod/logo', () => {
        uploaded = true;
        return HttpResponse.json({ logoUrl: UPLOADED_URL });
      })
    );
    renderWithProviders(<PodLogoUpload />);

    await pickFile(new File(['x'], 'notes.pdf', { type: 'application/pdf' }));

    expect(await screen.findByText(/not an image/i)).toBeInTheDocument();
    expect(uploaded).toBe(false);
    expect(screen.getByRole('img', { name: /pod logo/i })).toHaveAttribute(
      'src',
      mockPodSettings.logoUrl
    );
  });

  it('should reject a file larger than five megabytes', async () => {
    let uploaded = false;
    server.use(
      http.post('*/pod/logo', () => {
        uploaded = true;
        return HttpResponse.json({ logoUrl: UPLOADED_URL });
      })
    );
    renderWithProviders(<PodLogoUpload />);

    const big = new File(['x'], 'big.png', { type: 'image/png' });
    Object.defineProperty(big, 'size', { value: OVERSIZE_BYTES });
    await pickFile(big);

    expect(await screen.findByText(/larger than 5MB/i)).toBeInTheDocument();
    expect(uploaded).toBe(false);
  });

  it('should disable the button while the upload is in flight', async () => {
    server.use(http.post('*/pod/logo', () => new Promise(() => {})));
    renderWithProviders(<PodLogoUpload />);

    await pickFile(new File(['x'], 'logo.png', { type: 'image/png' }));

    const button = await screen.findByRole('button', { name: /uploading/i });
    expect(button).toBeDisabled();
  });

  it('should show the server message when the upload fails', async () => {
    server.use(
      http.post('*/pod/logo', () =>
        HttpResponse.json(
          { code: 'validation_error', message: 'Image is corrupt.' },
          { status: 400 }
        )
      )
    );
    renderWithProviders(<PodLogoUpload />);

    await pickFile(new File(['x'], 'logo.png', { type: 'image/png' }));

    expect(await screen.findByText('Image is corrupt.')).toBeInTheDocument();
    expect(screen.getByRole('img', { name: /pod logo/i })).toHaveAttribute(
      'src',
      mockPodSettings.logoUrl
    );
  });
});
