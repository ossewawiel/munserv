import '@/lib/i18n';
import { describe, it, expect } from 'vitest';
import { render, screen } from '@testing-library/react';

import { MemberStatusBadge } from './MemberStatusBadge';

describe('MemberStatusBadge', () => {
  it('should show Deleted when status is deleted', () => {
    render(<MemberStatusBadge status="deleted" />);

    expect(screen.getByText('Deleted')).toBeInTheDocument();
  });
});
