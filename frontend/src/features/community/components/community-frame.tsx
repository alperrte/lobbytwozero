"use client";

import { useEffect, useId, useState, type ReactNode } from "react";
import { useSearchParams } from "next/navigation";
import { useTranslations } from "next-intl";
import { Link, usePathname } from "@/shared/lib/i18n/navigation";
import { cn } from "@/shared/utils/cn";
import { useViewer } from "../hooks/use-viewer";
import { feedFiltersFromParams, feedQuery, feedScopeFromParams } from "../services/feed-query";
import { emptyFilters } from "../types/community.types";
import { CommunityIcon } from "./community-icons";
import { CommunityHeading } from "./community-ui";

/**
 * Akış sekmeleri: "Tümü" (genel gönderiler + tüm görünür forumların konuları), "Takip ettiklerim" (yalnız takip edilen
 * forumlar; oturum gerekir, misafire gösterilmez) ve "Haberler" (content-service haber akışı; herkese açık). Haberler yalnız
 * arayüzde Topluluk'un sekmesidir: verisi ve yetkisi content-service'tedir, Topluluk backend'i değişmez. Oyun forumları ayrı
 * sekme değildir: akışın sağındaki paneldedir. "Gönderilerim" Community sekmesi değil, profil sekmesidir (Profil → Gönderilerim).
 */
const TABS = [
  { id: "all", scope: "ALL" },
  { id: "following", scope: "FOLLOWING" }
] as const;

/**
 * Community sayfalarının ortak üst alanı: başlık, ana eylem ve sayfa içi sekmeler. Ortak kabuğun (navbar/sidebar)
 * yerine geçmez; yalnız Community'nin kendi bölümleri arasında gezinir. `headingHidden` verilirse büyük başlık ve açıklama
 * görünmez (sayfanın h1'i yalnız ekran okuyucuya kalır) ve ana eylem sekme satırının sağına taşınır. Başlık, sekmeler, araç çubukları ve gönderi kartları
 * AYNI içerik containerında durur (mobilde %96, sm ve üstünde %93, ortalı): sol ve sağ kenarlar hepsinde aynı hizadadır.
 */
/**
 * Parametreler: `action` başlık satırının sağındaki ana eylem; `hideNav` sekme satırını gizler; `headingHidden` büyük başlığı
 * gizleyip yalnız ekran okuyucu için h1 bırakır.
 */
export function CommunityFrame({
  title,
  description,
  action,
  hideNav = false,
  headingHidden = false,
  children
}: {
  title: string;
  description?: string;
  action?: ReactNode;
  hideNav?: boolean;
  headingHidden?: boolean;
  children: ReactNode;
}) {
  const inlineAction = headingHidden && !hideNav ? action : null;

  return (
    <div>
      {headingHidden ? (
        <>
          <h1 className="sr-only">{title}</h1>
          {hideNav && action ? <div className="mb-4 flex justify-end">{action}</div> : null}
        </>
      ) : (
        <CommunityHeading title={title} description={description ?? ""}>
          {action}
        </CommunityHeading>
      )}
      {hideNav ? null : <FeedTabs action={inlineAction} />}
      {children}
    </div>
  );
}

