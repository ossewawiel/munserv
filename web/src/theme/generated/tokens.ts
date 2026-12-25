// GENERATED from design/tokens by design/sd.config.mjs. Do not edit; change the tokens and run `pnpm --dir design build`.

export const brand = {
  primary: '#233D36', // Forest green
  secondary: '#D9613F', // Terracotta
  tertiary: '#F1EDDA', // Warm beige
} as const;

export const schemeLight = {
  primary: '#0C2721',
  onPrimary: '#FFFFFF',
  primaryContainer: '#233D36',
  onPrimaryContainer: '#8BA89E',
  primaryLight: '#D0E0DA',
  secondaryLight: '#FFDDD4',
  tertiaryLight: '#F7F5F0',
  secondary: '#A2391A',
  onSecondary: '#FFFFFF',
  secondaryContainer: '#C35130',
  onSecondaryContainer: '#FFFBFF',
  tertiary: '#615F50',
  onTertiary: '#FFFFFF',
  tertiaryContainer: '#F1EDDA',
  onTertiaryContainer: '#6D6B5C',
  error: '#BA1A1A',
  onError: '#FFFFFF',
  errorContainer: '#FFDAD6',
  onErrorContainer: '#93000A',
  background: '#FAF9F7',
  onBackground: '#1A1C1B',
  surface: '#FAF9F7',
  onSurface: '#1A1C1B',
  surfaceVariant: '#DDE4E0',
  onSurfaceVariant: '#424846',
  outline: '#727975',
  outlineVariant: '#C1C8C4',
  shadow: '#000000',
  scrim: '#000000',
  inverseSurface: '#2F3130',
  inverseOnSurface: '#F1F1EF',
  inversePrimary: '#B0CDC3',
  surfaceDim: '#DADAD8',
  surfaceBright: '#FAF9F7',
  surfaceContainerLowest: '#FFFFFF',
  surfaceContainerLow: '#F4F3F2',
  surfaceContainer: '#EFEEEC',
  surfaceContainerHigh: '#E9E8E6',
  surfaceContainerHighest: '#E3E2E1',
} as const;

export const schemeDark = {
  primary: '#B0CDC3',
  onPrimary: '#1B352E',
  primaryContainer: '#233D36',
  onPrimaryContainer: '#8BA89E',
  primaryLight: '#1E3830',
  secondaryLight: '#3D2E2A',
  tertiaryLight: '#1A1F1D',
  secondary: '#FFB5A0',
  onSecondary: '#601400',
  secondaryContainer: '#E76C49',
  onSecondaryContainer: '#400A00',
  tertiary: '#FFFFFF',
  onTertiary: '#323124',
  tertiaryContainer: '#E7E3D0',
  onTertiaryContainer: '#676556',
  error: '#FFB4AB',
  onError: '#690005',
  errorContainer: '#93000A',
  onErrorContainer: '#FFDAD6',
  background: '#0E1816',
  onBackground: '#D5E0DC',
  surface: '#0E1816',
  onSurface: '#D5E0DC',
  surfaceVariant: '#3A4742',
  onSurfaceVariant: '#BDC9C4',
  outline: '#87938E',
  outlineVariant: '#3A4742',
  shadow: '#000000',
  scrim: '#000000',
  inverseSurface: '#D5E0DC',
  inverseOnSurface: '#2A3532',
  inversePrimary: '#49645C',
  surfaceDim: '#0E1816',
  surfaceBright: '#3A4743',
  surfaceContainerLowest: '#091210',
  surfaceContainerLow: '#141D1A',
  surfaceContainer: '#1F2926',
  surfaceContainerHigh: '#2A3633',
  surfaceContainerHighest: '#354240',
} as const;

export const semanticIssueState = {
  reported: '#FF9800',
  confirmed: '#2196F3',
  in_progress: '#9C27B0',
  fixed: '#4CAF50',
  rejected: '#9E9E9E',
  reopened: '#F44336',
  closed: '#607D8B',
} as const;

export const semanticIssueType = {
  pothole: '#795548',
  water_leak: '#2196F3',
  sewage_leak: '#4CAF50',
  traffic_light: '#F44336',
  street_light: '#FFC107',
  illegal_dumping: '#9C27B0',
  other: '#9E9E9E',
} as const;

export const semanticHeat = {
  minimal: '#9E9E9E',
  low: '#4CAF50',
  medium: '#FF9800',
  high: '#F44336',
  critical: '#9C27B0',
  mutedLow: '#7CB081',
  mutedMedium: '#CCAA66',
  mutedHigh: '#CC7A73',
  mutedCritical: '#A07BA8',
} as const;

export const semanticStatus = {
  success: '#4CAF50',
  successLight: '#E8F5E9',
  warning: '#FF9800',
  warningLight: '#FFF3E0',
  error: '#D32F2F',
  errorLight: '#FFEBEE',
  info: '#2196F3',
  infoLight: '#E3F2FD',
} as const;

export const semanticText = {
  primary: '#2D4A47',
  secondary: '#4A6360',
  muted: '#6B7B78',
  onDark: '#FFFFFF',
  onLight: '#2D4A47',
} as const;

export const semanticSurface = {
  background: '#FFFFFF',
  white: '#FFFFFF',
  cream: '#F3EDDA',
  beige: '#F3EDDA',
  backgroundDark: '#1A1A1A',
  surfaceDark: '#2D2D2D',
} as const;

export const spacing = {
  xs: 4,
  sm: 8,
  md: 16,
  lg: 24,
  xl: 32,
  xxl: 48,
} as const;

export const radius = {
  sm: 4,
  md: 8,
  lg: 12,
  xl: 16,
  full: 999,
} as const;

export const iconSize = {
  xs: 12,
  sm: 16,
  md: 24,
  lg: 32,
  xl: 48,
  xxl: 64,
  display: 80,
} as const;

export const thumbnailSize = {
  sm: 48,
  md: 64,
  lg: 100,
  xl: 120,
} as const;

export const layout = {
  gridSpacing: 3, // MUI spacing units, not px
  drawerWidth: 260,
  drawerWidthMini: 72,
  headerHeight: 88,
} as const;

