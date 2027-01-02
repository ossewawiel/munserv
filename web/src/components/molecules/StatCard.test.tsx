import { render, screen } from '@testing-library/react';
import { afterEach, describe, expect, it } from 'vitest';
import { ThemeProvider } from '@mui/material/styles';

import { createPodTheme, defaultPodConfig } from '@/theme';
import { StatCard, type StatCardProps } from './StatCard';

const theme = createPodTheme(defaultPodConfig);
const white = 'rgb(255, 255, 255)';
const dark = 'rgb(26, 28, 27)';
const textPrimary = 'var(--munserv-palette-text-primary)';

function renderCard(mode: 'light' | 'dark', colored?: StatCardProps['variant']): void {
  render(
    <ThemeProvider theme={theme} defaultMode={mode}>
      <StatCard
        title="Open issues"
        value={42}
        subtitle="Across all sectors"
        variant={colored}
        colored={colored !== undefined}
      />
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

  it.each([
    ['primary', white],
    ['secondary', white],
    ['error', white],
    ['info', white],
    ['success', dark],
    ['warning', dark],
  ] as const)('shows readable text on a coloured %s card', (variant, color) => {
    renderCard(mode, variant);

    expect(colorOf('42')).toBe(color);
    expect(colorOf('Open issues')).toBe(color);
    expect(colorOf('Across all sectors')).toBe(color);
  });

  it('keeps the inherited text colour on a plain card', () => {
    renderCard(mode);

    expect(colorOf('42')).toBe(textPrimary);
    expect(colorOf('Open issues')).toBe(textPrimary);
    expect(colorOf('Across all sectors')).toBe(textPrimary);
  });
});
