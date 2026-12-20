"use client";

import { useLocale, useTranslations } from "next-intl";
import { Link } from "@/shared/lib/i18n/navigation";
import { cn } from "@/shared/utils/cn";
import { buttonClass } from "@/shared/components/ui/button-styles";
import { useCardContext } from "../hooks/use-card-context";
import { usePagedList } from "../hooks/use-paged-list";
import { useViewer } from "../hooks/use-viewer";
import { fetchManaged } from "../services/content-api";
import type { ContentLocale, ManagedCard } from "../types/content.types";
import { EmptyState, ErrorState, LoadMore, LoadingCards } from "./content-ui";
import { NewsPostCard } from "./news-post-card";

/**
 * Profil → "Haberler" sekmesi (eski "İçeriklerim" sayfasının yerine). Yalnız kullanıcının KENDİ YAYIMLADIĞI haberleri listeler
 * (`GET /me/contents?scope=OWN&status=PUBLISHED`); taslaklar burada görünmez (taslak Haber Paylaş açılınca yüklenir).
 * Kartlar Topluluk → Haberler kartıyla aynıdır; düzenleme ve silme kart menüsündedir (yetki sunucuda).
 */
export function ProfileNewsPanel() {
  const t = useTranslations("Content.profile");
  const locale = useLocale() as ContentLocale;
  const viewer = useViewer();
  // Oturum açılana kadar istek atılmaz (anahtar `null`); anahtardaki hesap kimliği hesap değişince listeyi yeniden yükler.
  const list = usePagedList<ManagedCard>(
    viewer.status === "authenticated" ? `profile-news:${viewer.accountId}:${locale}` : null,
    (cursor, signal) => fetchManaged({ scope: "OWN", status: "PUBLISHED", type: "", locale }, cursor, signal)
  );
  const context = useCardContext(list.items);

  return (
    <section aria-labelledby="profile-news-title" aria-busy={list.loading} className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h2 id="profile-news-title" className="font-display text-lg font-semibold text-text-primary">
          {t("title")}
        </h2>
        <Link href="/community/news/new" className={cn(buttonClass("primary", "sm"), "rounded-full px-4")}>
          {t("share")}
        </Link>
      </div>
      {list.loading ? (
        <LoadingCards count={2} layout="rows" />
      ) : list.error ? (
        <ErrorState error={list.error} retry={list.reload} />
      ) : list.items.length === 0 ? (
        <EmptyState icon="newspaper" title={t("emptyTitle")} description={t("emptyDescription")} />
      ) : (
        <ul className="space-y-4">
          {list.items.map((card) => (
            <li key={card.id} className="min-w-0">
              <NewsPostCard
                card={card}
                context={context}
                viewer={viewer}
                status={card.status}
                // Karttan yalnız oy/yorum sayacı geri yazılır; durum ve zaman alanları yönetim kaydından gelir.
                onChange={(next) => list.update(card.id, (previous) => ({ ...previous, interaction: next.interaction }))}
                onRemoved={list.remove}
              />
            </li>
          ))}
        </ul>
      )}
      <LoadMore hasMore={list.hasMore} loading={list.loadingMore} error={list.moreError} onMore={list.loadMore} />
    </section>
  );
}
