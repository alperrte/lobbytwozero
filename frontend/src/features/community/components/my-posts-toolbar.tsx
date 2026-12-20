"use client";

import { useId, useState, type FormEvent, type ReactNode } from "react";
import { useTranslations } from "next-intl";
import { Icon } from "@/shared/components/ui/icons";
import { SearchField } from "@/shared/components/ui/search-field";
import { Select } from "@/shared/components/ui/select";
import { Link } from "@/shared/lib/i18n/navigation";
import { cn } from "@/shared/utils/cn";
import { activeFilterCount, MY_REPOSTS_HREF, supportsFilters, type MyPostsView } from "../services/my-posts-query";
import { isInvalidRange, MAX_QUERY, MIN_QUERY } from "../services/post-query";
import { emptyFilters, postCategories, type PostFilters } from "../types/community.types";
import { CommunityIcon } from "./community-icons";
import { buttonClass, FieldError, inputClass } from "./community-ui";
import { GamePicker } from "./game-picker";
import { PriorityMenu } from "./priority-menu";

/**
 * Gönderilerim araç çubuğu. Yalnız API'nin desteklediği denetimler vardır: metin arama, "Öncelik" (tarihe göre sıralama
 * açılır listesi: eskiden yeniye / yeniden eskiye) ve (kompakt "Filtrele" panelinde) oyun, kategori ve tarih aralığı. Yeniden paylaşımlarda yalnız sıralama sunulur: arama/oyun/kategori
 * süzgeçleri o kayıtların kendi alanlarına uygulandığından anlamlı sonuç vermez.
 */
export function MyPostsToolbar({
  view,
  filters,
  onChange,
  action
}: {
  view: MyPostsView;
  filters: PostFilters;
  onChange: (next: PostFilters) => void;
  /** Araç çubuğunun sağındaki ek eylem (ör. "Gönderi oluştur" düğmesi). */
  action?: ReactNode;
}) {
  const t = useTranslations("Community.mine");
  const id = useId();
  const filterable = supportsFilters(view);
  const count = activeFilterCount(filters);
  const extraActive = Boolean(filters.gameId || filters.category || filters.fromDate || filters.toDate);
  // Panel, URL'den gelen etkin filtrelerle açık başlar; sonrasında serbestçe açılıp kapanır.
  const [panelOpen, setPanelOpen] = useState(extraActive);
  const open = filterable && panelOpen;
  const invalidRange = isInvalidRange(filters);

  return (
    <section aria-label={t("toolbarLabel")} className="mb-6">
      <div className="flex flex-wrap items-center justify-between gap-x-4 gap-y-3">
        {filterable ? <MyPostsSearch key={filters.q} initial={filters.q} onSubmit={(q) => onChange({ ...filters, q })} /> : null}

        {/* Arama solda. Sağ grup yan yana ve sağ kenara hizalı: Öncelik ⌄ → Filtrele → Yeniden paylaşımlarım (aynı yükseklik,
            eşit aralık). "Öncelik" kapalıyken daima kendi adını taşır; seçili sıralama yalnız menüde işaretlenir. */}
        <div className="flex flex-wrap items-center gap-3 sm:ms-auto">
          <PriorityMenu value={filters.sort} onChange={(sort) => onChange({ ...filters, sort })} />
          {filterable ? (
            <button
              type="button"
              className={cn(buttonClass, "gap-2")}
              aria-expanded={open}
              aria-controls={`${id}-panel`}
              onClick={() => setPanelOpen((value) => !value)}
            >
              <Icon name="settings" className="size-4" />
              {t("filter")}
              {count > 0 ? (
                <span className="inline-flex min-w-5 items-center justify-center rounded-full bg-primary px-1.5 text-xs font-semibold text-primary-foreground">
                  <span aria-hidden="true">{count}</span>
                  <span className="sr-only">{t("filterCount", { count })}</span>
                </span>
              ) : null}
            </button>
          ) : null}

          {view !== "reposts" ? (
            <Link href={MY_REPOSTS_HREF} className={cn(buttonClass, "gap-2")}>
              <CommunityIcon name="repost" className="size-4" />
              {t("repostsLink")}
            </Link>
          ) : null}
          {action}
        </div>
      </div>

      {open ? (
        <div id={`${id}-panel`} className="mt-3 rounded-panel border border-border bg-surface p-4">
          <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-4">
            <GamePicker id={`${id}-game`} label={t("game")} value={filters.gameId} onChange={(gameId) => onChange({ ...filters, gameId })} />
            <div>
              <label htmlFor={`${id}-category`} className="mb-1.5 block text-sm font-medium text-text-primary">
                {t("category")}
              </label>
              <Select
                id={`${id}-category`}
                value={filters.category}
                onChange={(value) => onChange({ ...filters, category: value as PostFilters["category"] })}
                options={[{ value: "", label: t("allCategories") }, ...postCategories.map((category) => ({ value: category, label: t(`categories.${category}`) }))]}
              />
            </div>
            <div>
              <label htmlFor={`${id}-from`} className="mb-1.5 block text-sm font-medium text-text-primary">
                {t("from")}
              </label>
              <input id={`${id}-from`} type="date" value={filters.fromDate} max={filters.toDate || undefined} onChange={(event) => onChange({ ...filters, fromDate: event.target.value })} className={inputClass} />
            </div>
            <div>
              <label htmlFor={`${id}-to`} className="mb-1.5 block text-sm font-medium text-text-primary">
                {t("to")}
              </label>
              <input id={`${id}-to`} type="date" value={filters.toDate} min={filters.fromDate || undefined} onChange={(event) => onChange({ ...filters, toDate: event.target.value })} className={inputClass} />
            </div>
          </div>
          {invalidRange ? <FieldError id={`${id}-range`}>{t("invalidRange")}</FieldError> : null}
          {count > 0 ? (
            <div className="mt-3">
              <button type="button" className={buttonClass} onClick={() => onChange({ ...emptyFilters, sort: filters.sort })}>
                {t("clear")}
              </button>
            </div>
          ) : null}
        </div>
      ) : null}
    </section>
  );
}

/** Arama gönderimle uygulanır (her tuşta istek ya da URL değişimi olmaz); en az `MIN_QUERY` karakter sunucu kuralıdır (tek karakterde gönderilmez, ipucu çıkar). */
function MyPostsSearch({ initial, onSubmit }: { initial: string; onSubmit: (q: string) => void }) {
  const t = useTranslations("Community.mine");
  const id = useId();
  const [draft, setDraft] = useState(initial);
  const short = draft.trim().length === MIN_QUERY - 1;

  function submit(event: FormEvent) {
    event.preventDefault();
    const value = draft.trim();
    if (value.length === MIN_QUERY - 1) return;
    onSubmit(value);
  }

  return (
    <form role="search" onSubmit={submit} className="w-full sm:w-72">
      <SearchField
        id={`${id}-q`}
        label={t("search")}
        value={draft}
        maxLength={MAX_QUERY}
        onChange={(event) => setDraft(event.target.value)}
        aria-describedby={short ? `${id}-hint` : undefined}
        placeholder={t("searchPlaceholder")}
      />
      {short ? (
        <p id={`${id}-hint`} className="mt-1 text-xs text-text-secondary">
          {t("searchMin")}
        </p>
      ) : null}
    </form>
  );
}
