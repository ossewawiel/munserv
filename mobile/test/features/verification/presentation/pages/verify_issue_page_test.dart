import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';

import 'package:munserv_mobile/features/issues/providers/issue_providers.dart';
import 'package:munserv_mobile/features/verification/presentation/pages/verify_issue_page.dart';
import 'package:munserv_mobile/features/verification/providers/verification_providers.dart';
import 'package:munserv_mobile/l10n/app_localizations.dart';
import 'package:munserv_mobile/shared/models/verification.dart';

import '../../verification_fixtures.dart';

/// The wire pair that each choice of the dialog sends.
const _choices = {
  'existence': {
    'I am busy right now': ('cannot_verify', 'busy'),
    'I am away from the area': ('cannot_verify', 'away'),
    'Cannot find the issue': ('not_found', 'cannot_find'),
    'Location seems incorrect': ('cannot_verify', 'wrong_location'),
    'This is not actually an issue': ('not_found', 'not_an_issue'),
  },
  'fix': {
    'Not Fixed': ('not_fixed', null),
    'I am busy right now': ('cannot_verify', 'busy'),
    'I am away from the area': ('cannot_verify', 'away'),
    'Cannot find the issue': ('cannot_verify', 'cannot_find'),
    'Location seems incorrect': ('cannot_verify', 'wrong_location'),
    'This is not actually an issue': ('cannot_verify', 'not_an_issue'),
  },
};

const _yesLabels = {
  'existence': 'Confirm Issue Exists',
  'fix': 'Confirm Fix is Complete',
};
const _noLabels = {'existence': 'Cannot Verify', 'fix': 'Not Fixed'};

void main() {
  late MockVerificationRepository repository;

  setUp(() {
    repository = MockVerificationRepository();
    stubSubmit(repository);
  });

  Future<void> openPage(WidgetTester tester, String type) async {
    tester.view.physicalSize = const Size(800, 1600);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    final router = GoRouter(
      initialLocation: '/verify',
      routes: [
        GoRoute(
          path: '/',
          builder: (_, _) => const Scaffold(),
          routes: [
            GoRoute(
              path: 'verify',
              builder: (_, _) =>
                  VerifyIssuePage(issueId: 'issue-1', verificationType: type),
            ),
          ],
        ),
      ],
    );
    await tester.pumpWidget(
      ProviderScope(
        overrides: [
          verificationRepositoryProvider.overrideWithValue(repository),
          issueDetailProvider(
            'issue-1',
          ).overrideWith((ref) async => issueDetailFixture()),
        ],
        child: MaterialApp.router(
          routerConfig: router,
          localizationsDelegates: S.localizationsDelegates,
          supportedLocales: S.supportedLocales,
        ),
      ),
    );
    await tester.pumpAndSettle();
  }

  Future<void> tap(WidgetTester tester, Finder finder) async {
    await tester.tap(finder);
    await tester.pumpAndSettle();
  }

  Finder choice(String label) =>
      find.widgetWithText(RadioListTile<VerificationAnswer>, label);

  // The button, not the choice or the title that carry the same text.
  Finder noButton(String type) =>
      find.widgetWithText(OutlinedButton, _noLabels[type]!);

  for (final type in _choices.keys) {
    group('a check of the type $type', () {
      setUp(
        () => stubPending(repository, [pendingCheck('v-1', 'issue-1', type)]),
      );

      testWidgets('sends yes on the first tap', (tester) async {
        await openPage(tester, type);

        await tap(tester, find.text(_yesLabels[type]!));

        verifySubmit(repository, verificationId: 'v-1', result: 'confirmed');
        expect(find.text('Verification submitted'), findsOneWidget);
      });

      testWidgets('lists the choices under the label of the button', (
        tester,
      ) async {
        await openPage(tester, type);

        await tap(tester, noButton(type));

        final dialog = tester.widget<AlertDialog>(find.byType(AlertDialog));
        expect((dialog.title! as Text).data, _noLabels[type]);
        final titles = tester
            .widgetList<RadioListTile<VerificationAnswer>>(
              find.byType(RadioListTile<VerificationAnswer>),
            )
            .map((tile) => (tile.title! as Text).data);
        expect(titles, _choices[type]!.keys);
      });

      for (final MapEntry(key: label, value: pair) in _choices[type]!.entries) {
        testWidgets('sends the pair of "$label"', (tester) async {
          await openPage(tester, type);

          await tap(tester, noButton(type));
          await tap(tester, choice(label));
          await tap(tester, find.text('Submit'));

          verifySubmit(
            repository,
            verificationId: 'v-1',
            result: pair.$1,
            reason: pair.$2,
          );
        });
      }

      testWidgets('sends no reason on yes after a cancelled choice', (
        tester,
      ) async {
        await openPage(tester, type);

        await tap(tester, noButton(type));
        await tap(tester, choice('Cannot find the issue'));
        await tap(tester, find.text('Cancel'));
        await tap(tester, find.text(_yesLabels[type]!));

        verifySubmit(repository, verificationId: 'v-1', result: 'confirmed');
      });

      testWidgets('says that the check is not found and sends nothing', (
        tester,
      ) async {
        stubPending(repository, []);
        await openPage(tester, type);

        await tap(tester, find.text(_yesLabels[type]!));

        expect(find.text('Verification request not found'), findsOneWidget);
        verifyNothingSent(repository);
      });
    });
  }
}
