import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:munserv_mobile/shared/theme/app_theme.dart';
import 'package:munserv_mobile/shared/theme/typography.dart';

void main() {
  const title = 'Overpass';
  const body = 'AtkinsonHyperlegibleNext';

  for (final brightness in Brightness.values) {
    group('type scale, ${brightness.name}', () {
      final theme = AppTypography.buildTextTheme(brightness: brightness);
      final expected = <String, (TextStyle?, String, double, FontWeight)>{
        'displayLarge': (theme.displayLarge, title, 30, FontWeight.w800),
        'displayMedium': (theme.displayMedium, title, 30, FontWeight.w800),
        'displaySmall': (theme.displaySmall, title, 30, FontWeight.w800),
        'headlineLarge': (theme.headlineLarge, title, 30, FontWeight.w800),
        'headlineMedium': (theme.headlineMedium, title, 30, FontWeight.w800),
        'headlineSmall': (theme.headlineSmall, title, 30, FontWeight.w800),
        'titleLarge': (theme.titleLarge, title, 19, FontWeight.w800),
        'titleMedium': (theme.titleMedium, body, 16, FontWeight.w700),
        'titleSmall': (theme.titleSmall, body, 16, FontWeight.w700),
        'bodyLarge': (theme.bodyLarge, body, 16, FontWeight.w400),
        'bodyMedium': (theme.bodyMedium, body, 16, FontWeight.w400),
        'bodySmall': (theme.bodySmall, body, 14, FontWeight.w400),
        'labelLarge': (theme.labelLarge, body, 16, FontWeight.w700),
        'labelMedium': (theme.labelMedium, body, 14, FontWeight.w600),
        'labelSmall': (theme.labelSmall, body, 13, FontWeight.w600),
      };

      for (final MapEntry(key: name, value: (style, family, size, weight))
          in expected.entries) {
        test('$name has its family, size and weight', () {
          expect(style?.fontFamily, family);
          expect(style?.fontSize, size);
          expect(style?.fontWeight, weight);
          expect(style?.letterSpacing, 0);
        });
      }

      test('nothing is under 14 except labelSmall', () {
        for (final MapEntry(key: name, value: (style, _, _, _))
            in expected.entries) {
          if (name != 'labelSmall') {
            expect(style?.fontSize, greaterThanOrEqualTo(14), reason: name);
          }
        }
      });
    });
  }

  test('a floating field label shows at 14 or more', () {
    final style = AppTheme.lightTheme.inputDecorationTheme.floatingLabelStyle;

    // Flutter draws a floating label at 0.75 of its size.
    expect((style?.fontSize ?? 0) * 0.75, greaterThanOrEqualTo(14));
  });

  test('the labels of the tabs are labelSmall', () {
    final labels = AppTheme.lightTheme.navigationBarTheme.labelTextStyle;

    expect(labels?.resolve({})?.fontSize, 13);
    expect(labels?.resolve({WidgetState.selected})?.fontSize, 13);
  });
}
