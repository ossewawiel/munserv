import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_riverpod/misc.dart' show Override;
import 'package:flutter_test/flutter_test.dart';
import 'package:munserv_mobile/l10n/app_localizations.dart';
import 'package:munserv_mobile/shared/theme/app_theme.dart';

/// Full-screen golden surface, matching a small modern phone (iPhone 13
/// mini logical resolution) so `BrandedScaffold` / `MunServAppBar` render a
/// realistic layout.
const Size kGoldenPhoneSize = Size(390, 844);

/// Golden surface sized for a single widget rather than a full screen.
const Size kGoldenWidgetSize = Size(360, 240);

/// Font strategy: `test/flutter_test_config.dart` loads the typefaces and the
/// icon font that ship with the app before any test runs, so goldens show real
/// letters and icons and turn red on a wrong font. The files come with the
/// repository, so a developer's machine and the CI runner draw the same.
///
/// Call once per test file, inside `setUpAll`.
void goldenTestSetUp() {
  debugDisableShadows = true;
}

/// Pumps [widget] inside a [ProviderScope] and a [MaterialApp] configured
/// with the app's real light/dark theme and localizations, at a fixed
/// surface size, then settles.
///
/// Use [dark] to pick [AppTheme.darkTheme] instead of [AppTheme.lightTheme].
/// Use [size] to control the golden surface; defaults to
/// [kGoldenWidgetSize]. Pass [overrides] for widgets that read providers.
///
/// Set [settle] to `false` for widgets with an indeterminate (infinite)
/// animation, such as an unbounded [CircularProgressIndicator] — a single
/// [WidgetTester.pump] is deterministic (the fake test clock does not
/// advance), whereas [WidgetTester.pumpAndSettle] would time out waiting
/// for an animation that never stops.
Future<void> pumpGolden(
  WidgetTester tester,
  Widget widget, {
  bool dark = false,
  Size size = kGoldenWidgetSize,
  List<Override> overrides = const [],
  bool settle = true,
}) async {
  tester.view.physicalSize = size;
  tester.view.devicePixelRatio = 1.0;
  addTearDown(tester.view.resetPhysicalSize);
  addTearDown(tester.view.resetDevicePixelRatio);

  await tester.pumpWidget(
    ProviderScope(
      overrides: overrides,
      child: MaterialApp(
        debugShowCheckedModeBanner: false,
        theme: dark ? AppTheme.darkTheme : AppTheme.lightTheme,
        localizationsDelegates: S.localizationsDelegates,
        supportedLocales: S.supportedLocales,
        // A Scaffold gives every widget a Material ancestor (InkWell, Card
        // splash, etc.) without changing widgets that already bring their
        // own Scaffold (e.g. BrandedScaffold nests fine).
        home: Scaffold(body: widget),
      ),
    ),
  );
  await _loadPictures(tester);
  if (settle) {
    await tester.pumpAndSettle();
  } else {
    await tester.pump();
  }
}

/// Loads every picture on the screen. The fake test clock does not wait for a
/// file to be decoded, so without this a golden can miss its picture.
Future<void> _loadPictures(WidgetTester tester) => tester.runAsync(() async {
  for (final element in find.byType(DecoratedBox).evaluate().toList()) {
    final decoration = (element.widget as DecoratedBox).decoration;
    final picture = decoration is BoxDecoration
        ? decoration.image?.image
        : null;
    if (picture != null) {
      await precacheImage(picture, element);
    }
  }
  for (final element in find.byType(Image).evaluate().toList()) {
    await precacheImage((element.widget as Image).image, element);
  }
});
