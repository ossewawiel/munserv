import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:mocktail/mocktail.dart';
import 'package:munserv_mobile/features/auth/presentation/pages/pages.dart';
import 'package:munserv_mobile/features/auth/data/secure_storage.dart';
import 'package:munserv_mobile/features/auth/providers/auth_providers.dart';
import 'package:munserv_mobile/features/auth/providers/demo_accounts_provider.dart';

import '../golden_test_helper.dart';
import 'page_golden_helper.dart';

class _MockStorage extends Mock implements SecureStorageService {}

const _email = 'thandiwe@example.com';

void main() {
  setUpAll(goldenTestSetUp);

  final storage = _MockStorage();
  when(storage.getEmail).thenAnswer((_) async => _email);

  final pages = <String, Widget>{
    'email_login': const EmailLoginPage(),
    'pin_login': const PinLoginPage(),
    'change_password': const ChangePasswordPage(),
    'pin_setup': const PinSetupEmailPage(),
  };

  for (final MapEntry(key: name, value: page) in pages.entries) {
    for (final dark in [false, true]) {
      testPage('$name ${dark ? 'dark' : 'light'}', (tester) async {
        await pumpPage(
          tester,
          page,
          dark: dark,
          overrides: [
            secureStorageProvider.overrideWithValue(storage),
            storedEmailProvider.overrideWith((ref) async => _email),
            isBiometricLoginEnabledProvider.overrideWith((ref) async => false),
            demoAccountsProvider.overrideWithValue(const []),
          ],
        );
        await expectPage(name, dark: dark);
      });
    }
  }
}
