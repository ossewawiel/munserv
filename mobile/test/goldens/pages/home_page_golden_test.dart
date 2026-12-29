import 'package:flutter_test/flutter_test.dart';
import 'package:mocktail/mocktail.dart';
import 'package:munserv_mobile/features/auth/providers/auth_providers.dart';
import 'package:munserv_mobile/features/home/presentation/pages/home_page.dart';
import 'package:munserv_mobile/features/issues/providers/issue_providers.dart';
import 'package:munserv_mobile/shared/services/biometric_service.dart';
import 'package:munserv_mobile/shell/app_shell.dart';

import '../fixtures.dart';
import '../golden_test_helper.dart';
import 'page_golden_helper.dart';

class _MockBiometric extends Mock implements BiometricService {}

void main() {
  setUpAll(goldenTestSetUp);

  final biometric = _MockBiometric();
  when(biometric.isBiometricAvailable).thenAnswer((_) async => false);

  for (final dark in [false, true]) {
    testPage('home ${dark ? 'dark' : 'light'}', (tester) async {
      await pumpPage(
        tester,
        HomePage(now: Fixtures.now),
        dark: dark,
        tab: NavDestination.home,
        height: 1180,
        overrides: [
          issuesProvider.overrideWithBuild(
            (ref, notifier) => Fixtures.issuePage,
          ),
          biometricServiceProvider.overrideWithValue(biometric),
          isBiometricLoginEnabledProvider.overrideWith((ref) async => false),
        ],
      );
      await expectPage('home', dark: dark);
    });
  }
}
