"use client";

import { useCallback, useEffect, useMemo, useState } from "react";
import { useTranslations } from "next-intl";
import { fetchProfileCards } from "@/features/social";
import { coverOf } from "@/features/game/components/game-cover";
import { apiUrl } from "@/shared/lib/api/client";
import { useRouter } from "@/shared/lib/i18n/navigation";
import { setMessageDraft } from "@/shared/lib/messaging/draft";
import { fetchGameCards, lfpApi } from "../services/lfp-api";
import { lfpErrorKey } from "../services/lfp-errors";
import type { GameVisual, Listing, ListingFilters, ListingStatus, Owner } from "../types/lfp.types";

export const SEARCH_PAGE_SIZE = 12;

type SearchState = { key: string; items: Listing[]; total: number; error?: unknown };

/** Aktif ilan araması (LFP-10, LFP-11): numaralı sayfalar. Süzgeç ya da sayfa değişince yeniden okunur. */
export function useListingSearch(filters: ListingFilters, page: number) {
  const key = JSON.stringify(filters);
  const [retry, setRetry] = useState(0);
  const [state, setState] = useState<SearchState | null>(null);
  const requestKey = `${key}:${page}:${retry}`;

  useEffect(() => {
    const controller = new AbortController();
    lfpApi.search(JSON.parse(key) as ListingFilters, { limit: SEARCH_PAGE_SIZE, page }, controller.signal).then(
      (result) => setState({ key: requestKey, items: result.items, total: result.total ?? result.items.length }),
      (error: unknown) => {
        if (!controller.signal.aborted) setState({ key: requestKey, items: [], total: 0, error });
      }
    );
    return () => controller.abort();
  }, [key, page, requestKey]);

  const current = state?.key === requestKey ? state : null;

  return {
    items: current?.items ?? [],
    loading: current === null,
    error: current?.error,
    total: current?.total ?? 0,
    reload: () => setRetry((value) => value + 1),
    /** Kapatılan ya da iletişimde "artık açık değil" çıkan ilanı listeden düşürür. */
    remove: (listingId: string) =>
      setState((previous) => {
        if (!previous?.items.some((item) => item.id === listingId)) return previous;
        return { ...previous, items: previous.items.filter((item) => item.id !== listingId), total: previous.total - 1 };
      })
  };
}

const MINE_PAGE = 50;
const MINE_MAX_PAGES = 4;

/** Kendi ilanlarım (tüm durumlar; sayaçlar yerelde hesaplanır — serviste sayım ucu yok). En çok 200 ilan okunur. */
export function useMyListings() {
  const [retry, setRetry] = useState(0);
  const [state, setState] = useState<{ retry: number; items: Listing[]; truncated: boolean; error?: unknown } | null>(null);

  useEffect(() => {
    const controller = new AbortController();
    (async () => {
      const items: Listing[] = [];
      let cursor: string | null = null;
      for (let page = 0; page < MINE_MAX_PAGES; page += 1) {
        const result = await lfpApi.mine({ limit: MINE_PAGE, cursor }, controller.signal);
        items.push(...result.items);
        cursor = result.nextCursor;
        if (!cursor) break;
      }
      return { items, truncated: cursor !== null };
    })().then(
      (result) => setState({ retry, ...result }),
      (error: unknown) => {
        if (!controller.signal.aborted) setState({ retry, items: [], truncated: false, error });
      }
    );
    return () => controller.abort();
  }, [retry]);

  const current = state?.retry === retry ? state : null;
  const items = useMemo(() => current?.items ?? [], [current]);
  const counts = useMemo(() => {
    const result: Record<ListingStatus, number> = { OPEN: 0, CLOSED: 0, EXPIRED: 0 };
    for (const item of items) result[item.status] += 1;
    return result;
  }, [items]);

  return {
    items,
    counts,
    truncated: current?.truncated ?? false,
    loading: current === null,
    error: current?.error,
    reload: () => setRetry((value) => value + 1),
    replace: (listing: Listing) =>
      setState((previous) => (previous ? { ...previous, items: previous.items.map((item) => (item.id === listing.id ? listing : item)) } : previous))
  };
}

