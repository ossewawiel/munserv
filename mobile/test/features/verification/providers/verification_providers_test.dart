import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:mocktail/mocktail.dart' hide VerificationResult;

import 'package:munserv_mobile/features/issues/data/issue_repository.dart';
import 'package:munserv_mobile/features/issues/domain/domain.dart';
import 'package:munserv_mobile/features/issues/providers/issue_providers.dart';
import 'package:munserv_mobile/features/verification/providers/verification_providers.dart';
import 'package:munserv_mobile/shared/models/verification.dart';
import 'package:munserv_mobile/shared/utils/app_error.dart';
import 'package:munserv_mobile/shared/utils/result.dart';

import '../verification_fixtures.dart';

class _MockIssueRepository extends Mock implements IssueRepository {}

class _CountingIssues extends IssuesNotifier {
  static int builds = 0;

  @override
  Future<PaginatedIssueSummaries> build() async {
    builds++;
    return emptyPage;
  }
}

void main() {
  late MockVerificationRepository repository;
  late _MockIssueRepository issueRepository;
  late ProviderContainer container;

  setUp(() {
    repository = MockVerificationRepository();
    issueRepository = _MockIssueRepository();
    _CountingIssues.builds = 0;
    stubSubmit(repository);
    container = ProviderContainer(
      overrides: [
        verificationRepositoryProvider.overrideWithValue(repository),
        issueRepositoryProvider.overrideWithValue(issueRepository),
        issuesProvider.overrideWith(_CountingIssues.new),
      ],
    );
  });

  tearDown(() => container.dispose());

  Future<VerificationSubmitState> submit(
    VerificationAnswer answer, {
    VerificationType type = VerificationType.existence,
  }) async {
    await container
        .read(verificationSubmitProvider.notifier)
        .submit(issueId: 'issue-1', type: type, answer: answer);
    return container.read(verificationSubmitProvider);
  }

  test('answers the check of this issue and this type', () async {
    stubPending(repository, [
      pendingCheck('other-issue', 'issue-2', 'fix'),
      pendingCheck('other-type', 'issue-1', 'existence'),
      pendingCheck('wanted', 'issue-1', 'fix'),
    ]);

    final state = await submit(
      VerificationAnswer.confirmed,
      type: VerificationType.fix,
    );

    expect(state, isA<VerificationSubmitStateSuccess>());
    verifySubmit(repository, verificationId: 'wanted', result: 'confirmed');
  });

  test('sends nothing without a matching check', () async {
    stubPending(repository, [
      pendingCheck('other-issue', 'issue-2', 'existence'),
      pendingCheck('other-type', 'issue-1', 'fix'),
    ]);

    final state = await submit(VerificationAnswer.confirmed);

    expect(state, isA<VerificationSubmitStateNotFound>());
    verifyNothingSent(repository);
  });

  test('sends nothing with an empty list', () async {
    stubPending(repository, []);

    final state = await submit(VerificationAnswer.confirmed);

    expect(state, isA<VerificationSubmitStateNotFound>());
    verifyNothingSent(repository);
  });

  test('shows the error of a list that failed', () async {
    when(() => repository.getPendingVerifications()).thenAnswer(
      (_) async => const Result.failure(AppError.unknown(message: 'boom')),
    );

    final state = await submit(VerificationAnswer.confirmed);

    expect(state, isA<VerificationSubmitStateError>());
    verifyNothingSent(repository);
  });

  test('sends the wire spelling of the answer', () async {
    stubPending(repository, [pendingCheck('v-1', 'issue-1', 'existence')]);

    await submit(
      const VerificationAnswer(
        result: VerificationResult.notFound,
        reason: VerificationReason.cannotFind,
      ),
    );

    verifySubmit(
      repository,
      verificationId: 'v-1',
      result: 'not_found',
      reason: 'cannot_find',
    );
  });

  test('fetches the issue and the lists again after an answer', () async {
    stubPending(repository, [pendingCheck('v-1', 'issue-1', 'existence')]);
    when(
      () => issueRepository.getIssue('issue-1'),
    ).thenAnswer((_) async => Result.success(issueDetailFixture()));
    when(
      () => issueRepository.getMyIssues(page: 1),
    ).thenAnswer((_) async => const Result.success(emptyPage));
    container.listen(issueDetailProvider('issue-1'), (_, _) {});
    container.listen(issuesProvider, (_, _) {});
    container.listen(myIssuesProvider(), (_, _) {});
    await container.read(issueDetailProvider('issue-1').future);
    await container.read(issuesProvider.future);
    await container.read(myIssuesProvider().future);

    await submit(VerificationAnswer.confirmed);
    await container.read(issueDetailProvider('issue-1').future);
    await container.read(issuesProvider.future);
    await container.read(myIssuesProvider().future);

    verify(() => issueRepository.getIssue('issue-1')).called(2);
    verify(() => issueRepository.getMyIssues(page: 1)).called(2);
    expect(_CountingIssues.builds, 2);
  });
}
