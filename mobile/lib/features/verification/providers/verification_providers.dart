import 'dart:io';

import 'package:riverpod_annotation/riverpod_annotation.dart';

import '../../../shared/models/notification_settings.dart';
import '../../../shared/models/verification.dart';
import '../../../shared/providers/dio_provider.dart';
import '../../../shared/utils/result.dart';
import '../../issues/providers/issue_providers.dart';
import '../../messages/providers/messages_providers.dart';
import '../data/verification_api.dart';
import '../data/verification_repository.dart';

part 'verification_providers.g.dart';

// =============================================================================
// Infrastructure Providers
// =============================================================================

/// Provides VerificationApi
@Riverpod(keepAlive: true)
VerificationApi verificationApi(Ref ref) {
  final dio = ref.watch(dioProvider);
  return VerificationApi(dio);
}

/// Provides VerificationRepository
@Riverpod(keepAlive: true)
VerificationRepository verificationRepository(Ref ref) {
  final api = ref.watch(verificationApiProvider);
  return VerificationRepository(api);
}

// =============================================================================
// Verification Submission
// =============================================================================

/// State for verification submission
sealed class VerificationSubmitState {
  const VerificationSubmitState();
}

class VerificationSubmitStateIdle extends VerificationSubmitState {
  const VerificationSubmitStateIdle();
}

class VerificationSubmitStateLoading extends VerificationSubmitState {
  const VerificationSubmitStateLoading();
}

class VerificationSubmitStateSuccess extends VerificationSubmitState {
  final IssueVerification verification;
  const VerificationSubmitStateSuccess(this.verification);
}

/// No pending check matches the issue and the type, so nothing was sent
class VerificationSubmitStateNotFound extends VerificationSubmitState {
  const VerificationSubmitStateNotFound();
}

class VerificationSubmitStateError extends VerificationSubmitState {
  final String message;
  const VerificationSubmitStateError(this.message);
}

/// Manages verification submission
@Riverpod(keepAlive: true)
class VerificationSubmitNotifier extends _$VerificationSubmitNotifier {
  @override
  VerificationSubmitState build() => const VerificationSubmitStateIdle();

  /// Answer the pending check of this issue and this type
  Future<void> submit({
    required String issueId,
    required VerificationType type,
    required VerificationAnswer answer,
    String? note,
    File? photo,
  }) async {
    state = const VerificationSubmitStateLoading();

    await _send(
      issueId: issueId,
      type: type,
      answer: answer,
      note: note,
      photo: photo,
    );
    if (!ref.mounted) return;

    // Whatever the outcome, the server may have closed the message of this
    // check: a refused answer means that somebody else was first.
    ref
      ..invalidate(messagesProvider)
      ..invalidate(messageDetailProvider);
    await ref.read(unreadCountProvider.notifier).refresh();
  }

  Future<void> _send({
    required String issueId,
    required VerificationType type,
    required VerificationAnswer answer,
    String? note,
    File? photo,
  }) async {
    final repository = ref.read(verificationRepositoryProvider);
    final pending = await repository.getPendingVerifications();
    if (!ref.mounted) return;

    switch (pending) {
      case Failure(:final error):
        state = VerificationSubmitStateError(error.displayMessage);
      case Success(:final data):
        final check = data
            .where(
              (v) => v.issueId == issueId && v.verificationType == type.name,
            )
            .firstOrNull;
        if (check == null) {
          state = const VerificationSubmitStateNotFound();
          return;
        }

        final submitResult = await repository.submitVerification(
          issueId: issueId,
          verificationId: check.verificationId,
          result: answer.result.toApiString(),
          reason: answer.reason?.toApiString(),
          note: note,
          photo: photo,
        );
        if (!ref.mounted) return;

        if (submitResult.isSuccess) {
          ref
            ..invalidate(issueDetailProvider(issueId))
            ..invalidate(issuesProvider)
            ..invalidate(myIssuesProvider);
        }
        state = switch (submitResult) {
          Success(:final data) => VerificationSubmitStateSuccess(data),
          Failure(:final error) => VerificationSubmitStateError(
            error.displayMessage,
          ),
        };
    }
  }

  void reset() {
    state = const VerificationSubmitStateIdle();
  }
}

// =============================================================================
// Verification History
// =============================================================================

/// Verification history for a specific issue
@riverpod
Future<List<IssueVerification>> verificationHistory(
  Ref ref,
  String issueId,
) async {
  final repository = ref.watch(verificationRepositoryProvider);
  final result = await repository.getVerificationHistory(issueId);

  return switch (result) {
    Success(:final data) => data,
    Failure(:final error) => throw error,
  };
}

// =============================================================================
// Notification Settings
// =============================================================================

/// User's notification settings
@Riverpod(keepAlive: true)
class NotificationSettingsNotifier extends _$NotificationSettingsNotifier {
  @override
  Future<NotificationSettings> build() async {
    final repository = ref.read(verificationRepositoryProvider);
    final result = await repository.getNotificationSettings();

    return switch (result) {
      Success(:final data) => data,
      Failure() => NotificationSettings.defaults(), // Use defaults on error
    };
  }

  /// Update notification settings
  Future<Result<NotificationSettings>> saveSettings(
    NotificationSettings settings,
  ) async {
    final previousState = state;
    state = AsyncData(settings); // Optimistic update

    final repository = ref.read(verificationRepositoryProvider);
    final result = await repository.updateNotificationSettings(settings);

    if (ref.mounted) {
      state = switch (result) {
        Success(:final data) => AsyncData(data),
        Failure() => previousState, // Revert on error
      };
    }

    return result;
  }

  /// Toggle push notifications
  Future<void> togglePushEnabled() async {
    final current = state.value;
    if (current == null) return;
    await saveSettings(current.copyWith(pushEnabled: !current.pushEnabled));
  }

  /// Toggle verification alerts
  Future<void> toggleVerificationAlerts() async {
    final current = state.value;
    if (current == null) return;
    await saveSettings(
      current.copyWith(verificationAlerts: !current.verificationAlerts),
    );
  }

  /// Toggle monthly reports
  Future<void> toggleMonthlyReports() async {
    final current = state.value;
    if (current == null) return;
    await saveSettings(
      current.copyWith(monthlyReports: !current.monthlyReports),
    );
  }
}
