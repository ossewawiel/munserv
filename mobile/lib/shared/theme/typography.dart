import 'package:flutter/material.dart';

import 'generated/tokens.dart';
import 'colors.dart';

/// Typography of the app, after `design/direction.md`: Overpass for titles,
/// Atkinson Hyperlegible Next for everything else. Both ship with the app.
class AppTypography {
  AppTypography._();

  static const String titleFamily = 'Overpass';
  static const String bodyFamily = 'AtkinsonHyperlegibleNext';

  static const double _titleLineHeight = 1.1;
  static const double _textLineHeight = 1.4;

  /// Build a complete TextTheme.
  static TextTheme buildTextTheme({Brightness brightness = Brightness.light}) {
    final baseColor = brightness == Brightness.light
        ? TextColors.primary
        : Colors.white;
    final secondaryColor = brightness == Brightness.light
        ? TextColors.secondary
        : Colors.white70;

    final pageTitle = TextStyle(
      fontFamily: titleFamily,
      fontSize: 30,
      fontWeight: FontWeight.w800,
      height: _titleLineHeight,
      letterSpacing: 0,
      color: baseColor,
    );
    final rowName = TextStyle(
      fontFamily: bodyFamily,
      fontSize: 16,
      fontWeight: FontWeight.w700,
      letterSpacing: 0,
      color: baseColor,
    );
    final text = TextStyle(
      fontFamily: bodyFamily,
      fontSize: 16,
      fontWeight: FontWeight.w400,
      height: _textLineHeight,
      letterSpacing: 0,
      color: baseColor,
    );

    return TextTheme(
      displayLarge: pageTitle,
      displayMedium: pageTitle,
      displaySmall: pageTitle,
      headlineLarge: pageTitle,
      headlineMedium: pageTitle,
      headlineSmall: pageTitle,
      titleLarge: pageTitle.copyWith(fontSize: 19),
      titleMedium: rowName,
      titleSmall: rowName,
      bodyLarge: text,
      bodyMedium: text,
      bodySmall: text.copyWith(fontSize: 14, color: secondaryColor),
      labelLarge: rowName,
      labelMedium: rowName.copyWith(fontSize: 14, fontWeight: FontWeight.w600),
      // The labels of the tabs only: the one size under 14.
      labelSmall: rowName.copyWith(
        fontSize: 13,
        fontWeight: FontWeight.w600,
        color: secondaryColor,
      ),
    );
  }
}

/// Common spacing values for consistent layout
class Spacing {
  static const double xs = TokensSpacing.xs;
  static const double sm = TokensSpacing.sm;
  static const double md = TokensSpacing.md;
  static const double lg = TokensSpacing.lg;
  static const double xl = TokensSpacing.xl;
  static const double xxl = TokensSpacing.xxl;
}

/// Common border radius values
class Radii {
  static const double sm = TokensRadius.sm;
  static const double md = TokensRadius.md;
  static const double lg = TokensRadius.lg;
  static const double xl = TokensRadius.xl;
  static const double full = TokensRadius.full;

  static BorderRadius get smRadius => BorderRadius.circular(sm);
  static BorderRadius get mdRadius => BorderRadius.circular(md);
  static BorderRadius get lgRadius => BorderRadius.circular(lg);
  static BorderRadius get xlRadius => BorderRadius.circular(xl);
}

/// Standard icon sizes following M3 specifications.
abstract class IconSizes {
  /// Extra small icons (12dp) - Inline indicators
  static const double xs = TokensIconSize.xs;

  /// Small icons (16dp) - Dense UI elements
  static const double sm = TokensIconSize.sm;

  /// Medium icons (24dp) - Default Material icon size
  static const double md = TokensIconSize.md;

  /// Large icons (32dp) - Prominent actions
  static const double lg = TokensIconSize.lg;

  /// Extra large icons (48dp) - Feature icons, map markers
  static const double xl = TokensIconSize.xl;

  /// Double extra large icons (64dp) - Card leading icons
  static const double xxl = TokensIconSize.xxl;

  /// Display icons (80dp) - Empty state illustrations
  static const double display = TokensIconSize.display;
}

/// Standard thumbnail/image sizes.
abstract class ThumbnailSizes {
  /// Small thumbnails (48dp) - Compact avatars
  static const double sm = TokensThumbnailSize.sm;

  /// Medium thumbnails (64dp) - Card thumbnails, standard avatars
  static const double md = TokensThumbnailSize.md;

  /// Large thumbnails (100dp) - Photo picker tiles
  static const double lg = TokensThumbnailSize.lg;

  /// Extra large thumbnails (120dp) - Preview images
  static const double xl = TokensThumbnailSize.xl;
}
