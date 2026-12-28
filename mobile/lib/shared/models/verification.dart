import 'package:freezed_annotation/freezed_annotation.dart';

part 'verification.freezed.dart';
part 'verification.g.dart';

/// Reasons why a Ground Admin cannot verify an issue
enum VerificationReason {
  busy,
  away,
  @JsonValue('cannot_find')
  cannotFind,
  @JsonValue('wrong_location')
  wrongLocation,
  @JsonValue('not_an_issue')
  notAnIssue;

  /// Convert to API string (snake_case format)
  String toApiString() => switch (this) {
    busy => 'busy',
    away => 'away',
    cannotFind => 'cannot_find',
    wrongLocation => 'wrong_location',
    notAnIssue => 'not_an_issue',
  };

  String get displayName => switch (this) {
    busy => 'I am busy right now',
    away => 'I am away from the area',
    cannotFind => 'Cannot find the issue',
    wrongLocation => 'Location seems incorrect',
    notAnIssue => 'This is not actually an issue',
  };
}

/// Verification result types
enum VerificationResult {
  confirmed,
  @JsonValue('not_found')
  notFound,
  @JsonValue('not_fixed')
  notFixed,
  @JsonValue('cannot_verify')
  cannotVerify;

  /// Convert to API string (snake_case format)
  String toApiString() => switch (this) {
    confirmed => 'confirmed',
    notFound => 'not_found',
    notFixed => 'not_fixed',
    cannotVerify => 'cannot_verify',
  };

  String get displayName => switch (this) {
    confirmed => 'Confirmed',
    notFound => 'Not Found',
    notFixed => 'Not Fixed',
    cannotVerify => 'Cannot Verify',
  };
}

/// Verification type
enum VerificationType {
  existence,
  fix;

  String get displayName => switch (this) {
    existence => 'Existence Verification',
    fix => 'Fix Verification',
  };
}

/// What a Ground Admin says on site: a result and, when declining, a reason
@freezed
abstract class VerificationAnswer with _$VerificationAnswer {
  const VerificationAnswer._();

  const factory VerificationAnswer({
    required VerificationResult result,
    VerificationReason? reason,
  }) = _VerificationAnswer;

  static const confirmed = VerificationAnswer(
    result: VerificationResult.confirmed,
  );

  /// The answers other than yes that a check of this type offers
  static List<VerificationAnswer> noAnswers(VerificationType type) => [
    if (type == VerificationType.fix)
      const VerificationAnswer(result: VerificationResult.notFixed),
    for (final reason in VerificationReason.values)
      VerificationAnswer(result: _resultFor(type, reason), reason: reason),
  ];

  static VerificationResult _resultFor(
    VerificationType type,
    VerificationReason reason,
  ) => switch ((type, reason)) {
    (
      VerificationType.existence,
      VerificationReason.cannotFind || VerificationReason.notAnIssue,
    ) =>
      VerificationResult.notFound,
    _ => VerificationResult.cannotVerify,
  };

  String get displayName => reason?.displayName ?? result.displayName;
}

/// A pending verification request for a Ground Admin
@freezed
abstract class PendingVerification with _$PendingVerification {
  const PendingVerification._();

  const factory PendingVerification({
    required String verificationId,
    required String issueId,
    required String issueType,
    required String verificationType,
    required double latitude,
    required double longitude,
    required DateTime requestedAt,
    double? distance,
  }) = _PendingVerification;

  /// Whether this is an existence verification
  bool get isExistenceVerification => verificationType == 'existence';

  /// Whether this is a fix verification
  bool get isFixVerification => verificationType == 'fix';

  /// Formatted distance if available
  String? get formattedDistance {
    if (distance == null) return null;
    if (distance! < 1000) {
      return '${distance!.toInt()}m away';
    }
    return '${(distance! / 1000).toStringAsFixed(1)}km away';
  }

  factory PendingVerification.fromJson(Map<String, dynamic> json) =>
      _$PendingVerificationFromJson(json);
}

/// Response for submitting a verification
@freezed
abstract class VerificationSubmitRequest with _$VerificationSubmitRequest {
  const factory VerificationSubmitRequest({
    required String verificationId,
    required String result,
    String? reason,
    String? note,
    String? photoId,
  }) = _VerificationSubmitRequest;

  factory VerificationSubmitRequest.fromJson(Map<String, dynamic> json) =>
      _$VerificationSubmitRequestFromJson(json);
}

/// Issue verification record
@freezed
abstract class IssueVerification with _$IssueVerification {
  const factory IssueVerification({
    required String id,
    required String issueId,
    required String verificationType,
    String? assignedTo,
    String? verifiedBy,
    String? result,
    String? reason,
    String? note,
    String? photoId,
    required DateTime requestedAt,
    DateTime? respondedAt,
    required String status,
  }) = _IssueVerification;

  factory IssueVerification.fromJson(Map<String, dynamic> json) =>
      _$IssueVerificationFromJson(json);
}

/// List of pending verifications response
@freezed
abstract class PendingVerificationsResponse
    with _$PendingVerificationsResponse {
  const factory PendingVerificationsResponse({
    required List<PendingVerification> items,
  }) = _PendingVerificationsResponse;

  factory PendingVerificationsResponse.fromJson(Map<String, dynamic> json) =>
      _$PendingVerificationsResponseFromJson(json);
}
