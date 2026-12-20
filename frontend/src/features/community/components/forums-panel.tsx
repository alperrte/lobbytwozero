"use client";

import { useEffect, useId, useState } from "react";
import { useTranslations } from "next-intl";
import { SearchField } from "@/shared/components/ui/search-field";
import { Link } from "@/shared/lib/i18n/navigation";
import { cn } from "@/shared/utils/cn";
import { primeGames, useGames } from "../hooks/use-directory";
import { useFollowLookup } from "../hooks/use-forum-follow";
import { usePagedList } from "../hooks/use-paged-list";
import type { Viewer } from "../hooks/use-viewer";
import { fetchForums, searchGames } from "../services/community-api";
import { isAbort } from "../services/community-errors";
import { MAX_QUERY, MIN_QUERY, SEARCH_DEBOUNCE_MS } from "../services/post-query";
import type { Forum, ForumFollowState } from "../types/community.types";
import { CommunityIcon } from "./community-icons";
import { describeError, panel } from "./community-ui";
import { ForumFollowButton } from "./forum-follow-button";
import { GameCover } from "./game-picker";

/** Arama yazarken istek atmadan önce beklenen süre; her yeni tuş önceki aramayı iptal eder (testler de bunu kullanır). */
export { SEARCH_DEBOUNCE_MS };
/** "Takip ettiklerim" bölümünün sayfa boyutu. */
const FOLLOWED_PAGE = 10;
/** "Keşfet" bölümünün sayfa boyutu. */
const DISCOVER_PAGE = 8;
/** Arama sonuçlarının tek sayfada getirdiği forum sayısı (arama sonuçta sayfalanmaz). */
const RESULT_PAGE = 20;

/** Arama durumu: hangi sorgu için, sonuç ya da hata; `null` arama yok demektir. */
type SearchState = { query: string; items: Forum[]; error?: unknown } | null;

/**
 * "Oyun Forumları" paneli (akışın sağında; mobilde aynı içerik çekmecede). Arama forum adında ve oyun adında yapılır: oyun
 * adı önce Game kataloğunda çözülür, bulunan oyunların forumları başlık eşleşmeleriyle birlikte tek istekte getirilir
 * (takip edilmeyenler dahil). Arama yokken takip ettiğim forumlar ve keşfedilecek diğer forumlar listelenir. Takip
 * değişince listeler yeniden istenmez: forum ilgili bölüme yerinde taşınır.
 *
 * Veri akışı: `fetchForums` (imleçli sayfalar, `usePagedList`) ve arama için `searchGames` + `fetchForums`. Arama en az
 * `MIN_QUERY` karakterde başlar. Takip listesi yalnız girişli kullanıcıya gösterilir; misafire tek "Tümü" bölümü çıkar.
 */
