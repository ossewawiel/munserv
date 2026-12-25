import '@/lib/i18n';
import { describe, it, expect } from 'vitest';
import { render, screen } from '@testing-library/react';

import { IssueStateBadge } from './IssueStateBadge';

describe('IssueStateBadge', () => {
  it('should show Reopened when state is reopened', () => {
    render(<IssueStateBadge state="reopened" />);

    expect(screen.getByText('Reopened')).toBeInTheDocument();
  });

  it('should show Closed when state is closed', () => {
    render(<IssueStateBadge state="closed" />);

    expect(screen.getByText('Closed')).toBeInTheDocument();
  });
});
