import '@/lib/i18n';
import { describe, it, expect, vi } from 'vitest';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';

import { StateChangeModal } from './StateChangeModal';

describe('StateChangeModal', () => {
  it('should offer reopened but not closed', async () => {
    const user = userEvent.setup();
    render(
      <StateChangeModal isOpen onClose={vi.fn()} currentState="fixed" onSubmit={vi.fn()} />
    );

    await user.click(screen.getByRole('combobox'));

    expect(screen.getByRole('option', { name: 'Reopened' })).toBeInTheDocument();
    expect(screen.queryByRole('option', { name: 'Closed' })).not.toBeInTheDocument();
  });
});
