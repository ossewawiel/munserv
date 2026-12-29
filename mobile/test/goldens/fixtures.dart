import 'package:munserv_mobile/features/auth/domain/auth_state.dart';
import 'package:munserv_mobile/features/auth/domain/auth_types.dart';
import 'package:munserv_mobile/features/issues/domain/domain.dart';
import 'package:munserv_mobile/shared/models/geo_point.dart';
import 'package:munserv_mobile/shared/models/issue.dart';
import 'package:munserv_mobile/shared/models/issue_state.dart';
import 'package:munserv_mobile/shared/models/issue_type.dart';
import 'package:munserv_mobile/shared/models/member.dart';

/// Fixture data shared across the Widgetbook catalogue and the golden tests.
///
/// Lives under `test/` (not `widgetbook/`) because the golden suite needs a
/// deterministic [referenceDate]: far enough in the past that
/// `IssueCard`'s relative-date formatting ("Just now" / "3d ago" / ...)
/// always resolves to the fixed `d/m/yyyy` branch, regardless of which day
/// the suite runs on. `widgetbook/fixtures.dart` re-exports this file so the
/// catalogue and the goldens never drift apart.
class Fixtures {
  Fixtures._();

  /// Deliberately old: keeps `IssueCard`'s "N days ago" formatting stable
  /// (falls into the fixed date branch) no matter when tests run. It is local
  /// time on purpose: a UTC date would draw another picture in another time
  /// zone.
  static final DateTime referenceDate = DateTime(2020, 1, 15, 8, 30);

  static final GeoPoint location = const GeoPoint(
    latitude: -26.1234,
    longitude: 28.1234,
  );

  /// A single [IssueSummary] used as the default for card use-cases.
  static IssueSummary issueSummary({
    IssueType type = IssueType.pothole,
    IssueState state = IssueState.reported,
    int heat = 45,
    String? thumbnailUrl =
        'https://placehold.co/200x200/233D36/FFFFFF.png?text=Photo',
    DateTime? createdAt,
  }) {
    return IssueSummary(
      id: 'issue-1',
      type: type,
      state: state,
      location: location,
      heat: heat,
      thumbnailUrl: thumbnailUrl,
      createdAt: createdAt ?? referenceDate,
    );
  }

  /// A full [Issue] with photos, used where a detailed model is needed.
  static Issue issue({
    IssueType type = IssueType.pothole,
    IssueState state = IssueState.reported,
    int heat = 45,
  }) {
    return Issue(
      id: 'issue-1',
      type: type,
      state: state,
      location: location,
      address: '12 Voortrekker Street, Northcliff',
      description: 'Deep pothole blocking half the lane after the rains.',
      heat: heat,
      photoUrls: photoUrls,
      sectorId: 'sector-1',
      reportCount: 3,
      createdAt: referenceDate,
      updatedAt: referenceDate,
    );
  }

  static const List<String> photoUrls = [
    'https://placehold.co/400x400/233D36/FFFFFF.png?text=Photo+1',
    'https://placehold.co/400x400/D9613F/FFFFFF.png?text=Photo+2',
    'https://placehold.co/400x400/F3EDDA/233D36.png?text=Photo+3',
  ];

  static final Member member = Member(
    id: 'member-1',
    firstName: 'Thandiwe',
    surname: 'Nkosi',
    phoneNumber: '+27821234567',
    address: '12 Voortrekker Street, Northcliff',
    registrationLocation: location,
    sectorId: 'sector-1',
    status: MemberStatus.active,
    createdAt: referenceDate,
  );

  /// The moment at which the page goldens look at [issuePage].
  static final DateTime now = DateTime(2020, 1, 20, 9);

  /// The file that stands in for every photo.
  static const String photoFile = 'assets/vintage-map-landscape.webp';

  static const int unreadMessages = 2;

  /// A signed-in member of the sector Fairlands.
  static final AuthState signedIn = AuthState.authenticated(
    tokens: const AuthTokens(
      accessToken: 'access-token',
      refreshToken: 'refresh-token',
    ),
    profile: MemberProfile(
      id: member.id,
      firstName: member.firstName,
      surname: member.surname,
      phoneNumber: member.phoneNumber,
      address: member.address,
      registrationLocation: location,
      sectorId: member.sectorId,
      status: 'active',
      createdAt: referenceDate.toIso8601String(),
    ),
    sector: SectorInfo(id: 'sector-1', name: 'Fairlands', center: location),
  );

  /// Five issues in different states and types, seen from [now].
  static final PaginatedIssueSummaries issuePage = PaginatedIssueSummaries(
    items: [
      _listed(1, IssueType.pothole, IssueState.reported, 82, 12),
      _listed(2, IssueType.waterLeak, IssueState.confirmed, 64, 3 * 60),
      _listed(3, IssueType.streetLight, IssueState.inProgress, 45, 26 * 60),
      _listed(4, IssueType.illegalDumping, IssueState.fixed, 21, 3 * 24 * 60),
      _listed(5, IssueType.other, IssueState.reopened, 8, 12 * 24 * 60),
    ],
    pagination: const Pagination(
      page: 1,
      limit: 20,
      totalItems: 5,
      totalPages: 1,
    ),
  );

  static IssueSummary _listed(
    int number,
    IssueType type,
    IssueState state,
    int heat,
    int minutesAgo,
  ) => IssueSummary(
    id: 'issue-$number',
    type: type,
    state: state,
    location: location,
    heat: heat,
    createdAt: now.subtract(Duration(minutes: minutesAgo)),
  );

  /// One issue with a history of three states and two photos.
  static final IssueDetail issueDetail = IssueDetail(
    id: 'issue-1',
    type: 'pothole',
    state: 'in_progress',
    location: location,
    description: 'Deep pothole blocking half the lane after the rains.',
    heat: 82,
    photoUrls: photoUrls.take(2).toList(),
    sectorId: 'sector-1',
    reportCount: 3,
    createdAt: referenceDate,
    updatedAt: referenceDate,
    stateHistory: [
      StateHistoryEntry(state: IssueState.reported, changedAt: referenceDate),
      StateHistoryEntry(
        state: IssueState.confirmed,
        changedAt: DateTime(2020, 1, 16, 11),
      ),
      StateHistoryEntry(
        state: IssueState.inProgress,
        changedAt: DateTime(2020, 1, 18, 14, 15),
      ),
    ],
  );
}
