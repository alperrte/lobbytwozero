"use client";

import { useTranslations } from "next-intl";
import { GameCard } from "@/features/game/components/game-card";
import { useGameResource } from "@/features/game/hooks/use-game-resource";
import type { DiscoveryPage } from "@/features/game/types/game";
import { HomeStrip } from "./home-strip";

const PAGE_SIZE = 12;

/**
 * Editörün seçtikleri (herkese açık popüler uç). Liste boşsa ya da istek başarısız olursa bölüm tamamen gizlenir; sayfa
 * bozulmaz. Trend iddiası yoktur.
 */
export function HomePopular() {
  const t = useTranslations("Home.popular");
  const result = useGameResource<DiscoveryPage>({ kind: "popular", page: 0, size: PAGE_SIZE }, { refreshOnFocus: false });

  if (result.error || (result.data && result.data.items.length === 0)) return null;

  return (
    <HomeStrip
      titleId="home-popular-title"
      title={t("title")}
      lead={t("lead")}
      allHref="/games"
      allLabel={t("all")}
      listLabel={t("list")}
      previousLabel={t("previous")}
      nextLabel={t("next")}
      loading={!result.data}
    >
      {result.data?.items.map((item, index) => (
        <GameCard key={item.game.gameId} item={item} view="grid" rank={item.editorialRank ?? index + 1} />
      ))}
    </HomeStrip>
  );
}
