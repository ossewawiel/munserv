import { type FC, type ReactNode } from 'react';
import Card from '@mui/material/Card';
import CardContent from '@mui/material/CardContent';
import Box from '@mui/material/Box';
import Typography from '@mui/material/Typography';
import Avatar from '@mui/material/Avatar';
import TrendingUpIcon from '@mui/icons-material/TrendingUp';
import TrendingDownIcon from '@mui/icons-material/TrendingDown';
import { cardHoverShadow, avatarSizes, lightScheme } from '@/theme';

type StatCardVariant = 'primary' | 'secondary' | 'success' | 'warning' | 'error' | 'info';

export interface StatCardProps {
  title: string;
  value: string | number;
  subtitle?: string;
  icon?: ReactNode;
  variant?: StatCardVariant;
  /** Use colored background instead of white card */
  colored?: boolean;
  trend?: {
    value: number;
    isPositive: boolean;
  };
}

// Fixed background colors for colored cards - same in light and dark mode
// Uses light scheme values to ensure consistency across themes
const variantBgColors: Record<StatCardVariant, string> = {
  primary: lightScheme.primary,           // #0C2721 - Forest green
  secondary: lightScheme.secondary,       // #A2391A - Terracotta
  success: '#4CAF50',                     // Green
  warning: '#E65100',                     // Dark orange
  error: '#D32F2F',                       // Red
  info: '#1976D2',                        // Blue
};

// Text on a colored card, fixed like its background. Each pair has a contrast of 4.5 or more, except
// white on info in the dark theme (4.2), which no page uses: there MUI lays a light overlay on the card.
const variantTextColors: Record<StatCardVariant, string> = {
  primary: lightScheme.onPrimary,
  secondary: lightScheme.onPrimary,
  success: lightScheme.onSurface,
  warning: lightScheme.onSurface,
  error: lightScheme.onPrimary,
  info: lightScheme.onPrimary,
};

// Light background colors for icon avatars (when card is not colored)
const variantLightBgColors: Record<StatCardVariant, string> = {
  primary: lightScheme.primaryLight,      // #E8F0ED - Light forest green
  secondary: lightScheme.secondaryLight,  // #FFEAE4 - Light terracotta
  success: '#E8F5E9',                     // Light green
  warning: '#FFF3E0',                     // Light orange
  error: '#FFEBEE',                       // Light red
  info: '#E3F2FD',                        // Light blue
};

export const StatCard: FC<StatCardProps> = ({
  title,
  value,
  subtitle,
  icon,
  variant = 'primary',
  colored = false,
  trend,
}) => {
  const isColored = colored;
  // A plain card sets no colour: its text inherits the card's text colour.
  const textColorSx = isColored ? { color: variantTextColors[variant] } : {};

  return (
    <Card
      variant={isColored ? 'elevation' : 'outlined'}
      sx={{
        border: isColored ? 'none' : '1px solid',
        borderColor: isColored ? 'transparent' : 'divider',
        // Use CSS variable for dynamic color scheme switching
        bgcolor: isColored ? variantBgColors[variant] : 'var(--munserv-palette-background-paper)',
        ':hover': {
          boxShadow: cardHoverShadow,
        },
      }}
    >
      <CardContent sx={{ p: 2.5, '&:last-child': { pb: 2.5 } }}>
        <Box sx={{ display: 'flex', alignItems: 'flex-start', justifyContent: 'space-between' }}>
          <Box>
            <Typography variant="body2" sx={{
              ...textColorSx,
              fontWeight: 500
            }}>
              {title}
            </Typography>
            <Typography
              variant="h4"
              component="p"
              sx={{
                ...textColorSx,
                fontWeight: 700,
                mt: 1
              }}>
              {value}
            </Typography>
            {subtitle && (
              <Typography variant="body2" sx={{ ...textColorSx, mt: 0.5 }}>
                {subtitle}
              </Typography>
            )}
            {trend && (
              <Box
                sx={{
                  display: 'flex',
                  alignItems: 'center',
                  mt: 1,
                  color: (() => {
                    if (isColored) return variantTextColors[variant];
                    return trend.isPositive ? 'success.main' : 'error.main';
                  })(),
                }}
              >
                {trend.isPositive ? (
                  <TrendingUpIcon sx={{ fontSize: 16, mr: 0.5 }} />
                ) : (
                  <TrendingDownIcon sx={{ fontSize: 16, mr: 0.5 }} />
                )}
                <Typography variant="body2" sx={{
                  fontWeight: 500
                }}>
                  {Math.abs(trend.value)}%
                </Typography>
              </Box>
            )}
          </Box>
          {icon && (
            <Avatar
              sx={{
                width: avatarSizes.large.width,
                height: avatarSizes.large.height,
                // Use fixed colors for consistency across light/dark modes
                bgcolor: isColored ? 'rgba(255,255,255,0.2)' : variantLightBgColors[variant],
                color: isColored ? 'common.white' : variantBgColors[variant],
                '& .MuiSvgIcon-root': {
                  fontSize: avatarSizes.large.fontSize,
                },
              }}
            >
              {icon}
            </Avatar>
          )}
        </Box>
      </CardContent>
    </Card>
  );
};
