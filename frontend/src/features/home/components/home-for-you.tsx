"use client";

import type { ComponentProps } from "react";
import { useTranslations } from "next-intl";
import { GameCard } from "@/features/game/components/game-card";
import { useGameResource } from "@/features/game/hooks/use-game-resource";
import type { CardsResponse } from "@/features/game/types/game";
import { buttonClass } from "@/shared/components/ui/button-styles";
import { Icon } from "@/shared/components/ui/icons";
import { Link } from "@/shared/lib/i18n/navigation";
import { useHomeForYou } from "../hooks/use-home-for-you";
import { HomeStrip } from "./home-strip";

type StripProps = Omit<ComponentProps<typeof HomeStrip>, "loading" | "children">;

function Strip({ gameIds, strip }: { gameIds: string[]; strip: StripProps }) {
  const result = useGameResource<CardsResponse>({ kind: "cards", gameIds }, { refreshOnFocus: false });
  const order = new Map(gameIds.map((id, index) => [id, index]));
  const cards = [...(result.data?.items ?? [])].sort((a, b) => (order.get(a.gameId) ?? 0) - (order.get(b.gameId) ?? 0));

  if (result.error || (result.data && cards.length === 0)) return null;

  return (
    <HomeStrip {...strip} loading={!result.data}>
      {cards.map((game) => (
        <GameCard key={game.gameId} item={{ game, releaseDate: null }} view="grid" />
      ))}
    </HomeStrip>
  );
}

/** Rıza kapalı ya da henüz öneri yok: kişisel öneri sayfasına çağrı. Sahte öneri gösterilmez. */
function Invite() {
  const t = useTranslations("Home.forYou");
  return (
    <section aria-labelledby="home-for-you-title" className="home-reveal rounded-panel border border-border bg-surface p-6 sm:p-8">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div className="max-w-xl">
          <h2 id="home-for-you-title" className="flex items-center gap-2 font-display text-2xl font-semibold text-text-primary sm:text-3xl">
            <Icon name="sparkles" className="size-6 shrink-0 text-brand-text" />
            {t("title")}
          </h2>
          <p className="mt-2 text-text-secondary">{t("inviteLead")}</p>
        </div>
        <Link href="/for-you/games" className={buttonClass("primary", "md")}>
          {t("inviteAction")}
        </Link>
      </div>
    </section>
  );
}

/**
 * Girişli kullanıcıya "Sana özel" şeridi: son kayıtlı öneri çalışmasındaki oyunlar. Kayıtlı öneri yoksa davet kartı,
 * istek başarısızsa bölüm gizlenir.
 */
export function HomeForYou() {
  const t = useTranslations("Home.forYou");
  const state = useHomeForYou();
  if (state.status === "failed") return null;
  if (state.status === "invite") return <Invite />;
  const strip: StripProps = {
    titleId: "home-for-you-title",
    title: t("title"),
    lead: t("lead"),
    allHref: "/for-you/games",
    allLabel: t("all"),
    listLabel: t("list"),
    previousLabel: t("previous"),
    nextLabel: t("next")
  };
  return state.status === "loading" ? <HomeStrip {...strip} loading /> : <Strip gameIds={state.gameIds} strip={strip} />;
}
