import 'package:flutter_test/flutter_test.dart';

import 'package:munserv_mobile/shared/utils/formatters.dart';

import '../../support/server_time.dart';

void main() {
  final time = ServerTime('2026-12-01T22:30:00Z');

  test('formatDate gives the day of the phone', () {
    expect(formatDate(time), '2/12/2026');
  });

  test('formatTime gives the clock of the phone', () {
    expect(formatTime(time), '00:30');
  });

  test('formatDateTime gives day and clock of the phone', () {
    expect(formatDateTime(time), '2/12/2026 00:30');
  });
}
