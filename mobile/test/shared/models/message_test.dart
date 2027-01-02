import 'package:flutter_test/flutter_test.dart';

import 'package:munserv_mobile/shared/models/message.dart';

void main() {
  Message message(MessageStatus status) => Message(
    id: 'message-1',
    type: MessageType.verifyNewIssue,
    title: 'Check an issue',
    body: 'Is it there?',
    recipientId: 'member-1',
    recipientType: 'member',
    status: status,
    actionType: 'confirm_verify',
    createdAt: DateTime.utc(2027),
  );

  group('hasActions', () {
    for (final (status, expected) in [
      (MessageStatus.unread, true),
      (MessageStatus.read, true),
      (MessageStatus.actioned, false),
      (MessageStatus.dismissed, false),
    ]) {
      test('is $expected for ${status.name}', () {
        expect(message(status).hasActions, expected);
      });
    }
  });
}
