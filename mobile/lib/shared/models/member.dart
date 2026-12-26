import 'package:freezed_annotation/freezed_annotation.dart';

import 'geo_point.dart';

part 'member.freezed.dart';
part 'member.g.dart';

/// Member status for registration workflow
@JsonEnum(fieldRename: FieldRename.snake)
enum MemberStatus {
  pendingApproval,
  active,
  suspended,
  deleted;

  String get displayName => switch (this) {
    pendingApproval => 'Pending Approval',
    active => 'Active',
    suspended => 'Suspended',
    deleted => 'Deleted',
  };
}

@freezed
abstract class Member with _$Member {
  const Member._();

  const factory Member({
    required String id,
    required String firstName,
    required String surname,
    required String phoneNumber,
    required String address,
    required GeoPoint registrationLocation,
    required String sectorId,
    required MemberStatus status,
    required DateTime createdAt,
  }) = _Member;

  /// Full name for display purposes
  String get fullName => '$firstName $surname';

  /// Short display name (first name + last initial)
  String get displayName =>
      '$firstName ${surname.isNotEmpty ? '${surname[0]}.' : ''}';

  factory Member.fromJson(Map<String, dynamic> json) => _$MemberFromJson(json);
}
