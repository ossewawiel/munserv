import 'dart:convert';
import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:munserv_mobile/features/issues/presentation/pages/report_issue_page.dart';
import 'package:munserv_mobile/l10n/app_localizations.dart';

const _pickerChannel = MethodChannel('plugins.flutter.io/image_picker');

/// A 1x1 PNG, so that the thumbnails of the taken photos decode.
const _imageBase64 =
    'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk'
    '+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==';

void main() {
  late Directory folder;
  late String photoPath;
  late List<MethodCall> calls;

  setUp(() {
    folder = Directory.systemTemp.createTempSync('report_issue_page_test');
    photoPath = '${folder.path}/photo.jpg';
    File(photoPath).writeAsBytesSync(base64Decode(_imageBase64));
    calls = [];
  });

  tearDown(() => folder.deleteSync(recursive: true));

  // The app bar logo is an Image too; only the thumbnails come from a file.
  final thumbnails = find.byWidgetPredicate(
    (widget) => widget is Image && widget.image is FileImage,
  );

  Future<void> pumpPage(WidgetTester tester, {String? pickedPath}) async {
    tester.binding.defaultBinaryMessenger.setMockMethodCallHandler(
      _pickerChannel,
      (call) async {
        calls.add(call);
        return pickedPath ?? photoPath;
      },
    );
    addTearDown(
      () => tester.binding.defaultBinaryMessenger.setMockMethodCallHandler(
        _pickerChannel,
        null,
      ),
    );

    await tester.pumpWidget(
      const ProviderScope(
        child: MaterialApp(
          localizationsDelegates: S.localizationsDelegates,
          supportedLocales: S.supportedLocales,
          home: ReportIssuePage(),
        ),
      ),
    );
    await tester.pumpAndSettle();
  }

  // The page reads the real file size, so the tap needs real async time.
  Future<void> tapAndTakePhoto(WidgetTester tester, Finder finder) async {
    await tester.runAsync(() async {
      await tester.tap(finder);
      await Future<void>.delayed(const Duration(milliseconds: 100));
    });
    await tester.pumpAndSettle();
  }

  group('ReportIssuePage photo step', () {
    testWidgets('offers the camera and no gallery without a photo', (
      tester,
    ) async {
      await pumpPage(tester);

      expect(find.text('Take Photo'), findsOneWidget);
      expect(find.text('Choose from Gallery'), findsNothing);
      expect(find.byIcon(Icons.photo_library), findsNothing);
    });

    testWidgets('opens the camera at once from the add tile', (tester) async {
      await pumpPage(tester);
      await tapAndTakePhoto(tester, find.text('Take Photo'));

      await tapAndTakePhoto(tester, find.byIcon(Icons.add));

      expect(find.byType(BottomSheet), findsNothing);
      expect(calls, hasLength(2));
      final arguments = calls[1].arguments as Map<Object?, Object?>;
      expect(arguments['source'], 0);
    });

    testWidgets('hides the add tile at five photos and shows it after one is '
        'removed', (tester) async {
      await pumpPage(tester);
      await tapAndTakePhoto(tester, find.text('Take Photo'));
      for (var taken = 1; taken < 5; taken++) {
        await tapAndTakePhoto(tester, find.byIcon(Icons.add));
      }

      expect(thumbnails, findsNWidgets(5));
      expect(find.byIcon(Icons.add), findsNothing);

      // The first close icon belongs to the app bar.
      await tester.tap(find.byIcon(Icons.close).last);
      await tester.pumpAndSettle();

      expect(thumbnails, findsNWidgets(4));
      expect(find.byIcon(Icons.add), findsOneWidget);
    });

    testWidgets('shows the format message for a photo of the wrong format', (
      tester,
    ) async {
      final gifPath = '${folder.path}/photo.gif';
      File(gifPath).writeAsBytesSync(base64Decode(_imageBase64));
      await pumpPage(tester, pickedPath: gifPath);

      await tapAndTakePhoto(tester, find.text('Take Photo'));

      final context = tester.element(find.byType(ReportIssuePage));
      expect(find.text(S.of(context).unsupportedPhotoFormat), findsOneWidget);
      expect(thumbnails, findsNothing);
    });
  });
}