export function ForumsPanel({
  viewer,
  onFollowChange,
  className,
  bare = false
}: {
  viewer: Viewer;
  onFollowChange?: (state: ForumFollowState) => void;
  className?: string;
  /** Çekmece/diyalog içinde: çerçeve ve görünür başlık yok (başlığı diyalog taşır). */
  bare?: boolean;
}) {
  const t = useTranslations("Community.panel");
  const tc = useTranslations("Community");
  const id = useId();
  const [input, setInput] = useState("");
  const query = input.trim();
  const searching = query.length >= MIN_QUERY;
  const authenticated = viewer.status === "authenticated";
  const ready = viewer.status !== "loading";

  const followed = usePagedList(authenticated ? `panel:followed:${viewer.accountId}` : null, (cursor, signal) =>
    fetchForums({ followed: true, cursor, limit: FOLLOWED_PAGE }, signal)
  );
  const discover = usePagedList(ready ? `panel:discover:${viewer.status}` : null, (cursor, signal) =>
    fetchForums({ ...(authenticated ? { followed: false } : {}), cursor, limit: DISCOVER_PAGE }, signal)
  );
  const search = useForumSearch(searching ? query : null);
  const lookup = useFollowLookup();

  // Bu sayfada takip edilen forum "Takip ettiklerim"e, bırakılan forum "Keşfet"e yerinde taşınır.
  const known = uniqueForums([...followed.items, ...discover.items]);
  const followedNow = known.filter((forum) => lookup(forum).following);
  const discoverNow = known.filter((forum) => !lookup(forum).following);
  const shown = searching ? (search?.items ?? []) : [...followedNow, ...discoverNow];
  const game = useGames(shown.map((forum) => forum.gameId));

  return (
    <section aria-labelledby={bare ? undefined : `${id}-title`} aria-label={bare ? t("title") : undefined} className={cn(!bare && panel, !bare && "p-4", className)}>
      {bare ? null : (
        <h2 id={`${id}-title`} className="flex items-center gap-2 font-display text-base font-semibold text-text-primary">
          <CommunityIcon name="forum" className="size-5 text-brand-text" />
          {t("title")}
        </h2>
      )}
      <SearchField
        className={bare ? undefined : "mt-3"}
        size="sm"
        label={t("searchLabel")}
        placeholder={t("searchPlaceholder")}
        value={input}
        maxLength={MAX_QUERY}
        onChange={(event) => setInput(event.target.value)}
        enterKeyHint="search"
      />

      <div aria-live="polite" className="mt-3">
        {searching ? (
          <PanelSection title={t("results")} titleId={`${id}-results`}>
            {search === null || search.query !== query ? (
              <PanelLoading />
            ) : search.error ? (
              <PanelMessage>{describeError(tc, search.error)}</PanelMessage>
            ) : search.items.length === 0 ? (
              <PanelMessage>{t("noResults")}</PanelMessage>
            ) : (
              <ForumRows forums={search.items} viewer={viewer} game={game} onFollowChange={onFollowChange} />
            )}
          </PanelSection>
        ) : (
          <>
            {authenticated ? (
              <PanelSection title={t("followed")} titleId={`${id}-followed`}>
                {followed.loading ? (
                  <PanelLoading />
                ) : followed.error ? (
                  <PanelRetry error={followed.error} retry={followed.reload} />
                ) : followedNow.length === 0 ? (
                  <PanelMessage>{t("emptyFollowed")}</PanelMessage>
                ) : (
                  <>
                    <ForumRows forums={followedNow} viewer={viewer} game={game} onFollowChange={onFollowChange} />
                    <PanelMore list={followed} />
                  </>
                )}
              </PanelSection>
            ) : null}
            <PanelSection title={authenticated ? t("discover") : t("all")} titleId={`${id}-discover`} className={authenticated ? "mt-4" : undefined}>
              {discover.loading ? (
                <PanelLoading />
              ) : discover.error ? (
                <PanelRetry error={discover.error} retry={discover.reload} />
              ) : discoverNow.length === 0 ? (
                <PanelMessage>{t("emptyDiscover")}</PanelMessage>
              ) : (
                <>
                  <ForumRows forums={discoverNow} viewer={viewer} game={game} onFollowChange={onFollowChange} />
                  <PanelMore list={discover} />
                </>
              )}
            </PanelSection>
          </>
        )}
      </div>
    </section>
  );
}

/** Kimliğe göre tekilleştirir (aynı forum hem "takip" hem "keşfet" sayfalarında gelebilir); ilk görülen kalır. */
function uniqueForums(forums: Forum[]): Forum[] {
  const seen = new Set<string>();
  return forums.filter((forum) => (seen.has(forum.id) ? false : (seen.add(forum.id), true)));
}

/**
 * Forum araması: yazmayı bıraktıktan {@link SEARCH_DEBOUNCE_MS} sonra çalışır; yeni sorgu önceki istekleri (oyun araması
 * dahil) iptal eder. Oyun kataloğu araması başarısız olursa yalnız forum adında aranır (sonuçsuz kalmak yerine).
 */
function useForumSearch(query: string | null): SearchState {
  const [state, setState] = useState<SearchState>(null);

  useEffect(() => {
    if (query === null) return;
    const controller = new AbortController();
    const timer = window.setTimeout(async () => {
      try {
        const games = await searchGames(query, controller.signal).catch((error: unknown) => {
          if (isAbort(error)) throw error;
          return [];
        });
        primeGames(games);
        const page = await fetchForums({ q: query, gameIds: games.map((card) => card.gameId), limit: RESULT_PAGE }, controller.signal);
        setState({ query, items: page.items });
      } catch (error) {
        if (!isAbort(error)) setState({ query, items: [], error });
      }
    }, SEARCH_DEBOUNCE_MS);
    return () => {
      window.clearTimeout(timer);
      controller.abort();
    };
  }, [query]);

  return query === null ? null : state;
}

