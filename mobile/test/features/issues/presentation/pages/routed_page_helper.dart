import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_riverpod/misc.dart' show Override;
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:munserv_mobile/l10n/app_localizations.dart';

const reportFormText = 'report form';
const issueMapText = 'issue map';

/// The text of the page that stands in for the detail of the issue [id].
String issuePageText(String id) => 'page of $id';

/// Pumps [page] in a router that has the real paths of the pages it can open.
/// Each of them shows a text of its own.
Future<void> pumpRoutedPage(
  WidgetTester tester,
  Widget page, {
  required List<Override> overrides,
}) async {
  final router = GoRouter(
    routes: [
      GoRoute(path: '/', builder: (context, state) => page),
      GoRoute(
        path: '/issues/:id',
        builder: (context, state) =>
            Text(issuePageText('${state.pathParameters['id']}')),
      ),
      GoRoute(
        path: '/report',
        builder: (context, state) => const Text(reportFormText),
      ),
      GoRoute(
        path: '/map',
        builder: (context, state) => const Text(issueMapText),
      ),
    ],
  );
  addTearDown(router.dispose);

  await tester.pumpWidget(
    ProviderScope(
      overrides: overrides,
      child: MaterialApp.router(
        localizationsDelegates: S.localizationsDelegates,
        supportedLocales: S.supportedLocales,
        routerConfig: router,
      ),
    ),
  );
  await tester.pumpAndSettle();
}
