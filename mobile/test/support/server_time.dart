import 'package:flutter_test/flutter_test.dart';

/// A time from the server, as a phone two hours ahead of UTC sees it.
class ServerTime extends Fake implements DateTime {
  ServerTime(String iso) : _utc = DateTime.parse(iso);

  final DateTime _utc;

  @override
  DateTime toLocal() {
    final phone = _utc.add(const Duration(hours: 2));
    return DateTime(
      phone.year,
      phone.month,
      phone.day,
      phone.hour,
      phone.minute,
    );
  }

  @override
  bool get isUtc => true;

  @override
  int get year => _utc.year;

  @override
  int get month => _utc.month;

  @override
  int get day => _utc.day;

  @override
  int get hour => _utc.hour;

  @override
  int get minute => _utc.minute;

  @override
  int get microsecondsSinceEpoch => _utc.microsecondsSinceEpoch;
}
