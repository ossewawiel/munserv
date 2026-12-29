import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'app.dart';

const Map<String, String> _fontLicenceAssets = {
  'Overpass': 'assets/fonts/OFL-Overpass.txt',
  'Atkinson Hyperlegible Next': 'assets/fonts/OFL-AtkinsonHyperlegibleNext.txt',
};

/// Puts the licences of the bundled typefaces on the licence page.
void registerFontLicenses() {
  LicenseRegistry.addLicense(() async* {
    for (final MapEntry(key: name, value: asset)
        in _fontLicenceAssets.entries) {
      yield LicenseEntryWithLineBreaks([
        name,
      ], await rootBundle.loadString(asset));
    }
  });
}

void main() {
  WidgetsFlutterBinding.ensureInitialized();
  registerFontLicenses();

  runApp(const ProviderScope(child: MunServApp()));
}
