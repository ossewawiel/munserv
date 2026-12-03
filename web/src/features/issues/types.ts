import type { GeoPoint } from '@/shared/types/common';

export type IssueType =
  | 'pothole'
  | 'water_leak'
  | 'sewage_leak'
  | 'traffic_light'
  | 'street_light'
  | 'illegal_dumping'
  | 'other';

export type IssueState =
  | 'reported'
  | 'confirmed'
  | 'in_progress'
  | 'fixed'
  | 'rejected'
  | 'reopened'
  | 'closed';

export interface Issue {
  id: string;
  type: IssueType;
  state: IssueState;
  location: GeoPoint;
  address: string | null;
  description: string | null;
  heat: number;
  photoUrls: string[];
  sectorId: string;
  reporterId: string;
  reportCount: number;
  createdAt: string;
  updatedAt: string;
  stateHistory?: StateHistoryEntry[];
}

export interface IssueSummary {
  id: string;
  type: IssueType;
  state: IssueState;
  location: GeoPoint;
  heat: number;
  thumbnailUrl: string;
  createdAt: string;
}

export interface StateHistoryEntry {
  state: IssueState;
  changedAt: string;
  changedBy: string | null;
  note?: string;
}

/**
 * Request to update issue state
 */
export interface UpdateIssueStateRequest {
  state: IssueState;
  note?: string;
}

/**
 * Issue filter parameters
 */
export interface IssueFilterParams {
  state?: IssueState;
  type?: IssueType;
  sectorId?: string;
  page?: number;
  limit?: number;
}
