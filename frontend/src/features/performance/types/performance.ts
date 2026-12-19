export type DeviceLink = {
  id: string;
  deviceId: string;
  label: string;
  status: "ACTIVE" | "DISABLED";
  linkedAt: string;
  lastSyncAt: string | null;
  disabledAt: string | null;
};
export type SyncConsent = { granted: boolean; grantedAt: string | null; revokedAt: string | null };

export type SessionStatus = "ACTIVE" | "COMPLETED" | "ABANDONED";
export type PerformanceSession = {
  id: string;
  gameId: string;
  gameTitle: string;
  hardwareProfileId: string | null;
  deviceLinkId: string | null;
  source: "MANUAL";
  status: SessionStatus;
  startedAt: string;
  endedAt: string | null;
  durationSeconds: number | null;
  sampleCount: number;
};
export type SessionPage = { items: PerformanceSession[]; page: number; size: number; hasNext: boolean; totalElements: number };
export type SessionFilter = { page: number; status?: SessionStatus; startedFrom?: string; startedTo?: string };
export const metrics = ["FPS", "CPU_TEMP_C", "GPU_TEMP_C", "CPU_USAGE_PERCENT", "GPU_USAGE_PERCENT", "RAM_USED_MB", "VRAM_USED_MB", "DISK_READ_MBPS", "DISK_WRITE_MBPS", "FAN_RPM"] as const;
export type Metric = (typeof metrics)[number];
export type SeriesPoint = { at: string; value: number; min: number; max: number; count: number };
export type Series = {
  sessionId: string; metric: Metric; unit: string; resolution: "RAW" | "BUCKET";
  downsampled: boolean; bucketMillis: number | null; aggregation: "NONE" | "AVG_MIN_MAX";
  totalSamples: number; points: SeriesPoint[];
};
export type PerformanceReport = {
  id: string; sessionId: string; resolution: string; graphicsPreset: "LOW" | "MEDIUM" | "HIGH" | "ULTRA" | "CUSTOM";
  avgFps: number | null; p1LowFps: number | null; maxCpuTempC: number | null; maxGpuTempC: number | null;
  avgCpuUsagePercent: number | null; avgGpuUsagePercent: number | null;
  notes: string | null; source: "MANUAL"; createdAt: string; updatedAt: string;
};

export type GraphicsPreset = PerformanceReport["graphicsPreset"];
export const graphicsPresets: readonly GraphicsPreset[] = ["LOW", "MEDIUM", "HIGH", "ULTRA", "CUSTOM"];
export type ExperienceHardware = { cpuName: string | null; gpuName: string | null; ramGb: number | null };
/**
 * Player-declared report. `authorId` only resolves the author name/avatar via User batch cards; device and computer
 * identifiers are never returned. It is null when User withholds the author's card from the viewer (block, ban,
 * deletion) or User is unreachable, and missing in older responses; the card then shows the neutral author label.
 */
export type SharedExperience = {
  id: string; authorId?: string | null; gameId: string; gameTitle: string; hardware: ExperienceHardware; resolution: string;
  graphicsPreset: GraphicsPreset; avgFps: number; note: string | null; publishedAt: string; mine: boolean;
};
export type ExperiencePage = { items: SharedExperience[]; page: number; size: number; hasNext: boolean; totalElements: number };
export type ExperienceFilter = { gameId?: string; resolution?: string; graphicsPreset?: GraphicsPreset; page: number };
export type MyExperience = Omit<SharedExperience, "authorId" | "mine" | "publishedAt"> & {
  hardwareProfileId: string; status: "PUBLISHED" | "UNPUBLISHED"; consentedAt: string; publishedAt: string | null;
  createdAt: string; updatedAt: string; version: number;
};
export type ExperiencePreview = { hardware: ExperienceHardware; publishable: boolean };
export type ExperienceValues = { resolution: string; graphicsPreset: GraphicsPreset; avgFps: number; note?: string };
export type ExperiencePublishInput = ExperienceValues & { clientRequestId: string; gameId: string; hardwareProfileId: string; consent: true };
export type GameChoice = { gameId: string; title: string };
