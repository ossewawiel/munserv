import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:munserv_mobile/main.dart';
import 'package:munserv_mobile/shared/theme/typography.dart';

double _width(String family) {
  final painter = TextPainter(
    text: TextSpan(
      text: 'Report an issue',
      style: TextStyle(fontFamily: family, fontSize: 30),
    ),
    textDirection: TextDirection.ltr,
  )..layout();
  final width = painter.width;
  painter.dispose();
  return width;
}

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  for (final family in [AppTypography.titleFamily, AppTypography.bodyFamily]) {
    test('$family is loaded for the tests', () {
      expect(_width(family), isNot(_width('NoSuchFamily')));
    });
  }

  test('the licence page has an entry for each typeface', () async {
    registerFontLicenses();

    final entries = await LicenseRegistry.licenses.toList();

    for (final name in ['Overpass', 'Atkinson Hyperlegible Next']) {
      final entry = entries.singleWhere((e) => e.packages.contains(name));
      final text = entry.paragraphs.map((p) => p.text).join(' ');
      expect(text, contains('SIL OPEN FONT LICENSE'));
    }
  });
}
