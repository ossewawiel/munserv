import '@/lib/i18n';
import { describe, it, expect } from 'vitest';
import { render, screen } from '@testing-library/react';

import { IssuesByStateChart } from './IssuesByStateChart';

describe('IssuesByStateChart', () => {
  it('should list reopened and closed counts', () => {
    render(<IssuesByStateChart byState={{ reported: 2, reopened: 3, closed: 4 }} />);

    const reopenedRow = screen.getByText('Reopened').parentElement;
    const closedRow = screen.getByText('Closed').parentElement;
    expect(reopenedRow).toHaveTextContent('3');
    expect(closedRow).toHaveTextContent('4');
  });
});
