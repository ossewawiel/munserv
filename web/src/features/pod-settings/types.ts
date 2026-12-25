export interface PodSettings {
  name: string;
  displayName: string;
  logoUrl: string | null;
}

export interface PodWard {
  id: string;
  name: string;
}

export interface PodWardListResponse {
  items: PodWard[];
}

export interface UpdatePodSettingsRequest {
  name?: string;
  logoUrl?: string;
}

export interface PodLogoUploadResponse {
  logoUrl: string;
}
