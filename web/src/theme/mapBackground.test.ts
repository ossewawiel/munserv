import { existsSync, statSync } from 'node:fs';
import { resolve } from 'node:path';

import { describe, expect, it } from 'vitest';

import { mapBackground } from './mapBackground';

const styles = mapBackground('var(--tint)');
const [plainWide = '', wide = ''] = styles.backgroundImage;
const [plainTall = '', tall = ''] = styles['@media (max-aspect-ratio: 3/4)'].backgroundImage;
const files = (image: string): string[] => [...image.matchAll(/url\("([^"]+)"\)/g)].map((match) => match[1] ?? '');

describe('mapBackground', () => {
  it('lays the tint over the map', () => {
    const tint = 'color-mix(in srgb, var(--tint) 85%, transparent)';

    expect(wide.startsWith(`linear-gradient(${tint}, ${tint}), image-set(`)).toBe(true);
    expect(tall.startsWith(`linear-gradient(${tint}, ${tint}), image-set(`)).toBe(true);
  });

  it('gives a browser without image-set types the same tint and the WebP file', () => {
    const tint = 'color-mix(in srgb, var(--tint) 85%, transparent)';

    expect(plainWide).toBe(`linear-gradient(${tint}, ${tint}), url("/assets/vintage-map-landscape.webp")`);
    expect(plainTall).toBe(`linear-gradient(${tint}, ${tint}), url("/assets/vintage-map-portrait.webp")`);
  });

  it('gives a tall screen its own cut, and offers AVIF before WebP', () => {
    expect(files(wide)).toEqual(['/assets/vintage-map-landscape.avif', '/assets/vintage-map-landscape.webp']);
    expect(files(tall)).toEqual(['/assets/vintage-map-portrait.avif', '/assets/vintage-map-portrait.webp']);
  });

  it('names only files that exist and weigh 150 KB or less', () => {
    for (const file of [...files(wide), ...files(tall)]) {
      const path = resolve(process.cwd(), `public${file}`);

      expect(existsSync(path), file).toBe(true);
      expect(statSync(path).size, file).toBeLessThanOrEqual(150_000);
    }
  });
});
