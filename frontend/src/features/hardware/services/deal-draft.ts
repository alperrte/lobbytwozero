import { dealCategories, dealCurrencies, type DealCategory, type DealCurrency } from "../types/hardware";

/** Yeni kampanya gönderisi taslağı: yalnız bu tarayıcıda, sınırlı süre saklanır; gizli veri içermez. */
export const DEAL_DRAFT_KEY = "ltz.hardware.deal-draft.v1";
export const DEAL_DRAFT_TTL_MS = 24 * 60 * 60 * 1000;

export type DealDraft = {
  category: DealCategory;
  currency: DealCurrency;
  title: string;
  body: string;
  sourceName: string;
  sourceUrl: string;
  oldPrice: string;
  newPrice: string;
  endsAt: string;
  savedAt: number;
};

const textFields = ["title", "body", "sourceName", "sourceUrl", "oldPrice", "newPrice", "endsAt"] as const;

function storage(): Storage | undefined {
  try {
    return typeof window === "undefined" ? undefined : window.localStorage;
  } catch {
    return undefined;
  }
}

/** Boş taslak (hiçbir alan doldurulmamış) kaydedilmez. */
export function isEmptyDraft(draft: Omit<DealDraft, "savedAt">): boolean {
  return textFields.every((field) => draft[field].trim() === "");
}

export function loadDealDraft(now = Date.now()): DealDraft | undefined {
  const store = storage();
  if (!store) return undefined;
  try {
    const raw = store.getItem(DEAL_DRAFT_KEY);
    if (!raw) return undefined;
    const value: unknown = JSON.parse(raw);
    if (typeof value !== "object" || value === null) return clearDealDraft();
    const record = value as Record<string, unknown>;
    const savedAt = record.savedAt;
    if (typeof savedAt !== "number" || savedAt > now || now - savedAt > DEAL_DRAFT_TTL_MS) return clearDealDraft();
    const category = dealCategories.find((item) => item === record.category);
    const currency = dealCurrencies.find((item) => item === record.currency);
    if (!category || !currency || textFields.some((field) => typeof record[field] !== "string")) return clearDealDraft();
    const text = Object.fromEntries(textFields.map((field) => [field, String(record[field])])) as Record<(typeof textFields)[number], string>;
    return { ...text, category, currency, savedAt };
  } catch {
    return clearDealDraft();
  }
}

export function saveDealDraft(draft: Omit<DealDraft, "savedAt">, now = Date.now()): number | undefined {
  if (isEmptyDraft(draft)) {
    clearDealDraft();
    return undefined;
  }
  try {
    storage()?.setItem(DEAL_DRAFT_KEY, JSON.stringify({ ...draft, savedAt: now }));
    return now;
  } catch {
    return undefined;
  }
}

export function clearDealDraft(): undefined {
  try {
    storage()?.removeItem(DEAL_DRAFT_KEY);
  } catch {
    // Depolama kapalıysa taslak zaten yoktur.
  }
  return undefined;
}
