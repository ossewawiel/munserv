import 'package:flutter_test/flutter_test.dart';
import 'package:munserv_mobile/features/issues/presentation/pages/pages.dart';
import 'package:munserv_mobile/features/issues/providers/issue_providers.dart';
import 'package:munserv_mobile/shell/app_shell.dart';

import '../fixtures.dart';
import '../golden_test_helper.dart';
import 'page_golden_helper.dart';

void main() {
  setUpAll(goldenTestSetUp);

  for (final dark in [false, true]) {
    final theme = dark ? 'dark' : 'light';

    testPage('issues $theme', (tester) async {
      await pumpPage(
        tester,
        IssueListPage(now: Fixtures.now),
        dark: dark,
        tab: NavDestination.issues,
        height: 1100,
        overrides: [
          issuesProvider.overrideWithBuild(
            (ref, notifier) => Fixtures.issuePage,
          ),
        ],
      );
      await expectPage('issues', dark: dark);
    });

    testPage('my reports $theme', (tester) async {
      await pumpPage(
        tester,
        MyReportsPage(now: Fixtures.now),
        dark: dark,
        height: 960,
        pushed: true,
        overrides: [
          myIssuesProvider().overrideWith((ref) async => Fixtures.issuePage),
        ],
      );
      await expectPage('my_reports', dark: dark);
    });

    testPage('issue detail $theme', (tester) async {
      const id = 'issue-1';
      await pumpPage(
        tester,
        const IssueDetailPage(issueId: id),
        dark: dark,
        height: 1200,
        pushed: true,
        overrides: [
          issueDetailProvider(
            id,
          ).overrideWith((ref) async => Fixtures.issueDetail),
        ],
      );
      await expectPage('issue_detail', dark: dark);
    });
  }
}