/** Başlıklı panel bölümü (`role="group"`; başlık gruba ad verir). */
function PanelSection({ title, titleId, className, children }: { title: string; titleId: string; className?: string; children: React.ReactNode }) {
  return (
    <div role="group" aria-labelledby={titleId} className={className}>
      <p id={titleId} className="mb-1.5 text-xs font-semibold text-text-secondary">
        {title}
      </p>
      {children}
    </div>
  );
}

/** Panel yükleniyor iskeleti (3 satır) ve ekran okuyucu metni. */
function PanelLoading() {
  const t = useTranslations("Community.state");
  return (
    <div role="status" className="space-y-2">
      <span className="sr-only">{t("loading")}</span>
      {[0, 1, 2].map((row) => (
        <div key={row} className="flex items-center gap-3 py-1.5">
          <span className="size-10 shrink-0 motion-safe:animate-pulse rounded-sm bg-surface-elevated" />
          <span className="h-3 flex-1 motion-safe:animate-pulse rounded-sm bg-surface-elevated" />
        </div>
      ))}
    </div>
  );
}

function PanelMessage({ children }: { children: React.ReactNode }) {
  return <p className="py-2 text-sm leading-6 text-text-secondary">{children}</p>;
}

/** Panel bölümü hata mesajı ve "Tekrar dene". */
function PanelRetry({ error, retry }: { error: unknown; retry: () => void }) {
  const t = useTranslations("Community");
  return (
    <div className="py-2 text-sm text-text-secondary">
      <p role="alert">{describeError(t, error)}</p>
      <button type="button" onClick={retry} className="mt-1 min-h-9 font-semibold text-brand-text hover:underline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus">
        {t("state.retry")}
      </button>
    </div>
  );
}

/** Bölümün sonraki sayfasını yükler; daha fazla yoksa çizilmez. */
function PanelMore({ list }: { list: { hasMore: boolean; loadingMore: boolean; loadMore: () => void } }) {
  const t = useTranslations("Community.panel");
  if (!list.hasMore) return null;
  return (
    <button
      type="button"
      onClick={list.loadMore}
      disabled={list.loadingMore}
      className="mt-1 min-h-9 text-sm font-semibold text-brand-text hover:underline disabled:opacity-60 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus"
    >
      {list.loadingMore ? t("loadingMore") : t("more")}
    </button>
  );
}

/** Forum satırları: kapak, başlık (forum sayfasına bağlantı), oyun adı, takipçi sayısı (yerel takip kaydıyla) ve takip düğmesi. */
function ForumRows({
  forums,
  viewer,
  game,
  onFollowChange
}: {
  forums: Forum[];
  viewer: Viewer;
  game: ReturnType<typeof useGames>;
  onFollowChange?: (state: ForumFollowState) => void;
}) {
  const t = useTranslations("Community.panel");
  const lookup = useFollowLookup();
  return (
    <ul className="-mx-1">
      {forums.map((forum) => {
        const card = game(forum.gameId);
        const { followerCount } = lookup(forum);
        return (
          <li key={forum.id} className="flex items-center gap-3 rounded-control px-1 py-1.5">
            <GameCover url={card?.coverUrl ?? null} className="size-10 w-10" />
            <div className="min-w-0 flex-1">
              <Link
                href={{ pathname: "/community/forums/[forumId]", params: { forumId: forum.id } }}
                title={forum.title}
                className="block truncate rounded-control text-sm font-semibold text-text-primary hover:underline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus"
              >
                {forum.title}
              </Link>
              <p className="truncate text-xs text-text-secondary">
                {card?.title ? `${card.title} · ` : ""}
                {t("followers", { count: followerCount })}
              </p>
            </div>
            <ForumFollowButton forum={forum} viewer={viewer} size="sm" onChanged={onFollowChange} />
          </li>
        );
      })}
    </ul>
  );
}
