"use client";

import { useState } from "react";
import { useLocale, useTranslations } from "next-intl";
import { FriendSuggestions } from "@/features/recommendation";
import { buttonClass } from "@/shared/components/ui/button-styles";
import { Icon } from "@/shared/components/ui/icons";
import { SearchField } from "@/shared/components/ui/search-field";
import type { PagedList } from "../hooks/use-paged-social-list";
import { useFriends, useSocialCounts } from "../hooks/use-social-data";
import type { FriendView } from "../types/social.types";
import { ADD_BY_CODE_INPUT_ID } from "./add-by-code-form";
import { FriendCard, type FriendIntent } from "./friend-card";
import { EmptyState, ErrorState, ListSkeleton, LoadMore } from "./list-states";
import { PersonActionDialog, type PersonAction } from "./person-action-dialog";
import { IncomingRequestsPanel, InviteAndAddPanel } from "./side-panels";
import { SocialPage } from "./social-page";

function matches(view: FriendView, query: string, locale: string): boolean {
  if (!query) {
    return true;
  }
  const needle = query.toLocaleLowerCase(locale);
  return [view.profile.displayName, view.profile.username].some(
    (value) => value?.toLocaleLowerCase(locale).includes(needle) ?? false
  );
}

/** Hero'daki "Arkadaş Ekle": kodla ekleme alanına kaydırır ve odaklar (ayrı bir pencere açmaz). */
function focusAddByCode() {
  const input = document.getElementById(ADD_BY_CODE_INPUT_ID);
  if (input instanceof HTMLInputElement) {
    input.scrollIntoView({ block: "center", behavior: window.matchMedia("(prefers-reduced-motion: reduce)").matches ? "auto" : "smooth" });
    input.focus({ preventScroll: true });
  }
}

export function FriendsView() {
  const t = useTranslations("Social");
  return (
    <SocialPage
      section="friends"
      icon="users"
      title={t("hero.friendsTitle")}
      subtitle={t("hero.friendsSubtitle")}
      heroAction={
        <button type="button" onClick={focusAddByCode} className={buttonClass("primary", "md", "h-11 px-5 text-base")}>
          <Icon name="userPlus" className="size-5" />
          {t("hero.addFriend")}
        </button>
      }
      asideLabel={t("hero.addFriend")}
      aside={
        <>
          <IncomingRequestsPanel />
          <InviteAndAddPanel />
          <FriendSuggestions compact />
        </>
      }
    >
      <FriendsList />
    </SocialPage>
  );
}

function FriendsList() {
  const t = useTranslations("Social");
  const locale = useLocale();
  const friends = useFriends();
  const counts = useSocialCounts();
  const [query, setQuery] = useState("");
  const [action, setAction] = useState<PersonAction | null>(null);

  const shown = friends.items.filter((view) => matches(view, query.trim(), locale));
  // Arama istemcide, yalnız yüklenmiş sayfalarda çalışır (serviste arama ucu yoktur); eksik kalan varsa söylenir.
  const partial = query.trim() !== "" && friends.hasMore && !friends.loading;
  const friendsCount = counts.data?.friends;
  const overflow = friendsCount?.more ? "+" : "";
  const total = friendsCount ? `${friendsCount.count}${overflow}` : String(friends.items.length);

  return (
    <section aria-label={t("friends.listLabel")} className="space-y-4">
      <div className="rounded-panel border border-border bg-surface p-3">
        <SearchField
          label={t("friends.searchLabel")}
          placeholder={t("friends.searchPlaceholder")}
          value={query}
          maxLength={64}
          onChange={(event) => setQuery(event.target.value)}
        />
      </div>

      {partial ? (
        <output className="flex items-start gap-2 px-1 text-sm text-text-secondary">
          <Icon name="info" className="mt-0.5 size-4 shrink-0" />
          {t("friends.partialResults", { loaded: friends.items.length })}
        </output>
      ) : null}

      <FriendsResults
        friends={friends}
        shown={shown}
        locked={action !== null}
        onIntent={(intent, view) => setAction({ kind: intent, person: view })}
      />

      {!friends.loading && friends.items.length > 0 ? (
        <div className="flex flex-col items-center justify-between gap-3 sm:flex-row">
          <p className="text-sm text-text-secondary" aria-live="polite">
            {t("friends.showing", { shown: shown.length, total })}
          </p>
          {friends.hasMore ? (
            <LoadMore
              label={t("friends.loadMore")}
              loading={friends.loadingMore}
              failed={Boolean(friends.loadMoreError)}
              onLoad={friends.loadMore}
            />
          ) : null}
        </div>
      ) : null}

      <PersonActionDialog action={action} onClose={() => setAction(null)} />
    </section>
  );
}

/** Liste gövdesi: yükleniyor → hata → hiç arkadaş yok → eşleşme yok → kartlar. */
function FriendsResults({
  friends,
  shown,
  locked,
  onIntent
}: Readonly<{
  friends: PagedList<FriendView>;
  shown: readonly FriendView[];
  locked: boolean;
  onIntent: (intent: FriendIntent, view: FriendView) => void;
}>) {
  const t = useTranslations("Social");
  if (friends.loading) {
    return <ListSkeleton variant="cards" count={4} />;
  }
  if (friends.error && friends.items.length === 0) {
    return <ErrorState error={friends.error} onRetry={friends.retry} />;
  }
  if (friends.items.length === 0) {
    return (
      <EmptyState
        icon="users"
        title={t("friends.emptyTitle")}
        body={t("friends.emptyBody")}
        action={
          <button type="button" onClick={focusAddByCode} className={buttonClass("primary")}>
            <Icon name="userPlus" className="size-4" />
            {t("hero.addFriend")}
          </button>
        }
      />
    );
  }
  if (shown.length === 0) {
    return <EmptyState icon="search" title={t("friends.noMatchTitle")} body={t("friends.noMatchBody")} />;
  }
  return (
    // Sütun sayısı ekran değil liste genişliğine bağlıdır: kart 18rem'den daralırsa ad kesilir.
    <ul className="grid grid-cols-[repeat(auto-fill,minmax(min(100%,18rem),1fr))] gap-4">
      {shown.map((view) => (
        <li key={view.friend.friendId} className="flex">
          <FriendCard view={view} onIntent={onIntent} disabled={locked} />
        </li>
      ))}
    </ul>
  );
}