/**
 * Kartlardaki sahip adı/avatarı (user-service toplu kart, 50/istek) ve oyun kapağı (game-service toplu kart). Yardımcı
 * bilgidir: hata olursa ilanlar yine görünür, yedek ad ve nötr kapak kullanılır.
 */
export function useListingVisuals(listings: readonly Listing[], meId: string) {
  const t = useTranslations("Lfp.card");
  const ownerKey = [...new Set([meId, ...listings.map((item) => item.ownerId)])].sort().join(",");
  const gameKey = [...new Set(listings.map((item) => item.gameId))].sort().join(",");
  const [owners, setOwners] = useState<Map<string, { username: string | null; displayName: string | null; avatarPath: string | null }>>(new Map());
  const [covers, setCovers] = useState<Map<string, string | null>>(new Map());

  useEffect(() => {
    if (!ownerKey) return;
    const controller = new AbortController();
    fetchProfileCards(ownerKey.split(","), controller.signal).then(
      (cards) => setOwners((previous) => new Map([...previous, ...cards])),
      () => undefined
    );
    return () => controller.abort();
  }, [ownerKey]);

  useEffect(() => {
    if (!gameKey) return;
    const controller = new AbortController();
    fetchGameCards(gameKey.split(","), controller.signal).then(
      (result) => setCovers((previous) => new Map([...previous, ...result.items.map((card) => [card.gameId, coverOf(card)] as const)])),
      () => undefined
    );
    return () => controller.abort();
  }, [gameKey]);

  const owner = useCallback(
    (userId: string): Owner => {
      const card = owners.get(userId);
      return {
        userId,
        name: card?.displayName ?? card?.username ?? `${t("player")} #${userId.slice(-6)}`,
        handle: card?.username ? `@${card.username}` : null,
        avatarUrl: card?.avatarPath ? apiUrl(card.avatarPath as `/${string}`) : null
      };
    },
    [owners, t]
  );
  const game = useCallback((listing: Listing): GameVisual => ({ title: listing.gameTitle, coverUrl: covers.get(listing.gameId) ?? null }), [covers]);
  // Kendi kartında ad yerine "Sen" yazılır; fotoğraf (ya da gerçek adın baş harfi) profildekiyle aynı kalır.
  const self = useCallback(
    (label: string): Owner => {
      const mine = owner(meId);
      return { ...mine, name: label, handle: null, avatarName: owners.get(meId) ? mine.name : undefined };
    },
    [meId, owner, owners]
  );
  return { owner, self, game };
}

/**
 * İlan sahibiyle iletişim (LFP-16): LFP izni verir ve alıcıyı döner; sohbet messaging'de açılır (`/mesajlar?to=`). LFP ikinci
 * bir mesajlaşma altyapısı kurmaz. Engel ve kapalı ilan sunucuda denetlenir.
 */
export function useContactOwner() {
  const t = useTranslations("Lfp.card");
  const router = useRouter();
  const [pending, setPending] = useState<string | null>(null);
  const [error, setError] = useState<{ listingId: string; key: string } | null>(null);

  const contact = useCallback(
    async ({ id: listingId, gameTitle }: Listing) => {
      setPending(listingId);
      setError(null);
      try {
        const result = await lfpApi.contact(listingId);
        // İlan sahibi hangi ilan için yazıldığını görsün; metin gönderilmeden önce değiştirilebilir.
        setMessageDraft(result.recipientId, t("contactDraft", { game: gameTitle }));
        router.push({ pathname: "/messages", query: { to: result.recipientId } });
      } catch (cause) {
        setError({ listingId, key: lfpErrorKey(cause) });
        setPending(null);
      }
    },
    [router, t]
  );
  return { contact, pending, error, clearError: () => setError(null) };
}
