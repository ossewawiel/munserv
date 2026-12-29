import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:munserv_mobile/features/issues/presentation/pages/pages.dart';
import 'package:munserv_mobile/features/issues/presentation/widgets/widgets.dart';
import 'package:munserv_mobile/features/issues/providers/issue_providers.dart';

import '../../../../goldens/fixtures.dart';
import 'routed_page_helper.dart';

void main() {
  Future<void> pumpIssueList(WidgetTester tester) => pumpRoutedPage(
    tester,
    IssueListPage(now: Fixtures.now),
    overrides: [
      issuesProvider.overrideWithBuild((ref, notifier) => Fixtures.issuePage),
    ],
  );

  testWidgets('Report opens the report form', (tester) async {
    await pumpIssueList(tester);

    await tester.tap(find.byType(FloatingActionButton));
    await tester.pumpAndSettle();

    expect(find.text(reportFormText), findsOneWidget);
  });

  testWidgets('the map button opens the map of issues', (tester) async {
    await pumpIssueList(tester);

    await tester.tap(find.byTooltip('Map View'));
    await tester.pumpAndSettle();

    expect(find.text(issueMapText), findsOneWidget);
  });

  testWidgets('a tap on an issue opens the page of that issue', (tester) async {
    await pumpIssueList(tester);

    await tester.tap(find.byType(IssueCard).first);
    await tester.pumpAndSettle();

    final id = Fixtures.issuePage.items.first.id;
    expect(find.text(issuePageText(id)), findsOneWidget);
  });
}
