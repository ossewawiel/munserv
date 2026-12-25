interface MapBackgroundStyles {
  backgroundImage: string;
  backgroundSize: string;
  backgroundPosition: string;
  backgroundAttachment: string;
  '@media (max-aspect-ratio: 3/4)': { backgroundImage: string };
}

/**
 * The street map behind a page, under a tint of 85%. A tall screen shows only the middle of the
 * map, so it gets a file of its own with that middle. The browser downloads one file.
 */
export const mapBackground = (tint: string): MapBackgroundStyles => {
  const layer = `color-mix(in srgb, ${tint} 85%, transparent)`;
  const image = (shape: 'landscape' | 'portrait'): string =>
    `linear-gradient(${layer}, ${layer}), image-set(` +
    `url("/assets/vintage-map-${shape}.avif") type("image/avif"), ` +
    `url("/assets/vintage-map-${shape}.webp") type("image/webp"))`;

  return {
    backgroundImage: image('landscape'),
    backgroundSize: 'cover',
    backgroundPosition: 'center',
    backgroundAttachment: 'fixed',
    '@media (max-aspect-ratio: 3/4)': { backgroundImage: image('portrait') },
  };
};
