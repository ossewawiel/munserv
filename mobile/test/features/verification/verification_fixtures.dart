import 'package:mocktail/mocktail.dart';

import 'package:munserv_mobile/features/issues/domain/domain.dart';
import 'package:munserv_mobile/features/verification/data/verification_repository.dart';
import 'package:munserv_mobile/shared/models/geo_point.dart';
import 'package:munserv_mobile/shared/models/verification.dart';
import 'package:munserv_mobile/shared/utils/result.dart';

class MockVerificationRepository extends Mock
    implements VerificationRepository {}

const emptyPage = PaginatedIssueSummaries(
  items: [],
  pagination: Pagination(page: 1, limit: 20, totalItems: 0, totalPages: 0),
);

PendingVerification pendingCheck(String id, String issueId, String type) =>
    PendingVerification(
      verificationId: id,
      issueId: issueId,
      issueType: 'pothole',
      verificationType: type,
      latitude: -26.13,
      longitude: 27.98,
      requestedAt: DateTime.utc(2026, 12, 26),
    );

IssueDetail issueDetailFixture() => IssueDetail(
  id: 'issue-1',
  type: 'pothole',
  state: 'reported',
  location: const GeoPoint(latitude: -26.13, longitude: 27.98),
  heat: 10,
  photoUrls: const [],
  sectorId: 'sector-1',
  reportCount: 1,
  createdAt: DateTime.utc(2026, 12, 26),
  updatedAt: DateTime.utc(2026, 12, 26),
);

void stubPending(
  MockVerificationRepository repository,
  List<PendingVerification> items,
) {
  when(
    () => repository.getPendingVerifications(),
  ).thenAnswer((_) async => Result.success(items));
}

void stubSubmit(MockVerificationRepository repository) {
  when(
    () => repository.submitVerification(
      issueId: any(named: 'issueId'),
      verificationId: any(named: 'verificationId'),
      result: any(named: 'result'),
      reason: any(named: 'reason'),
      note: any(named: 'note'),
      photo: any(named: 'photo'),
    ),
  ).thenAnswer(
    (_) async => Result.success(
      IssueVerification(
        id: 'v-1',
        issueId: 'issue-1',
        verificationType: 'existence',
        requestedAt: DateTime.utc(2026, 12, 26),
        status: 'completed',
      ),
    ),
  );
}

void verifySubmit(
  MockVerificationRepository repository, {
  required String verificationId,
  required String result,
  String? reason,
}) {
  verify(
    () => repository.submitVerification(
      issueId: 'issue-1',
      verificationId: verificationId,
      result: result,
      reason: reason,
      note: null,
      photo: null,
    ),
  ).called(1);
}

void verifyNothingSent(MockVerificationRepository repository) {
  verifyNever(
    () => repository.submitVerification(
      issueId: any(named: 'issueId'),
      verificationId: any(named: 'verificationId'),
      result: any(named: 'result'),
      reason: any(named: 'reason'),
      note: any(named: 'note'),
      photo: any(named: 'photo'),
    ),
  );
}
