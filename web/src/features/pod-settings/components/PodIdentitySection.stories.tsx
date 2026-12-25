import type { ReactElement } from 'react';
import type { Decorator, Meta, StoryObj } from '@storybook/react-vite';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { http, HttpResponse } from 'msw';
import { expect, userEvent, waitFor, within } from 'storybook/test';

import { worker } from '@/test/mocks/browser';
import { FeedbackProvider } from '@/shared/hooks/FeedbackProvider';
import { PodIdentitySection } from './PodIdentitySection';
import { podSettingsKeys } from '../hooks';
import type { PodSettings } from '../types';

// A local asset, not a remote URL: nothing outside the harness can fetch a
// real pod-logo URL, so every "with logo" baseline showed a broken-image
// glyph. This one always resolves, in Storybook and in the screenshot gate.
const podWithLogo: PodSettings = {
  name: 'Ward42',
  displayName: 'Munserv Pod Ward42',
  logoUrl: '/assets/app-mark.png',
};

const podWithoutLogo: PodSettings = {
  name: 'Ward42',
  displayName: 'Munserv Pod Ward42',
  logoUrl: null,
};

function withQueryData(settings: PodSettings): Decorator {
  return (Story): ReactElement => {
    const queryClient = new QueryClient({
      defaultOptions: {
        queries: {
          retry: false,
          staleTime: Infinity,
          refetchOnMount: false,
          refetchOnWindowFocus: false,
        },
        mutations: { retry: false },
      },
    });
    queryClient.setQueryData(podSettingsKeys.all, settings);

    return (
      <QueryClientProvider client={queryClient}>
        <FeedbackProvider>
          <Story />
        </FeedbackProvider>
      </QueryClientProvider>
    );
  };
}

const meta = {
  title: 'Features/PodSettings/PodIdentitySection',
  component: PodIdentitySection,
} satisfies Meta<typeof PodIdentitySection>;

export default meta;
type Story = StoryObj<typeof meta>;

export const Main: Story = {
  decorators: [withQueryData(podWithLogo)],
};

export const IdentityNoLogo: Story = {
  decorators: [withQueryData(podWithoutLogo)],
};

export const IdentityDirty: Story = {
  decorators: [withQueryData(podWithLogo)],
  play: async ({ canvasElement }) => {
    const canvas = within(canvasElement.ownerDocument.body);
    const nameField = await canvas.findByLabelText(/pod name/i);

    await waitFor(() => expect(nameField).toHaveValue(podWithLogo.name));

    await userEvent.clear(nameField);
    await userEvent.type(nameField, 'Ward 42');

    await expect(canvas.getByRole('button', { name: /reset/i })).toBeEnabled();
    await expect(canvas.getByRole('button', { name: /save changes/i })).toBeEnabled();
  },
};

export const IdentityInvalidName: Story = {
  decorators: [withQueryData(podWithLogo)],
  play: async ({ canvasElement }) => {
    const canvas = within(canvasElement.ownerDocument.body);
    const nameField = await canvas.findByLabelText(/pod name/i);

    // The ref-guarded prefill effect races userEvent.clear: without waiting
    // for it first, the effect can rewrite the field after the clear and
    // the typed value gets appended to the original name instead of
    // replacing it.
    await waitFor(() => expect(nameField).toHaveValue(podWithLogo.name));

    await userEvent.clear(nameField);
    await userEvent.type(nameField, 'W');

    await expect(canvas.getByText(/at least 2 characters/i)).toBeInTheDocument();
    await expect(canvas.getByRole('button', { name: /save changes/i })).toBeDisabled();
  },
};

export const IdentitySaving: Story = {
  decorators: [withQueryData(podWithLogo)],
  beforeEach: () => {
    worker.use(http.patch('*/pod/settings', () => new Promise(() => {})));
  },
  play: async ({ canvasElement }) => {
    const canvas = within(canvasElement.ownerDocument.body);
    const nameField = await canvas.findByLabelText(/pod name/i);

    await waitFor(() => expect(nameField).toHaveValue(podWithLogo.name));

    await userEvent.clear(nameField);
    await userEvent.type(nameField, 'Ward 42');
    await userEvent.click(canvas.getByRole('button', { name: /save changes/i }));

    await waitFor(() => expect(canvas.getByRole('button', { name: /save changes/i })).toBeDisabled());
  },
};

