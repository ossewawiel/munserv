import 'dart:convert';

import 'package:flutter_test/flutter_test.dart';

import 'package:munserv_mobile/shared/models/verification.dart';

void main() {
  test('should parse the pending check that the server sends', () {
    const body = '''
{"items": [{"verificationId": "v-1", "issueId": "issue-1",
"issueType": "pothole", "issueDescription": null, "verificationType": "fix",
"latitude": -26.13, "longitude": 27.98,
"requestedAt": "2026-12-26T10:21:33.684414Z", "distance": null}]}
''';

    final response = PendingVerificationsResponse.fromJson(
      jsonDecode(body) as Map<String, Object?>,
    );

    final pending = response.items.single;
    expect(pending.verificationId, 'v-1');
    expect(pending.issueId, 'issue-1');
    expect(pending.verificationType, 'fix');
    expect(pending.latitude, -26.13);
    expect(pending.longitude, 27.98);
    expect(pending.distance, isNull);
  });

  test('spells each reason as on the wire', () {
    expect(VerificationReason.values.map((r) => r.toApiString()), [
      'busy',
      'away',
      'cannot_find',
      'wrong_location',
      'not_an_issue',
    ]);
  });

  test('spells each result as on the wire', () {
    expect(VerificationResult.values.map((r) => r.toApiString()), [
      'confirmed',
      'not_found',
      'not_fixed',
      'cannot_verify',
    ]);
  });

  test('confirmed has no reason and is named after its result', () {
    const answer = VerificationAnswer.confirmed;

    expect(answer.result, VerificationResult.confirmed);
    expect(answer.reason, isNull);
    expect(answer.displayName, 'Confirmed');
  });

  test('lists the answers against an existence check', () {
    expect(VerificationAnswer.noAnswers(VerificationType.existence), const [
      VerificationAnswer(
        result: VerificationResult.cannotVerify,
        reason: VerificationReason.busy,
      ),
      VerificationAnswer(
        result: VerificationResult.cannotVerify,
        reason: VerificationReason.away,
      ),
      VerificationAnswer(
        result: VerificationResult.notFound,
        reason: VerificationReason.cannotFind,
      ),
      VerificationAnswer(
        result: VerificationResult.cannotVerify,
        reason: VerificationReason.wrongLocation,
      ),
      VerificationAnswer(
        result: VerificationResult.notFound,
        reason: VerificationReason.notAnIssue,
      ),
    ]);
  });

  test('lists the answers against a check of a fix, not fixed first', () {
    final answers = VerificationAnswer.noAnswers(VerificationType.fix);

    expect(answers, [
      const VerificationAnswer(result: VerificationResult.notFixed),
      for (final reason in VerificationReason.values)
        VerificationAnswer(
          result: VerificationResult.cannotVerify,
          reason: reason,
        ),
    ]);
    expect(answers.first.displayName, 'Not Fixed');
    expect(answers[1].displayName, 'I am busy right now');
  });
}
