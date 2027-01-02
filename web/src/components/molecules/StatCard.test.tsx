import { render, screen } from '@testing-library/react';
import { afterEach, describe, expect, it } from 'vitest';
import { ThemeProvider } from '@mui/material/styles';

import { createPodTheme, defaultPodConfig } from '@/theme';
import { StatCard } from './StatCard';

const theme = createPodTheme(defaultPodConfig);
const white = 'var(--munserv-palette-common-white)';
const fadedWhite = 'rgba(255, 255, 255, 0.7)';
const textPrimary = 'var(--munserv-palette-text-primary)';

function renderCard(colored: boolean, mode: 'light' | 'dark'): void {
  render(
    <ThemeProvider theme={theme} defaultMode={mode}>
      <StatCard title="Open issues" value={42} subtitle="Across all sectors" colored={colored} />
    </ThemeProvider>
  );
}

function colorOf(text: string): string {
  return getComputedStyle(screen.getByText(text)).color;
}

describe.each(['light', 'dark'] as const)('StatCard in the %s theme', (mode) => {
  afterEach(() => {
    localStorage.clear();
  });

  it('shows white text on a coloured card', () => {
    renderCard(true, mode);

    expect(colorOf('42')).toBe(white);
    expect(colorOf('Open issues')).toBe(fadedWhite);
    expect(colorOf('Across all sectors')).toBe(fadedWhite);
  });

  it('keeps the inherited text colour on a plain card', () => {
    renderCard(false, mode);

    expect(colorOf('42')).toBe(textPrimary);
    expect(colorOf('Open issues')).toBe(textPrimary);
    expect(colorOf('Across all sectors')).toBe(textPrimary);
  });
});
