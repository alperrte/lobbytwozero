import { localToIso } from "../services/event-time";
import { EVENT_PLATFORMS, EVENT_TYPES, type EventPlatform, type EventType, type EventWriteBody } from "../types/event.types";

/**
 * Oluşturma/güncelleme formu. Kurallar `CreateEventRequest` / `UpdateEventRequest` ile birebir aynıdır (docs/api.md EVT-01,
 * EVT-14). İstemci denetimi yalnız erken geri bildirimdir; son karar event-service'tedir.
 */

/** Sayaç sınır aşımını gösterebilsin diye alanın kabul ettiği ek karakter sayısı. */
export const INPUT_OVERFLOW_ALLOWANCE = 20;
export const TITLE_MAX = 120;
export const DESCRIPTION_MAX = 4000;
export const CAPACITY_MAX = 100000;
export const POLL_QUESTION_MAX = 200;
export const POLL_OPTION_MAX = 100;
export const POLL_OPTIONS_MIN = 2;
export const POLL_OPTIONS_MAX = 10;

// Kontrol karakterlerini bilerek arar (sunucu `\P{Cc}` ile aynı).
const CONTROL = /[\u0000-\u001f\u007f-\u009f]/;
// Açıklamada yalnız satır sonu ve sekme serbesttir.
const CONTROL_EXCEPT_LINES = /[\u0000-\u0008\u000b\u000c\u000e-\u001f\u007f-\u009f]/;

export type EventDraft = {
  type: EventType | "";
  title: string;
  description: string;
  /** Yerel `yyyy-mm-ddTHH:mm`. */
  startsAt: string;
  endsAt: string;
  gameId: string;
  platforms: EventPlatform[];
  /** Boş: sınırsız. */
  capacity: string;
};

export type EventField = "type" | "title" | "description" | "startsAt" | "endsAt" | "capacity";

export type EventIssue =
  | "typeRequired"
  | "titleRequired"
  | "titleTooLong"
  | "titleInvalid"
  | "descriptionRequired"
  | "descriptionTooLong"
  | "descriptionInvalid"
  | "startRequired"
  | "startPast"
  | "endRequired"
  | "endBeforeStart"
  | "capacityInvalid"
  | "capacityBelowParticipants";

export const emptyDraft: EventDraft = { type: "", title: "", description: "", startsAt: "", endsAt: "", gameId: "", platforms: [], capacity: "" };

/** Oluşturma ve düzenleme kurallarını alan bazında değerlendirir. Geçersiz alanları çeviri anahtarlarıyla döner. */
export function validateDraft(
  draft: EventDraft,
  options: { mode: "create" | "edit"; participantCount?: number; now?: number }
): Partial<Record<EventField, EventIssue>> {
  const issues: Partial<Record<EventField, EventIssue>> = {};
  const now = options.now ?? Date.now();
  if (options.mode === "create" && !(EVENT_TYPES as readonly string[]).includes(draft.type)) issues.type = "typeRequired";

  const title = draft.title.trim();
  if (!title) issues.title = "titleRequired";
  else if (title.length > TITLE_MAX) issues.title = "titleTooLong";
  else if (CONTROL.test(title)) issues.title = "titleInvalid";

  const description = draft.description.trim();
  if (!description) issues.description = "descriptionRequired";
  else if (description.length > DESCRIPTION_MAX) issues.description = "descriptionTooLong";
  else if (CONTROL_EXCEPT_LINES.test(description)) issues.description = "descriptionInvalid";

  const start = localToIso(draft.startsAt);
  const end = localToIso(draft.endsAt);
  if (!start) issues.startsAt = "startRequired";
  else if (Date.parse(start) <= now) issues.startsAt = "startPast";
  if (!end) issues.endsAt = "endRequired";
  else if (start && Date.parse(end) <= Date.parse(start)) issues.endsAt = "endBeforeStart";

  if (draft.capacity.trim()) {
    const value = Number(draft.capacity.trim());
    if (!/^\d+$/.test(draft.capacity.trim()) || value < 1 || value > CAPACITY_MAX) issues.capacity = "capacityInvalid";
    else if (options.mode === "edit" && options.participantCount !== undefined && value < options.participantCount) issues.capacity = "capacityBelowParticipants";
  }
  return issues;
}

/** Saat seçicinin dakika adımı. */
export const TIME_STEP_MINUTES = 5;
const LOCAL = /^(\d{4}-\d{2}-\d{2})T(\d{2}:\d{2})$/;

