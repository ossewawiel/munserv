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

export interface PodLogoUploadResponse {
  logoUrl: string;
}

export interface UpdatePodSettingsRequest {
  name?: string;
  logoUrl?: string;
}
