"use client";

import { useId, useState } from "react";
import { useTranslations } from "next-intl";
import { buttonClass } from "@/shared/components/ui/button-styles";
import { Icon } from "@/shared/components/ui/icons";
import { SearchField } from "@/shared/components/ui/search-field";
import { useDebouncedSearch } from "../hooks/use-debounced-search";
import { useResource } from "../hooks/use-resource";
import { LIMITS } from "../schemas/content.schema";
import { fetchEvent, searchEvents } from "../services/content-api";
import { DateText } from "./content-ui";

/**
 * Etkinlik seçici (yalnız yönetici, yalnız resmî duyuru): Event listesi yalnız açık etkinlikleri döner (oturum ister).
 * Seçili etkinlik Event detayından adıyla gösterilir; okunamazsa kimlik saklı kalır ve nötr metin çıkar. Bağlantının asıl
 * doğrulaması content-service'tedir (etkinlik yok, iptal ya da bitmişse 422). Arama gecikmeli ve iptal edilebilirdir
 * (`useDebouncedSearch`); sonuç listesi alan odaklanınca açılır, dışarı tıklayınca ya da Escape ile kapanır.
 */
export function EventPicker({ value, onChange, disabled = false }: { value: string; onChange: (eventId: string) => void; disabled?: boolean }) {
  const t = useTranslations("Content.eventPicker");
  const id = useId();
  // Seçili etkinliğin adı Event'ten okunur (kimlik değişince yeniden istenir); okunamazsa kimlik saklı kalır.
  const selected = useResource(value ? `event:${value}` : null, (signal) => fetchEvent(value, signal));
  const [query, setQuery] = useState("");
  const [open, setOpen] = useState(false);
  const trimmed = query.trim();
  // Liste açıkken boş metinle de aranır (açık etkinlikler listelenir); `undefined` hâlâ aranıyor demektir.
  const shown = useDebouncedSearch(trimmed, open, searchEvents);

  // Seçili durum: etkinlik adı ve tarihleri, kaldırma düğmesiyle.
  if (value) {
    const event = selected.data;
    return (
      <div>
        <span className="mb-1.5 block text-sm font-medium text-text-primary">{t("label")}</span>
        <div className="flex items-center justify-between gap-2 rounded-xl border border-control-border bg-surface-elevated py-2 ps-3">
          <span className="flex min-w-0 items-start gap-2 text-sm">
            <Icon name="calendar" className="mt-0.5 size-4 shrink-0 text-brand-text" />
            <span className="min-w-0">
              <span className="sr-only">{t("label")}: </span>
              <span className="block truncate font-medium text-text-primary">
                {event ? event.title : selected.loading ? t("loading") : t("unknown")}
              </span>
              {event ? (
                <span className="block text-xs text-text-secondary">
                  <DateText value={event.startsAt} /> – <DateText value={event.endsAt} />
                </span>
              ) : null}
            </span>
          </span>
          <button type="button" className={buttonClass("ghost", "sm", "shrink-0")} onClick={() => onChange("")} disabled={disabled} aria-label={t("clear")}>
            <Icon name="close" className="size-4" />
          </button>
        </div>
      </div>
    );
  }

  // Seçim yok: arama kutusu ve sonuç listesi.
  return (
    <div
      className="relative"
      onKeyDown={(event) => {
        if (event.key === "Escape" && open) {
          event.stopPropagation();
          setOpen(false);
        }
      }}
      onBlur={(event) => {
        if (!event.currentTarget.contains(event.relatedTarget as Node | null)) setOpen(false);
      }}
    >
      <div className="relative">
      <SearchField
        label={t("label")}
        showLabel
        value={query}
        disabled={disabled}
        maxLength={LIMITS.searchMax}
        placeholder={t("placeholder")}
        aria-controls={open ? `${id}-results` : undefined}
        aria-expanded={open}
        onFocus={() => setOpen(true)}
        onChange={(event) => {
          setQuery(event.target.value);
          setOpen(true);
        }}
      />
      {open ? (
        <div id={`${id}-results`} role="group" aria-label={t("results")} className="absolute inset-x-0 top-full z-30 mt-1.5 overflow-hidden rounded-xl border border-border bg-surface shadow-popover">
          {!shown ? (
            <p role="status" className="px-3 py-2.5 text-sm text-text-secondary">{t("searching")}</p>
          ) : shown.failed ? (
            <p role="alert" className="px-3 py-2.5 text-sm text-text-secondary">{t("failed")}</p>
          ) : shown.items.length === 0 ? (
            <p role="status" className="px-3 py-2.5 text-sm text-text-secondary">{t("none")}</p>
          ) : (
            <ul className="max-h-72 overflow-y-auto">
              {shown.items.map((event) => (
                <li key={event.id} className="border-b border-border last:border-b-0">
                  <button
                    type="button"
                    className="flex min-h-11 w-full flex-col items-start px-3 py-2 text-start text-sm hover:bg-surface-elevated focus-visible:bg-surface-elevated focus-visible:outline-2 focus-visible:-outline-offset-2 focus-visible:outline-focus"
                    onClick={() => {
                      onChange(event.id);
                      setQuery("");
                      setOpen(false);
                    }}
                  >
                    <span className="font-medium text-text-primary">{event.title}</span>
                    <span className="text-xs text-text-secondary">
                      <DateText value={event.startsAt} /> – <DateText value={event.endsAt} />
                    </span>
                  </button>
                </li>
              ))}
            </ul>
          )}
        </div>
      ) : null}
      </div>
      <p className="mt-1.5 text-xs text-text-secondary">{t("hint")}</p>
    </div>
  );
}