/**
 * Bitiş tarihi başlangıçla aynı gündeyse bitişte seçilemeyecek en geç saat (başlangıç saati, `HH:mm`; bu saat ve öncesi
 * kapalıdır). Farklı günlerde ya da tarihlerden biri yokken kısıt yoktur (`null`).
 */
export function endTimeFloor(startsAt: string, endDate: string): string | null {
  const start = LOCAL.exec(startsAt);
  return start && endDate && start[1] === endDate ? start[2] : null;
}

/** `HH:mm` saatinden kesin sonra gelen ilk dakika adımı (06:10 → 06:15); gün içinde adım kalmadıysa `null`. */
export function nextStepAfter(time: string): string | null {
  const [hour, minute] = time.split(":").map(Number);
  const next = (Math.floor((hour * 60 + minute) / TIME_STEP_MINUTES) + 1) * TIME_STEP_MINUTES;
  if (next >= 24 * 60) return null;
  return `${String(Math.floor(next / 60)).padStart(2, "0")}:${String(next % 60).padStart(2, "0")}`;
}

/**
 * Başlangıç ya da bitiş değişince bitişi denetler. Aynı günde bitiş başlangıçtan sonra değilse ilk uygun adıma taşınır
 * (`moved`); o gün uygun adım kalmadıysa değer korunur ve bitiş tarihinin değişmesi gerekir (`noSlot`). Tarih sırası
 * denetimi {@link validateDraft}'te kalır.
 */
export function constrainEnd(startsAt: string, endsAt: string): { endsAt: string; status: "ok" | "moved" | "noSlot" } {
  const end = LOCAL.exec(endsAt);
  const floor = end ? endTimeFloor(startsAt, end[1]) : null;
  if (!end || floor === null || end[2] > floor) return { endsAt, status: "ok" };
  const next = nextStepAfter(floor);
  return next ? { endsAt: `${end[1]}T${next}`, status: "moved" } : { endsAt, status: "noSlot" };
}

/** Geçerli taslaktan istek gövdesi. Boş isteğe bağlı alanlar gönderilmez (güncellemede bu, alanın kaldırılması demektir). */
export function toWriteBody(draft: EventDraft, mode: "create" | "edit"): EventWriteBody {
  const body: EventWriteBody = {
    title: draft.title.trim(),
    description: draft.description.trim(),
    startsAt: localToIso(draft.startsAt) ?? "",
    endsAt: localToIso(draft.endsAt) ?? ""
  };
  if (mode === "create" && draft.type) body.type = draft.type;
  if (draft.gameId) body.gameId = draft.gameId;
  const platforms = EVENT_PLATFORMS.filter((platform) => draft.platforms.includes(platform));
  if (platforms.length > 0) body.platforms = platforms;
  if (draft.capacity.trim()) body.capacity = Number(draft.capacity.trim());
  return body;
}

export type PollIssue = "questionRequired" | "questionTooLong" | "questionInvalid" | "optionsTooFew" | "optionTooLong" | "optionInvalid" | "optionsNotUnique";

/** Sunucunun `PollService.fold` karşılaştırması: dilden bağımsız küçük harf, boşluk dizileri tek boşluk. */
function foldLabel(label: string): string {
  return label.toLowerCase().replace(/i̇/g, "i").replace(/\s+/g, " ");
}

/** Oylama taslağı: boş seçenek satırları yok sayılır; benzersizlik sunucu gibi büyük/küçük harf duyarsız denetlenir. */
export function validatePoll(question: string, options: readonly string[]): { question?: PollIssue; options?: PollIssue; values: string[] } {
  const result: { question?: PollIssue; options?: PollIssue; values: string[] } = { values: [] };
  const trimmed = question.trim();
  if (!trimmed) result.question = "questionRequired";
  else if (trimmed.length > POLL_QUESTION_MAX) result.question = "questionTooLong";
  else if (CONTROL.test(trimmed)) result.question = "questionInvalid";

  const values = options.map((option) => option.trim()).filter(Boolean);
  result.values = values;
  if (values.length < POLL_OPTIONS_MIN) result.options = "optionsTooFew";
  else if (values.some((value) => value.length > POLL_OPTION_MAX)) result.options = "optionTooLong";
  else if (values.some((value) => CONTROL.test(value))) result.options = "optionInvalid";
  else if (new Set(values.map(foldLabel)).size !== values.length) result.options = "optionsNotUnique";
  return result;
}
