import { ApiHttpError, apiRequest } from "@/shared/lib/api/client";
import { CSRF_HEADER, CSRF_PATH, readCsrfCookie } from "@/shared/lib/session/csrf";
import type { DeviceLink, ExperiencePage, ExperienceFilter, ExperiencePreview, ExperiencePublishInput, ExperienceValues, GameChoice, MyExperience, Metric, PerformanceReport, Series, SessionFilter, SessionPage, SyncConsent } from "../types/performance";

const base = "/api/v1/performance";

function read<T>(path: string, signal: AbortSignal): Promise<T> {
  return apiRequest<T>(`${base}${path}`, {
    cache: "no-store",
    signal: AbortSignal.any([signal, AbortSignal.timeout(20000)])
  });
}

/** Only an explicit CSRF rejection is retried. Unknown mutation outcomes require a fresh read. */
async function write<T>(path: string, method: "PUT" | "DELETE" | "POST", signal: AbortSignal, body?: unknown): Promise<T> {
  const requestSignal = AbortSignal.any([signal, AbortSignal.timeout(20000)]);
  async function primeCsrf() {
    await apiRequest<void>(CSRF_PATH, { cache: "no-store", signal: requestSignal });
  }
  if (!readCsrfCookie()) await primeCsrf();
  for (let attempt = 0; ; attempt++) {
    const csrf = readCsrfCookie();
    if (!csrf) throw new ApiHttpError(403, { code: "CSRF_TOKEN_INVALID" });
    try {
      const headers: Record<string, string> = { [CSRF_HEADER]: csrf };
      if (body !== undefined) headers["Content-Type"] = "application/json";
      return await apiRequest<T>(`${base}${path}`, { method, cache: "no-store", signal: requestSignal, headers, ...(body !== undefined ? { body: JSON.stringify(body) } : {}) });
    } catch (error) {
      if (attempt === 0 && error instanceof ApiHttpError && error.status === 403 && error.code === "CSRF_TOKEN_INVALID") {
        await primeCsrf();
      } else throw error;
    }
  }
}

const experiences = "/experiences";
const encode = encodeURIComponent;
type RawGame = { gameId?: unknown; title?: unknown };

export const performanceApi = {
  experiencePreview: (hardwareProfileId: string, signal: AbortSignal) => read<ExperiencePreview>(`${experiences}/preview?hardwareProfileId=${encode(hardwareProfileId)}`, signal),
  experiences: (filter: ExperienceFilter, signal: AbortSignal) => {
    const query = new URLSearchParams({ page: String(filter.page), size: "12" });
    if (filter.gameId) query.set("gameId", filter.gameId);
    if (filter.hardwareProfileId) query.set("hardwareProfileId", filter.hardwareProfileId);
    if (filter.similarOnly && filter.hardwareProfileId) query.set("similarOnly", "true");
    if (filter.resolution) query.set("resolution", filter.resolution);
    if (filter.graphicsPreset) query.set("graphicsPreset", filter.graphicsPreset);
    return read<ExperiencePage>(`${experiences}?${query}`, signal);
  },
  myExperiences: (signal: AbortSignal) => read<MyExperience[]>(`${experiences}/mine`, signal),
  publishExperience: (input: ExperiencePublishInput, signal: AbortSignal) => write<MyExperience>(experiences, "POST", signal, input),
  updateExperience: (id: string, values: ExperienceValues, signal: AbortSignal) => write<MyExperience>(`${experiences}/${encode(id)}`, "PUT", signal, values),
  unpublishExperience: (id: string, signal: AbortSignal) => write<MyExperience>(`${experiences}/${encode(id)}/unpublish`, "POST", signal),
  republishExperience: (id: string, signal: AbortSignal) => write<MyExperience>(`${experiences}/${encode(id)}/publish`, "POST", signal, { consent: true }),
  deleteExperience: (id: string, signal: AbortSignal) => write<void>(`${experiences}/${encode(id)}`, "DELETE", signal),
  /** Game catalog search (anonymous local catalog); only id and title are kept. */
  searchGames: async (q: string, signal: AbortSignal): Promise<GameChoice[]> => {
    const query = new URLSearchParams({ q: q.trim(), size: "8" });
    const response = await apiRequest<{ items?: Array<{ game?: RawGame }> }>(`/api/v1/game/games/search?${query}`, { cache: "no-store", signal: AbortSignal.any([signal, AbortSignal.timeout(20000)]) });
    return (response.items ?? []).flatMap(({ game }) => typeof game?.gameId === "string" && typeof game.title === "string" ? [{ gameId: game.gameId, title: game.title }] : []);
  },
  devices: (signal: AbortSignal) => read<DeviceLink[]>("/devices", signal),
  sessions: (filter: SessionFilter, signal: AbortSignal) => {
    const query = new URLSearchParams({ page: String(filter.page), size: "20" });
    if (filter.status) query.set("status", filter.status);
    if (filter.startedFrom) query.set("startedFrom", filter.startedFrom);
    if (filter.startedTo) query.set("startedTo", filter.startedTo);
    return read<SessionPage>(`/sessions?${query}`, signal);
  },
  series: (sessionId: string, metric: Metric, from: string | undefined, to: string | undefined, signal: AbortSignal) => {
    const query = new URLSearchParams({ metric, maxPoints: "100" });
    if (from) query.set("from", from);
    if (to) query.set("to", to);
    return read<Series>(`/sessions/${encodeURIComponent(sessionId)}/series?${query}`, signal);
  },
  report: (sessionId: string, signal: AbortSignal) => read<PerformanceReport>(`/sessions/${encodeURIComponent(sessionId)}/report`, signal),
  consent: (signal: AbortSignal) => read<SyncConsent>("/sync-consent", signal),
  setConsent: (granted: boolean, signal: AbortSignal) => write<SyncConsent>("/sync-consent", granted ? "PUT" : "DELETE", signal),
  deleteSession: (sessionId: string, signal: AbortSignal) => write<void>(`/sessions/${encodeURIComponent(sessionId)}`, "DELETE", signal),
  deleteAllSessions: (signal: AbortSignal) => write<{ deletedSessions: number }>("/sessions?confirm=true", "DELETE", signal)
};
