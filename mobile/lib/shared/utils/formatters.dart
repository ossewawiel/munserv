/// Turns a time into text, on the clock of the phone.
library;

/// The day, such as `2/12/2026`.
String formatDate(DateTime time) {
  final local = time.toLocal();
  return '${local.day}/${local.month}/${local.year}';
}

/// The clock time, such as `00:30`.
String formatTime(DateTime time) {
  final local = time.toLocal();
  return '${_twoDigits(local.hour)}:${_twoDigits(local.minute)}';
}

/// The day and the clock time, such as `2/12/2026 00:30`.
String formatDateTime(DateTime time) =>
    '${formatDate(time)} ${formatTime(time)}';

String _twoDigits(int value) => value.toString().padLeft(2, '0');