export const IdentityServerError: Story = {
  decorators: [withQueryData(podWithLogo)],
  beforeEach: () => {
    worker.use(
      http.patch('*/pod/settings', () =>
        HttpResponse.json(
          { code: 'validation_error', message: 'Pod name is already taken.' },
          { status: 400 }
        )
      )
    );
  },
  play: async ({ canvasElement }) => {
    const canvas = within(canvasElement.ownerDocument.body);
    const nameField = await canvas.findByLabelText(/pod name/i);

    await waitFor(() => expect(nameField).toHaveValue(podWithLogo.name));

    await userEvent.clear(nameField);
    await userEvent.type(nameField, 'Ward 42');
    await userEvent.click(canvas.getByRole('button', { name: /save changes/i }));

    await waitFor(() => expect(canvas.getByText(/pod name is already taken/i)).toBeInTheDocument());
  },
};

function pickLogo(file: File): (context: { canvasElement: HTMLElement }) => Promise<void> {
  return async ({ canvasElement }) => {
    const canvas = within(canvasElement.ownerDocument.body);
    await canvas.findByRole('button', { name: /replace logo/i });
    const input = canvasElement.ownerDocument.querySelector<HTMLInputElement>('input[type="file"]');
    if (!input) throw new Error('file input not rendered');

    await userEvent.upload(input, file, { applyAccept: false });
  };
}

export const LogoUpload: Story = {
  decorators: [withQueryData(podWithLogo)],
  beforeEach: () => {
    worker.use(
      http.post('*/pod/logo', () => HttpResponse.json({ logoUrl: '/assets/app-mark.png' }))
    );
  },
  play: async (context) => {
    await pickLogo(new File(['x'], 'ward42-crest.png', { type: 'image/png' }))(context);
    const canvas = within(context.canvasElement.ownerDocument.body);
    await waitFor(() => expect(canvas.getByText(/logo updated/i)).toBeInTheDocument());
  },
};

export const LogoUploadError: Story = {
  decorators: [withQueryData(podWithLogo)],
  play: async (context) => {
    const tooBig = new File([new Uint8Array(5 * 1024 * 1024 + 1)], 'ward42-crest.png', {
      type: 'image/png',
    });
    await pickLogo(tooBig)(context);
    const canvas = within(context.canvasElement.ownerDocument.body);
    await waitFor(() => expect(canvas.getByText(/larger than 5MB/i)).toBeInTheDocument());
  },
};

export const LogoUploading: Story = {
  decorators: [withQueryData(podWithLogo)],
  beforeEach: () => {
    worker.use(http.post('*/pod/logo', () => new Promise(() => {})));
  },
  play: async (context) => {
    await pickLogo(new File(['x'], 'ward42-crest.png', { type: 'image/png' }))(context);
    const canvas = within(context.canvasElement.ownerDocument.body);
    await waitFor(() => expect(canvas.getByRole('button', { name: /uploading/i })).toBeDisabled());
    await expect(canvas.getByRole('button', { name: /save changes/i })).toBeDisabled();
  },
};

export const IdentitySaved: Story = {
  decorators: [withQueryData(podWithLogo)],
  beforeEach: () => {
    worker.use(
      http.patch('*/pod/settings', () =>
        HttpResponse.json({
          name: 'Ward 42',
          displayName: 'Munserv Pod Ward 42',
          logoUrl: podWithLogo.logoUrl,
        })
      )
    );
  },
  play: async ({ canvasElement }) => {
    const canvas = within(canvasElement.ownerDocument.body);
    const nameField = await canvas.findByLabelText(/pod name/i);

    await waitFor(() => expect(nameField).toHaveValue(podWithLogo.name));

    await userEvent.clear(nameField);
    await userEvent.type(nameField, 'Ward 42');
    await userEvent.click(canvas.getByRole('button', { name: /save changes/i }));

    await waitFor(() => expect(canvas.getByText(/header now reads/i)).toBeInTheDocument());
  },
};
