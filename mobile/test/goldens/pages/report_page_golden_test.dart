import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:munserv_mobile/features/issues/presentation/pages/report_issue_page.dart';

import '../fixtures.dart';
import '../golden_test_helper.dart';
import 'page_golden_helper.dart';

const _picker = MethodChannel('plugins.flutter.io/image_picker');
const _geolocator = MethodChannel('flutter.baseflow.com/geolocator');

/// The index of `LocationPermission.always` on the platform channel.
const _permissionAlways = 3;

/// Answers for the camera and the GPS of the phone: always the same picture and
/// the same place.
void _fakePhone(WidgetTester tester) {
  final messenger = tester.binding.defaultBinaryMessenger;
  messenger.setMockMethodCallHandler(_picker, (call) async => photoPath);
  messenger.setMockMethodCallHandler(
    _geolocator,
    (call) async => switch (call.method) {
      'isLocationServiceEnabled' => true,
      'checkPermission' => _permissionAlways,
      'getCurrentPosition' => <String, Object>{
        'latitude': Fixtures.location.latitude,
        'longitude': Fixtures.location.longitude,
      },
      _ => null,
    },
  );
  addTearDown(() {
    messenger.setMockMethodCallHandler(_picker, null);
    messenger.setMockMethodCallHandler(_geolocator, null);
  });
}

Future<void> _tap(WidgetTester tester, Finder finder) async {
  await tester.tap(finder);
  await tester.pumpAndSettle();
}

/// Takes a photo as a user does, and waits for the file to be read and drawn.
Future<void> _takePhoto(WidgetTester tester) async {
  await tester.tap(find.text('Take Photo'));
  // Reading the size of the file is real work, outside the fake test clock.
  await tester.runAsync(() => Future<void>.delayed(Durations.short4));
  await tester.pumpAndSettle();
}

void main() {
  setUpAll(goldenTestSetUp);

  for (final dark in [false, true]) {
    testPage('report form ${dark ? 'dark' : 'light'}', (tester) async {
      _fakePhone(tester);
      // Tall enough for the longest step, so that no step needs a scroll.
      await pumpPage(tester, const ReportIssuePage(), dark: dark, height: 1040);

      await _takePhoto(tester);
      await expectPage('report_photo', dark: dark);

      await _tap(tester, find.text('Next'));
      await _tap(tester, find.text('Pothole'));
      await expectPage('report_type', dark: dark);

      await _tap(tester, find.text('Next'));
      await expectPage('report_location', dark: dark);

      await _tap(tester, find.text('Next'));
      await expectPage('report_review', dark: dark);
    });
  }
}
