import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

import 'package:munserv_mobile/features/issues/domain/state_history.dart';
import 'package:munserv_mobile/features/issues/presentation/pages/issue_detail_page.dart';
import 'package:munserv_mobile/features/issues/providers/issue_providers.dart';
import 'package:munserv_mobile/l10n/app_localizations.dart';
import 'package:munserv_mobile/shared/models/geo_point.dart';

import '../../../../support/server_time.dart';

void main() {
  testWidgets('shows the history without entries in the time of the phone', (
    tester,
  ) async {
    final createdAt = ServerTime('2026-12-01T22:30:00Z');
    final issue = IssueDetail(
      id: 'issue-1',
      type: 'pothole',
      state: 'reported',
      location: const GeoPoint(latitude: -26.1234, longitude: 28.0567),
      heat: 10,
      photoUrls: const [],
      sectorId: 'sector-1',
      reportCount: 1,
      createdAt: createdAt,
      updatedAt: createdAt,
    );

    await tester.pumpWidget(
      ProviderScope(
        overrides: [
          issueDetailProvider('issue-1').overrideWith((ref) async => issue),
        ],
        child: const MaterialApp(
          localizationsDelegates: S.localizationsDelegates,
          supportedLocales: S.supportedLocales,
          home: IssueDetailPage(issueId: 'issue-1'),
        ),
      ),
    );
    await tester.pump();
    await tester.pump();

    expect(find.text('2/12/2026 00:30'), findsOneWidget);
  });
}
