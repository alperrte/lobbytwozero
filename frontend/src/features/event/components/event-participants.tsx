"use client";

import { useState } from "react";
import { useTranslations } from "next-intl";
import { Avatar } from "@/shared/components/ui/avatar";
import { buttonClass } from "@/shared/components/ui/button-styles";
import { Icon } from "@/shared/components/ui/icons";
import { Link } from "@/shared/lib/i18n/navigation";
import { cn } from "@/shared/utils/cn";
import { useUsers, type Lookup } from "../hooks/use-directory";
import { usePaged } from "../hooks/use-paged";
import { fetchParticipants } from "../services/event-api";
import { statusOf } from "../services/event-errors";
import type { Participant, UserCard } from "../types/event.types";
import { ErrorState, LoadMore, PersonLine, SectionHeading, focusRing, panel, useDates, useUserLabel } from "./event-ui";

const AVATAR_LIMIT = 15;

/**
 * Katılımcılar (EVT-12): gerçek profil avatarları ızgarada, "Tümünü gör" ile ad ve kayıt tarihli liste. Sunucu listeyi yalnız
 * düzenleyiciye, geçerli kaydı olanlara ve `MODERATOR`/`ADMIN`'e açar; diğerleri için istek atılmaz ve neden yazılır. Adlar User
 * toplu ucuyla sayfa başına tek istekte çözülür; çözülemeyen kişi "bilinmeyen" görünür.
 */
export function EventParticipants({ eventId, allowed, revision }: { eventId: string; allowed: boolean; revision: number }) {
  const t = useTranslations("Event.participants");
  const dates = useDates();
  const [expanded, setExpanded] = useState(false);
  const list = usePaged<Participant>(allowed ? `participants:${eventId}:${revision}` : null, (item) => item.userId, (page, signal) => fetchParticipants(eventId, page, signal));
  const users = useUsers(list.items.map((item) => item.userId));
  const ready = allowed && !list.loading && !list.error;
  const hidden = Math.max(0, list.totalItems - AVATAR_LIMIT);

  return (
    <section aria-labelledby="event-participants" className={cn(panel, "p-4 sm:p-5")}>
      <SectionHeading
        id="event-participants"
        icon="users"
        title={ready ? t("titleCount", { count: list.totalItems }) : t("title")}
        action={
          ready && list.items.length > 0 ? (
            <button type="button" className={buttonClass("ghost", "sm", "text-brand-text")} aria-expanded={expanded} onClick={() => setExpanded(!expanded)}>
              {expanded ? t("showLess") : t("showAll")}
              <Icon name="chevron" className={cn("size-4", expanded ? "rotate-180" : "-rotate-90")} />
            </button>
          ) : null
        }
      />
      {!allowed ? (
        <p className="text-sm text-text-secondary">{t("restricted")}</p>
      ) : list.loading ? (
        <div role="status" className="flex flex-wrap gap-2.5 motion-safe:animate-pulse">
          <span className="sr-only">{t("loading")}</span>
          {Array.from({ length: 6 }, (_, index) => (
            <div key={index} aria-hidden="true" className="size-11 rounded-full bg-surface-elevated" />
          ))}
        </div>
      ) : list.error ? (
        statusOf(list.error) === 403 ? <p className="text-sm text-text-secondary">{t("restricted")}</p> : <ErrorState error={list.error} retry={list.reload} operation="participants" title={t("errorTitle")} inline />
      ) : list.items.length === 0 ? (
        <p className="text-sm text-text-secondary">{t("empty")}</p>
      ) : expanded ? (
        <>
          <ul className="space-y-3">
            {list.items.map((item) => (
              <li key={item.userId}>
                <PersonLine userId={item.userId} lookup={users(item.userId)} meta={<time dateTime={item.joinedAt}>{t("joinedAt", { date: dates.date(item.joinedAt) })}</time>} />
              </li>
            ))}
          </ul>
          <LoadMore hasMore={list.hasMore} loading={list.loadingMore} error={list.moreError} onMore={list.loadMore} operation="participants" />
        </>
      ) : (
        <ul className="flex flex-wrap gap-2.5">
          {list.items.slice(0, AVATAR_LIMIT).map((item) => (
            <li key={item.userId}>
              <AvatarLink userId={item.userId} lookup={users(item.userId)} />
            </li>
          ))}
          {hidden > 0 ? (
            <li>
              <button
                type="button"
                onClick={() => setExpanded(true)}
                className={cn("flex size-11 items-center justify-center rounded-full border border-primary/50 bg-surface-elevated text-xs font-semibold text-text-primary tabular-nums", focusRing)}
                aria-label={t("more", { count: hidden })}
              >
                +{hidden}
              </button>
            </li>
          ) : null}
        </ul>
      )}
    </section>
  );
}

/** Avatar: profil bağlantısı yalnız çözülen kişide; erişilebilir ad kişinin adıdır. */
function AvatarLink({ userId, lookup }: { userId: string; lookup: Lookup<UserCard> }) {
  const label = useUserLabel()(lookup);
  const avatar = <Avatar seed={userId} imageUrl={lookup.state === "found" ? lookup.value.avatarUrl : null} size="sm" className="size-11 ring-2 ring-primary/45 ring-offset-2 ring-offset-surface" />;
  if (lookup.state !== "found") {
    return (
      <span title={label} className="block rounded-full">
        {avatar}
        <span className="sr-only">{label}</span>
      </span>
    );
  }
  return (
    <Link href={{ pathname: "/players/[userId]", params: { userId } }} title={label} aria-label={label} className={cn("block rounded-full", focusRing)}>
      {avatar}
    </Link>
  );
}
