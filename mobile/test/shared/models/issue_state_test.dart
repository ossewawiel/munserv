import 'package:flutter_test/flutter_test.dart';
import 'package:munserv_mobile/shared/models/issue_state.dart';

void main() {
  group('IssueState', () {
    test('fromString parses reopened and closed', () {
      expect(IssueState.fromString('reopened'), IssueState.reopened);
      expect(IssueState.fromString('closed'), IssueState.closed);
    });

    test('toApiString round-trips every state', () {
      for (final state in IssueState.values) {
        expect(IssueState.fromString(state.toApiString()), state);
      }
    });

    test('allowedTransitions match the backend', () {
      expect(IssueState.fixed.allowedTransitions, {
        IssueState.reopened,
        IssueState.closed,
      });
      expect(IssueState.reopened.allowedTransitions, {IssueState.confirmed});
      expect(IssueState.closed.allowedTransitions, isEmpty);
    });
  });
}
