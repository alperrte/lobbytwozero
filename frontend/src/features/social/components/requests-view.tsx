"use client";

import { useTranslations } from "next-intl";
import { Icon, type IconName } from "@/shared/components/ui/icons";
import { useIncomingRequests, useOutgoingRequests } from "../hooks/use-social-data";
import { SOCIAL_FETCH_SIZE, useNumberedPages } from "../hooks/use-numbered-pages";
import type { PagedList } from "../hooks/use-paged-social-list";
import type { FriendRequestView } from "../types/social.types";
import { EmptyState, ErrorState, ListSkeleton } from "./list-states";
import { RequestList } from "./request-list";
import { PrivacyCard } from "./side-panels";
import { SocialPage } from "./social-page";
import { SocialPager } from "./social-pager";

/** Gelen İstekler sekmesi. */
export function RequestsView() {
  const t = useTranslations("Social");
  const incoming = useIncomingRequests(SOCIAL_FETCH_SIZE);
  return (
    <SocialPage
      section="incoming"
      title={t("hero.requestsTitle")}
      asideLabel={t("privacy.title")}
      aside={<PrivacyCard />}
    >
      <RequestSection
        icon="userPlus"
        title={t("requests.incomingTitle")}
        list={incoming}
        direction="incoming"
        listLabel={t("requests.incomingListLabel")}
        emptyTitle={t("requests.incomingEmptyTitle")}
        emptyBody={t("requests.incomingEmptyBody")}
      />
    </SocialPage>
  );
}

/** Gönderilenler sekmesi: yanıt bekleyen tüm istekler, iptal edilebilir. */
export function SentRequestsView() {
  const t = useTranslations("Social");
  const outgoing = useOutgoingRequests(SOCIAL_FETCH_SIZE);
  return (
    <SocialPage
      section="sent"
      title={t("hero.sentTitle")}
      asideLabel={t("privacy.title")}
      aside={<PrivacyCard />}
    >
      <RequestSection
        icon="send"
        title={t("requests.sentTitle")}
        list={outgoing}
        direction="outgoing"
        listLabel={t("requests.sentListLabel")}
        emptyTitle={t("requests.sentEmptyTitle")}
        emptyBody={t("requests.sentEmptyBody")}
      />
    </SocialPage>
  );
}

type RequestSectionProps = {
  icon: IconName;
  title: string;
  list: PagedList<FriendRequestView>;
  direction: "incoming" | "outgoing";
  listLabel: string;
  emptyTitle: string;
  emptyBody: string;
};

function RequestSection({ icon, title, list, direction, listLabel, emptyTitle, emptyBody }: RequestSectionProps) {
  const t = useTranslations("Social");
  const headingId = `social-${direction}-title`;
  const paging = useNumberedPages(list, list.items);
  return (
    <section aria-labelledby={headingId} className="space-y-3 rounded-panel border border-border bg-surface/60 p-3 sm:p-4">
      <h2 id={headingId} className="flex items-center gap-2.5 px-1 font-display text-xl font-semibold">
        <Icon name={icon} className="size-5 text-brand-text" />
        {title}
        {!list.loading && list.items.length > 0 ? (
          <span className="inline-flex h-6 min-w-6 items-center justify-center rounded-full bg-primary px-1.5 font-sans text-xs font-bold text-primary-foreground tabular-nums">
            {list.items.length}
            {list.hasMore ? "+" : ""}
          </span>
        ) : null}
      </h2>
      {list.loading ? (
        <ListSkeleton variant="rows" count={3} />
      ) : list.error && list.items.length === 0 ? (
        <ErrorState error={list.error} onRetry={list.retry} />
      ) : list.items.length === 0 ? (
        <EmptyState icon={icon} title={emptyTitle} body={emptyBody} />
      ) : (
        <>
          <RequestList views={paging.visible} direction={direction} label={listLabel} />
          <SocialPager list={list} count={paging.count} page={paging.page} pageCount={paging.pageCount} onChange={paging.setPage} retryLabel={t("requests.loadMore")} />
        </>
      )}
    </section>
  );
}
