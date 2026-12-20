"use client";

import type { ComponentProps } from "react";
import { useState } from "react";
import { useLocale, useTranslations } from "next-intl";
import { useSession } from "@/features/auth";
import type { ContentLocale } from "@/features/content/types/content.types";
import { Icon, type IconName } from "@/shared/components/ui/icons";
import { Link } from "@/shared/lib/i18n/navigation";
import { cn } from "@/shared/utils/cn";
import { useHomeFeed } from "../hooks/use-home-feed";
import type { FeedItem, FeedKind } from "../services/home-feed";
import { relativeTime } from "../services/relative-time";

type Href = ComponentProps<typeof Link>["href"];

const icons: Record<FeedKind, IconName> = { post: "message", news: "newspaper", event: "calendar", listing: "users", deal: "tag" };
const order: readonly FeedKind[] = ["post", "news", "event", "listing", "deal"];

function hrefOf(item: FeedItem): Href {
  switch (item.kind) {
    case "post":
      return { pathname: "/community/posts/[postId]", params: { postId: item.id } };
    case "news":
      return { pathname: "/community/news/[contentId]", params: { contentId: item.id } };
    case "event":
      return { pathname: "/events/[eventId]", params: { eventId: item.id } };
    case "deal":
      return { pathname: "/hardware/campaigns/[dealId]", params: { dealId: item.id } };
    case "listing":
      return "/find-team";
  }
}

/**
 * Girişli ve misafir ana sayfasının yan akışı: topluluk gönderileri, haberler ve (yalnız girişliye) etkinlik, takım ilanı ve
 * donanım fırsatları tek listede. Kaynaklar bağımsızdır; hatalı ya da boş kaynak düşer. Veri uydurulmaz, boşsa açıklanır.
 */
export function HomeFeed() {
  const t = useTranslations("Home.feed");
  const locale = useLocale();
  const session = useSession();
  const member = session.status === "authenticated";
  const feed = useHomeFeed(member, locale as ContentLocale, session.status !== "loading");
  const [selected, setSelected] = useState<"all" | FeedKind>("all");

  const present = order.filter((kind) => feed.items.some((item) => item.kind === kind));
  const active = selected !== "all" && present.includes(selected) ? selected : "all";
  const visible = active === "all" ? feed.items : feed.items.filter((item) => item.kind === active);

  return (
    <aside aria-labelledby="home-feed-title" className="flex min-w-0 flex-col rounded-panel border border-border bg-surface lg:sticky lg:top-24 lg:max-h-[calc(100dvh-7rem)]">
      <div className="border-b border-border p-4">
        <h2 id="home-feed-title" className="flex items-center gap-2 font-display text-lg font-semibold text-text-primary">
          <span aria-hidden="true" className="size-2.5 rounded-full bg-success motion-safe:animate-pulse" />
          {t("title")}
        </h2>
        <p className="mt-1 text-sm text-text-secondary">{t("lead")}</p>
        {present.length > 1 ? (
          <div role="group" aria-label={t("filters")} className="mt-3 flex flex-wrap gap-1.5">
            {(["all", ...present] as const).map((kind) => (
              <button
                key={kind}
                type="button"
                aria-pressed={active === kind}
                onClick={() => setSelected(kind)}
                className={cn(
                  "min-h-8 rounded-full border px-3 text-xs font-semibold transition-colors focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus",
                  active === kind ? "border-primary bg-primary text-primary-foreground" : "border-border bg-surface-elevated text-text-secondary hover:border-primary/60 hover:text-text-primary"
                )}
              >
                {t(`kinds.${kind}`)}
              </button>
            ))}
          </div>
        ) : null}
      </div>

      <div className="min-h-0 flex-1 overflow-y-auto">
        {feed.loading ? (
          <ul aria-label={t("loading")} className="divide-y divide-border">
            {Array.from({ length: 5 }, (_, index) => (
              <li key={index} aria-hidden="true" className="flex gap-3 p-4">
                <div className="size-10 shrink-0 rounded-control bg-surface-elevated motion-safe:animate-pulse" />
                <div className="flex-1 space-y-2">
                  <div className="h-4 w-11/12 rounded-control bg-surface-elevated motion-safe:animate-pulse" />
                  <div className="h-3 w-1/3 rounded-control bg-surface-elevated motion-safe:animate-pulse" />
                </div>
              </li>
            ))}
          </ul>
        ) : visible.length === 0 ? (
          <div className="p-5 text-sm text-text-secondary">
            <p className="font-semibold text-text-primary">{t("emptyTitle")}</p>
            <p className="mt-1">{t("emptyBody")}</p>
            <Link href="/community" className="mt-3 inline-flex min-h-10 items-center font-semibold text-brand-text hover:underline">
              {t("emptyAction")}
            </Link>
          </div>
        ) : (
          <ul className="divide-y divide-border">
            {visible.map((item) => (
              <li key={`${item.kind}:${item.id}`}>
                <Link href={hrefOf(item)} className="flex gap-3 p-4 transition-colors hover:bg-surface-elevated focus-visible:outline-2 focus-visible:-outline-offset-2 focus-visible:outline-focus">
                  <span className="inline-flex size-10 shrink-0 items-center justify-center rounded-control bg-surface-elevated text-brand-text">
                    <Icon name={icons[item.kind]} className="size-5" />
                  </span>
                  <span className="min-w-0 flex-1">
                    <span className="line-clamp-2 block text-sm font-semibold text-text-primary [overflow-wrap:anywhere]">{item.title}</span>
                    <span className="mt-1 flex flex-wrap items-center gap-x-2 text-xs text-text-secondary">
                      <span className="font-semibold text-brand-text">{t(`kinds.${item.kind}`)}</span>
                      {item.kind === "listing" && item.players !== undefined ? <span>{t("looking", { count: item.players })}</span> : null}
                      {item.price ? <span>{item.price}</span> : null}
                      <time dateTime={item.at}>{relativeTime(item.at, locale, feed.loadedAt)}</time>
                    </span>
                  </span>
                </Link>
              </li>
            ))}
          </ul>
        )}
      </div>

      {session.status === "guest" ? (
        <p className="border-t border-border p-4 text-sm text-text-secondary">
          {t("guestHint")}{" "}
          <Link href="/login" className="font-semibold text-brand-text hover:underline">
            {t("login")}
          </Link>
        </p>
      ) : null}
    </aside>
  );
}
