import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:munserv_mobile/features/issues/domain/domain.dart';
import 'package:munserv_mobile/features/issues/presentation/pages/pages.dart';
import 'package:munserv_mobile/features/issues/providers/issue_providers.dart';

import '../../../../goldens/fixtures.dart';
import 'routed_page_helper.dart';

void main() {
  Future<void> pumpMyReports(
    WidgetTester tester,
    PaginatedIssueSummaries reports,
  ) => pumpRoutedPage(
    tester,
    MyReportsPage(now: Fixtures.now),
    overrides: [myIssuesProvider().overrideWith((ref) async => reports)],
  );

  testWidgets('Report opens the report form', (tester) async {
    await pumpMyReports(tester, Fixtures.issuePage);

    await tester.tap(find.byType(FloatingActionButton));
    await tester.pumpAndSettle();

    expect(find.text(reportFormText), findsOneWidget);
  });

  testWidgets('the button of the empty state opens the report form', (
    tester,
  ) async {
    await pumpMyReports(tester, Fixtures.issuePage.copyWith(items: const []));

    await tester.tap(find.text('Report Issue'));
    await tester.pumpAndSettle();

    expect(find.text(reportFormText), findsOneWidget);
  });
}
