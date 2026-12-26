import { existsSync, statSync } from 'node:fs';
import { resolve } from 'node:path';

import { describe, expect, it } from 'vitest';

import { mapBackground } from './mapBackground';

const TALL_SCREEN = '@media (max-aspect-ratio: 3/4)';
const styles = mapBackground('var(--tint)');
const modern = styles['@supports (background-image: image-set(url("a.avif") type("image/avif")))'];
const images = [
  styles.backgroundImage,
  styles[TALL_SCREEN].backgroundImage,
  modern.backgroundImage,
  modern[TALL_SCREEN].backgroundImage,
];
const files = (image: string): string[] => [...image.matchAll(/url\("([^"]+)"\)/g)].map((match) => match[1] ?? '');

describe('mapBackground', () => {
  it('lays the tint over every version of the map', () => {
    const tint = 'color-mix(in srgb, var(--tint) 85%, transparent)';

    for (const image of images) {
      expect(image.startsWith(`linear-gradient(${tint}, ${tint}), `)).toBe(true);
    }
  });

  it('gives a tall screen its own cut, and offers AVIF before WebP', () => {
    expect(files(modern.backgroundImage)).toEqual([
      '/assets/vintage-map-landscape.avif',
      '/assets/vintage-map-landscape.webp',
    ]);
    expect(files(modern[TALL_SCREEN].backgroundImage)).toEqual([
      '/assets/vintage-map-portrait.avif',
      '/assets/vintage-map-portrait.webp',
    ]);
  });

  it('uses only a plain WebP file outside the @supports rule', () => {
    expect(styles.backgroundImage).not.toContain('image-set');
    expect(files(styles.backgroundImage)).toEqual(['/assets/vintage-map-landscape.webp']);
    expect(styles[TALL_SCREEN].backgroundImage).not.toContain('image-set');
    expect(files(styles[TALL_SCREEN].backgroundImage)).toEqual(['/assets/vintage-map-portrait.webp']);
  });

  it('names only files that exist and weigh 150 KB or less', () => {
    for (const file of images.flatMap(files)) {
      const path = resolve(process.cwd(), `public${file}`);

      expect(existsSync(path), file).toBe(true);
      expect(statSync(path).size, file).toBeLessThanOrEqual(150_000);
    }
  });
});
