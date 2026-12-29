import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import 'package:munserv_mobile/features/messages/presentation/widgets/message_list_tile.dart';
import 'package:munserv_mobile/shared/models/message.dart';

import '../../../../support/server_time.dart';

void main() {
  testWidgets('shows the day of the phone for an old message', (tester) async {
    final message = Message(
      id: 'message-1',
      type: MessageType.adminWelcome,
      title: 'Welcome',
      body: 'Hello',
      recipientId: 'member-1',
      recipientType: 'member',
      status: MessageStatus.read,
      createdAt: ServerTime('2026-12-01T22:30:00Z'),
    );

    await tester.pumpWidget(
      MaterialApp(
        home: Scaffold(
          body: MessageListTile(message: message, onTap: () {}),
        ),
      ),
    );

    expect(find.text('2/12/2026'), findsOneWidget);
  });
}
