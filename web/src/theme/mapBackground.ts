const TALL_SCREEN = '@media (max-aspect-ratio: 3/4)';
const KNOWS_IMAGE_TYPES = '@supports (background-image: image-set(url("a.avif") type("image/avif")))';

interface MapPicture {
  backgroundImage: string;
  [TALL_SCREEN]: { backgroundImage: string };
}

interface MapBackgroundStyles extends MapPicture {
  backgroundSize: string;
  backgroundPosition: string;
  backgroundAttachment: string;
  [KNOWS_IMAGE_TYPES]: MapPicture;
}

/**
 * The street map behind a page, under a tint of 85%. A tall screen shows only the middle of the
 * map, so it gets a file of its own with that middle. The browser downloads one file.
 * Safari 16 and Chrome 111 cannot choose between AVIF and WebP, and get the WebP file. They need
 * the `@supports` rule: a second value of the same property does not help, because the tint is a
 * `var()`, and a browser then keeps the last value even when it cannot read it.
 */
export const mapBackground = (tint: string): MapBackgroundStyles => {
  const layer = `color-mix(in srgb, ${tint} 85%, transparent)`;
  const picture = (source: (file: string) => string): MapPicture => ({
    backgroundImage: `linear-gradient(${layer}, ${layer}), ${source('/assets/vintage-map-landscape')}`,
    [TALL_SCREEN]: {
      backgroundImage: `linear-gradient(${layer}, ${layer}), ${source('/assets/vintage-map-portrait')}`,
    },
  });

  return {
    ...picture((file) => `url("${file}.webp")`),
    backgroundSize: 'cover',
    backgroundPosition: 'center',
    backgroundAttachment: 'fixed',
    [KNOWS_IMAGE_TYPES]: picture(
      (file) => `image-set(url("${file}.avif") type("image/avif"), url("${file}.webp") type("image/webp"))`,
    ),
  };
};
