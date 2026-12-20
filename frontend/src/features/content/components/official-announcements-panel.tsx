"use client";

import { useState } from "react";
import { useLocale, useTranslations } from "next-intl";
import { Icon } from "@/shared/components/ui/icons";
import { Link } from "@/shared/lib/i18n/navigation";
import { usePagedList } from "../hooks/use-paged-list";
import { useViewer } from "../hooks/use-viewer";
import { LIMITS } from "../schemas/content.schema";
import { fetchFeed } from "../services/content-api";
import type { ContentCard, ContentLocale } from "../types/content.types";
import { DateText, LoadMore } from "./content-ui";

/**
 * Haber akışının yanındaki "Resmî duyurular" paneli. Duyurular yalnız Content akışından gelir (`type=ANNOUNCEMENT`); yayın
 * zamanına göre sıralama sunucuda yapılır, ilk sayfada `announcementPageSize` kayıt vardır ve "daha fazla" ile devam eder.
 * Yeni duyuru düğmesi yalnız yöneticiye görünür (arayüz ipucu; yetki content-service'tedir). Dar ekranda panel kapalı başlar ve
 * başlıktaki düğmeyle açılır; geniş ekranda her zaman açıktır.
 */
export function OfficialAnnouncementsPanel() {
  const t = useTranslations("Content.officialPanel");
  const locale = useLocale() as ContentLocale;
  const viewer = useViewer();
  // Yalnız dar ekranda anlamlı: geniş ekranda panel `lg:block` ile her zaman görünür.
  const [mobileOpen, setMobileOpen] = useState(false);
  const list = usePagedList<ContentCard>(`official:${locale}`, (cursor, signal) => {
    const query = new URLSearchParams({ type: "ANNOUNCEMENT", locale, limit: String(LIMITS.announcementPageSize) });
    if (cursor) query.set("cursor", cursor);
    return fetchFeed(query, signal);
  });

  return (
    <section aria-label={t("title")} className="rounded-2xl border border-border bg-surface p-4">
      <div className="flex items-center justify-between gap-2">
        <h2 className="flex items-center gap-2 font-display text-base font-semibold text-text-primary">
          <Icon name="shield" className="size-5 text-brand-text" />
          {t("title")}
        </h2>
        <div className="flex items-center gap-1">
          {viewer.status === "authenticated" && viewer.isAdmin ? (
            <Link
              href="/community/news/announcements/new"
              aria-label={t("create")}
              title={t("create")}
              className="inline-flex size-9 items-center justify-center rounded-full bg-primary text-primary-foreground transition-colors hover:bg-primary/90 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus"
            >
              <Icon name="plus" className="size-5" />
            </Link>
          ) : null}
          <button
            type="button"
            aria-expanded={mobileOpen}
            aria-label={mobileOpen ? t("collapse") : t("expand")}
            onClick={() => setMobileOpen((open) => !open)}
            className="inline-flex size-9 items-center justify-center rounded-full text-text-secondary hover:bg-surface-elevated lg:hidden"
          >
            <Icon name="chevron" className={`size-4 transition-transform ${mobileOpen ? "rotate-180" : ""}`} />
          </button>
        </div>
      </div>
      <div className={mobileOpen ? "mt-3" : "mt-3 hidden lg:block"} aria-live="polite">
        {list.loading ? (
          <p className="text-sm text-text-secondary">{t("loading")}</p>
        ) : list.error ? (
          <div role="alert" className="space-y-2 text-sm text-text-secondary">
            <p>{t("error")}</p>
            <button type="button" onClick={list.reload} className="rounded-full font-semibold text-brand-text hover:underline">{t("retry")}</button>
          </div>
        ) : list.items.length === 0 ? (
          <p className="text-sm text-text-secondary">{t("empty")}</p>
        ) : (
          <ul className="divide-y divide-border">
            {list.items.map((item) => (
              <li key={item.id} className="py-3 first:pt-0 last:pb-0">
                <Link
                  href={{ pathname: "/community/news/[contentId]", params: { contentId: item.id } }}
                  className="block rounded-xl p-1.5 text-sm font-semibold leading-5 text-text-primary hover:bg-surface-elevated hover:text-brand-text focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus"
                >
                  <span className="line-clamp-2 break-words">{item.title}</span>
                  <span className="mt-1 block text-xs font-normal text-text-secondary"><DateText value={item.publishedAt} /></span>
                </Link>
              </li>
            ))}
          </ul>
        )}
        <LoadMore hasMore={list.hasMore} loading={list.loadingMore} error={list.moreError} onMore={list.loadMore} />
      </div>
    </section>
  );
}
