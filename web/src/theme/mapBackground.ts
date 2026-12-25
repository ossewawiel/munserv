interface MapBackgroundStyles {
  backgroundImage: string[];
  backgroundSize: string;
  backgroundPosition: string;
  backgroundAttachment: string;
  '@media (max-aspect-ratio: 3/4)': { backgroundImage: string[] };
}

/**
 * The street map behind a page, under a tint of 85%. A tall screen shows only the middle of the
 * map, so it gets a file of its own with that middle. The browser downloads one file.
 * Of the two values it takes the last one it understands: Safari 16 and Chrome 111 do not know
 * `type()` in an `image-set`, and take the first.
 */
export const mapBackground = (tint: string): MapBackgroundStyles => {
  const layer = `color-mix(in srgb, ${tint} 85%, transparent)`;
  const image = (shape: 'landscape' | 'portrait'): string[] => {
    const file = `/assets/vintage-map-${shape}`;
    const sources = `url("${file}.avif") type("image/avif"), url("${file}.webp") type("image/webp")`;
    return [`url("${file}.webp")`, `image-set(${sources})`].map((map) => `linear-gradient(${layer}, ${layer}), ${map}`);
  };

  return {
    backgroundImage: image('landscape'),
    backgroundSize: 'cover',
    backgroundPosition: 'center',
    backgroundAttachment: 'fixed',
    '@media (max-aspect-ratio: 3/4)': { backgroundImage: image('portrait') },
  };
};
