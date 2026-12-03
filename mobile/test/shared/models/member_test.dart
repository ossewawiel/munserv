import 'package:flutter_test/flutter_test.dart';
import 'package:munserv_mobile/shared/models/member.dart';

Map<String, dynamic> _json(String status) => {
  'id': 'member-1',
  'firstName': 'Thandi',
  'surname': 'Nkosi',
  'phoneNumber': '+27821234567',
  'address': '1 Main Road',
  'registrationLocation': {'latitude': -26.3, 'longitude': 28.3},
  'sectorId': 'sector-1',
  'status': status,
  'createdAt': '2025-01-15T10:00:00.000Z',
};

void main() {
  group('Member', () {
    test('fromJson reads pending_approval', () {
      expect(
        Member.fromJson(_json('pending_approval')).status,
        MemberStatus.pendingApproval,
      );
    });

    test('fromJson reads deleted', () {
      expect(Member.fromJson(_json('deleted')).status, MemberStatus.deleted);
    });
  });
}
