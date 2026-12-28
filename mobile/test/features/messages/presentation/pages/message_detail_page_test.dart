import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:mocktail/mocktail.dart';

import 'package:munserv_mobile/features/messages/data/messages_repository.dart';
import 'package:munserv_mobile/features/messages/presentation/pages/message_detail_page.dart';
import 'package:munserv_mobile/features/messages/providers/messages_providers.dart';
import 'package:munserv_mobile/l10n/app_localizations.dart';
import 'package:munserv_mobile/shared/models/message.dart';
import 'package:munserv_mobile/shared/utils/app_error.dart';
import 'package:munserv_mobile/shared/utils/result.dart';

import '../../../../support/server_time.dart';

class MockMessagesRepository extends Mock implements MessagesRepository {}

void main() {
  testWidgets('shows date and time of the phone for an open message', (
    tester,
  ) async {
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
    final repository = MockMessagesRepository();
    when(() => repository.markAsRead('message-1')).thenAnswer(
      (_) async => const Result.failure(AppError.unknown(message: 'offline')),
    );

    await tester.pumpWidget(
      ProviderScope(
        overrides: [
          messagesRepositoryProvider.overrideWithValue(repository),
          messageDetailProvider(
            'message-1',
          ).overrideWith((ref) async => message),
        ],
        child: const MaterialApp(
          localizationsDelegates: S.localizationsDelegates,
          supportedLocales: S.supportedLocales,
          home: MessageDetailPage(messageId: 'message-1'),
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.text('2/12/2026 at 00:30'), findsOneWidget);
  });
}