/** Akış sekme satırı (Tümü / Takip ettiklerim) ve sağında isteğe bağlı ana eylem. */
/** Sekme satırı yalnız Community akışında "aktif" sayılır; "Takip ettiklerim" misafire gösterilmez. */
function FeedTabs({ action }: { action: ReactNode }) {
  const t = useTranslations("Community");
  const pathname = usePathname();
  const params = useSearchParams();
  const viewer = useViewer();
  const onFeed = pathname === "/community";
  const onNews = pathname === "/community/news" || pathname.startsWith("/community/news/");
  const scope = feedScopeFromParams((key) => params.get(key));
  // Akıştayken sekme değişimi arama/sıralama süzgeçlerini korur; diğer sayfalardan akışa varsayılanla dönülür.
  const filters = onFeed ? feedFiltersFromParams((key) => params.get(key)) : emptyFilters;
  const tabs = TABS.filter((tab) => tab.scope === "ALL" || viewer.status === "authenticated");

  return (
    <nav aria-label={t("nav.label")} className="mb-6 flex items-end gap-3 border-b border-border">
      <ul className="-mb-px flex flex-wrap gap-1">
        {tabs.map((tab) => {
          const active = onFeed && scope === tab.scope;
          return (
            <li key={tab.id}>
              <Link
                href={{ pathname: "/community", query: feedQuery(tab.scope, filters) }}
                aria-current={active ? "page" : undefined}
                className={cn(
                  "inline-flex min-h-11 items-center border-b-2 px-4 text-sm font-semibold transition-colors focus-visible:outline-2 focus-visible:-outline-offset-2 focus-visible:outline-focus",
                  active ? "border-primary text-text-primary" : "border-transparent text-text-secondary hover:text-text-primary"
                )}
              >
                {t(`nav.${tab.id}`)}
              </Link>
            </li>
          );
        })}
        <li>
          <Link
            href="/community/news"
            aria-current={onNews ? "page" : undefined}
            className={cn(
              // Mevcut sekmelerin ölçüsü değişmez; yalnız bu sekmenin mobil iç boşluğu daralır (375 px'te satır kırılmasın).
              "inline-flex min-h-11 items-center border-b-2 px-2 text-sm sm:px-4 font-semibold transition-colors focus-visible:outline-2 focus-visible:-outline-offset-2 focus-visible:outline-focus",
              onNews ? "border-primary text-text-primary" : "border-transparent text-text-secondary hover:text-text-primary"
            )}
          >
            {t("nav.news")}
          </Link>
        </li>
      </ul>
      {action ? <div className="ms-auto flex shrink-0 items-center pb-1.5">{action}</div> : null}
    </nav>
  );
}

/**
 * "Gönderi oluştur" ana eylemi: başlık satırının sağında 40 × 40 px, yalnız "+" ikonlu kompakt buton. Üzerine gelince/odaklanınca
 * "Gönderi oluştur" ipucu görünür (Escape kapatır); erişilebilir ad aynıdır. Tıklanınca mevcut oluşturma sayfası açılır.
 */
export function NewPostLink({ forumId, inline = false }: { forumId?: string; inline?: boolean }) {
  const t = useTranslations("Community");
  const tipId = useId();
  const [tip, setTip] = useState(false);
  const label = forumId ? t("forum.newTopic") : t("nav.newPost");

  useEffect(() => {
    if (!tip) return;
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === "Escape") setTip(false);
    };
    document.addEventListener("keydown", onKeyDown);
    return () => document.removeEventListener("keydown", onKeyDown);
  }, [tip]);

  return (
    <span className={cn("relative inline-flex shrink-0", !inline && "ms-auto mt-4")}>
      <Link
        href={forumId ? { pathname: "/community/forums/[forumId]/new", params: { forumId } } : "/community/new"}
        aria-label={label}
        aria-describedby={tip ? tipId : undefined}
        onMouseEnter={() => setTip(true)}
        onMouseLeave={() => setTip(false)}
        onFocus={() => setTip(true)}
        onBlur={() => setTip(false)}
        className="inline-flex size-10 items-center justify-center rounded-xl border border-primary bg-primary text-primary-foreground transition-colors hover:border-secondary hover:bg-secondary focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus"
      >
        <CommunityIcon name="plus" className="size-5" />
      </Link>
      {tip ? (
        <span
          id={tipId}
          role="tooltip"
          className="pointer-events-none absolute end-0 top-full z-40 mt-2 w-max max-w-[calc(100vw-2rem)] rounded-control border border-border bg-surface-elevated px-3 py-1.5 text-sm text-text-primary shadow-popover animate-pop-in"
        >
          {label}
        </span>
      ) : null}
    </span>
  );
}
