import '@/lib/i18n';
import { describe, it, expect, vi } from 'vitest';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';

import { IssueFilters } from './IssueFilters';

describe('IssueFilters', () => {
  it('should offer reopened and closed when the state filter opens', async () => {
    const user = userEvent.setup();
    render(
      <IssueFilters onStateChange={vi.fn()} onTypeChange={vi.fn()} onClear={vi.fn()} />
    );

    const [stateSelect] = screen.getAllByRole('combobox');
    await user.click(stateSelect);

    expect(screen.getByRole('option', { name: 'Reopened' })).toBeInTheDocument();
    expect(screen.getByRole('option', { name: 'Closed' })).toBeInTheDocument();
  });
});
