import 'dart:async';
import 'dart:io';
import 'dart:ui';

import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/misc.dart' show Override;
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:munserv_mobile/features/auth/providers/auth_providers.dart';
import 'package:munserv_mobile/features/messages/providers/messages_providers.dart';
import 'package:munserv_mobile/shared/widgets/error_display.dart';
import 'package:munserv_mobile/shell/app_shell.dart';
import 'package:network_image_mock/network_image_mock.dart';

import '../fixtures.dart';
import '../golden_test_helper.dart';

const double _statusBarHeight = 47;
const double _homeIndicatorHeight = 34;

class _UnreadCount extends UnreadCountNotifier {
  @override
  Future<int> build() async => Fixtures.unreadMessages;
}

/// Pumps one whole [page] as the app shows it on a phone: with a router that
/// knows only this page, the safe area of the phone and a signed-in member.
///
/// Set [tab] for a page that the app shows inside the tabs. A long page gets a
/// taller surface through [height], so that the golden shows all of it. Set
/// [pushed] for a page that the app opens on top of another one, so that it
/// shows the back arrow.
Future<void> pumpPage(
  WidgetTester tester,
  Widget page, {
  bool dark = false,
  List<Override> overrides = const [],
  double height = 844,
  NavDestination? tab,
  bool pushed = false,
}) async {
  const padding = FakeViewPadding(
    top: _statusBarHeight,
    bottom: _homeIndicatorHeight,
  );
  tester.view.padding = padding;
  tester.view.viewPadding = padding;
  addTearDown(tester.view.resetPadding);
  addTearDown(tester.view.resetViewPadding);

  final router = GoRouter(
    initialLocation: tab?.path ?? (pushed ? '/page' : '/'),
    routes: [
      if (pushed)
        GoRoute(
          path: '/',
          builder: (context, state) => const SizedBox.shrink(),
          routes: [GoRoute(path: 'page', builder: (context, state) => page)],
        )
      else if (tab == null)
        GoRoute(path: '/', builder: (context, state) => page)
      else
        StatefulShellRoute.indexedStack(
          builder: (context, state, shell) => AppShell(navigationShell: shell),
          branches: [
            for (final destination in NavDestination.values)
              StatefulShellBranch(
                routes: [
                  GoRoute(
                    path: destination.path,
                    builder: (context, state) =>
                        destination == tab ? page : const SizedBox.shrink(),
                  ),
                ],
              ),
          ],
        ),
    ],
  );
  addTearDown(router.dispose);

  await pumpGolden(
    tester,
    Router<Object>.withConfig(config: router),
    dark: dark,
    size: Size(kGoldenPhoneSize.width, height),
    overrides: [
      authProvider.overrideWithBuild((ref, notifier) => Fixtures.signedIn),
      unreadCountProvider.overrideWith(_UnreadCount.new),
      ...overrides,
    ],
  );
}

/// Compares the whole screen with `goldens/page_<name>_<theme>.png`, after it
/// has made sure that the page neither loads nor shows an error.
Future<void> expectPage(String name, {required bool dark}) async {
  expect(find.byType(CircularProgressIndicator), findsNothing);
  expect(find.byType(ErrorDisplay), findsNothing);
  await expectLater(
    find.byType(MaterialApp),
    matchesGoldenFile('../goldens/page_${name}_${dark ? 'dark' : 'light'}.png'),
  );
}

/// A widget test that never reaches the network. Every photo of the fixtures
/// shows the same file.
void testPage(String description, WidgetTesterCallback body) {
  testWidgets(description, (tester) async {
    await _cachePhotos(tester);
    _holdTileCache(tester);
    await mockNetworkImagesFor(() => body(tester));
  });
}

/// A map asks for a folder to keep its tiles in, which a test does not have.
/// No answer comes, so the map draws its pin and no tiles.
void _holdTileCache(WidgetTester tester) {
  const channel = MethodChannel('plugins.flutter.io/path_provider');
  final messenger = tester.binding.defaultBinaryMessenger;
  messenger.setMockMethodCallHandler(
    channel,
    (call) => Completer<Object?>().future,
  );
  addTearDown(() => messenger.setMockMethodCallHandler(channel, null));
}

/// The path that the camera of the phone answers with.
String get photoPath => File(Fixtures.photoFile).absolute.path;

/// The mock of the network answers with a transparent picture, and a page that
/// reads a file during a test would wait for it forever. So the photos go into
/// the picture cache before a page asks for them.
Future<void> _cachePhotos(WidgetTester tester) => tester.runAsync(() async {
  final codec = await instantiateImageCodec(File(photoPath).readAsBytesSync());
  final frame = await codec.getNextFrame();
  final pictures = <Object>[
    FileImage(File(photoPath)),
    for (final url in Fixtures.photoUrls) NetworkImage(url),
  ];
  for (final picture in pictures) {
    imageCache.putIfAbsent(
      picture,
      () => OneFrameImageStreamCompleter(
        SynchronousFuture(ImageInfo(image: frame.image.clone())),
      ),
    );
  }
  frame.image.dispose();
  codec.dispose();
});
