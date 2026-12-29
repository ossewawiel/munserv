import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:munserv_mobile/features/issues/presentation/pages/pages.dart';
import 'package:munserv_mobile/features/issues/providers/issue_providers.dart';

import '../../../../goldens/pages/page_golden_helper.dart';
import 'routed_page_helper.dart';

void main() {
  testPage('the camera button opens the report form', (tester) async {
    await pumpRoutedPage(
      tester,
      const IssueMapPage(),
      overrides: [allIssuesListProvider.overrideWith((ref) async => [])],
    );

    await tester.tap(
      find.widgetWithIcon(FloatingActionButton, Icons.add_a_photo),
    );
    await tester.pumpAndSettle();

    expect(find.text(reportFormText), findsOneWidget);
  });
}
