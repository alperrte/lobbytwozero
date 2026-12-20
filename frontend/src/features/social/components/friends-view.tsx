"use client";

import { panelSurfaceClass } from "@/shared/components/ui/styles";
import { useState } from "react";
import { useLocale, useTranslations } from "next-intl";
import { FriendSuggestions } from "@/features/recommendation";
import { buttonClass } from "@/shared/components/ui/button-styles";
import { Icon } from "@/shared/components/ui/icons";
import { SearchField } from "@/shared/components/ui/search-field";
import { useFriendPresence } from "../hooks/use-friend-presence";
import { SOCIAL_FETCH_SIZE, useNumberedPages } from "../hooks/use-numbered-pages";
import type { PagedList } from "../hooks/use-paged-social-list";
import { useFriends } from "../hooks/use-social-data";
import type { FriendView } from "../types/social.types";
import { FriendCard, type FriendIntent } from "./friend-card";
import { EmptyState, ErrorState, ListSkeleton } from "./list-states";
import { PersonActionDialog, type PersonAction } from "./person-action-dialog";
import { SocialPage, useOpenAddFriend } from "./social-page";
import { SocialPager } from "./social-pager";

function matches(view: FriendView, query: string, locale: string): boolean {
  if (!query) {
    return true;
  }
  const needle = query.toLocaleLowerCase(locale);
  return [view.profile.displayName, view.profile.username].some(
    (value) => value?.toLocaleLowerCase(locale).includes(needle) ?? false
  );
}

export function FriendsView() {
  const t = useTranslations("Social");
  return (
    <SocialPage
      section="friends"
      title={t("hero.friendsTitle")}
      asideLabel={t("friends.asideLabel")}
      aside={<FriendSuggestions compact />}
    >
      <FriendsList />
    </SocialPage>
  );
}

function FriendsList() {
  const t = useTranslations("Social");
  const locale = useLocale();
  const friends = useFriends(SOCIAL_FETCH_SIZE);
  const [query, setQuery] = useState("");
  const [action, setAction] = useState<PersonAction | null>(null);

  // Durum tüm arkadaşlar için sorulur: başka sayfadaki çevrimiçi arkadaş da listenin başına gelebilsin.
  const online = useFriendPresence(friends.items.map((view) => view.friend.friendId));
  const isOnline = (view: FriendView) => Number(online?.has(view.friend.friendId) ?? false);
  // Sıralama kararlıdır: her grup kendi içinde sunucunun sırasını korur.
  const shown = friends.items
    .filter((view) => matches(view, query.trim(), locale))
    .sort((a, b) => isOnline(b) - isOnline(a));
  const paging = useNumberedPages(friends, shown);
  // Arama istemcidedir (serviste arama ucu yoktur); liste sonuna kadar yüklendiği için tüm arkadaşlarda çalışır.

  return (
    <section aria-label={t("friends.listLabel")} className="space-y-4">
      <div className={`${panelSurfaceClass} p-3`}>
        <SearchField
          label={t("friends.searchLabel")}
          placeholder={t("friends.searchPlaceholder")}
          value={query}
          maxLength={64}
          onChange={(event) => {
            setQuery(event.target.value);
            paging.setPage(1);
          }}
        />
      </div>

      <FriendsResults
        friends={friends}
        shown={paging.visible}
        online={online}
        locked={action !== null}
        onIntent={(intent, view) => setAction({ kind: intent, person: view })}
      />

      <SocialPager list={friends} count={paging.count} page={paging.page} pageCount={paging.pageCount} onChange={paging.setPage} retryLabel={t("friends.loadMore")} />

      <PersonActionDialog action={action} onClose={() => setAction(null)} />
    </section>
  );
}

/** Liste gövdesi: yükleniyor → hata → hiç arkadaş yok → eşleşme yok → kartlar. */
function FriendsResults({
  friends,
  shown,
  online,
  locked,
  onIntent
}: Readonly<{
  friends: PagedList<FriendView>;
  shown: readonly FriendView[];
  online: ReadonlySet<string> | null;
  locked: boolean;
  onIntent: (intent: FriendIntent, view: FriendView) => void;
}>) {
  const t = useTranslations("Social");
  const openAddFriend = useOpenAddFriend();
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
          <button type="button" onClick={openAddFriend} className={buttonClass("primary")}>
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
    // Sütun sayısı ekran değil liste genişliğine bağlıdır (geniş ekranda satıra 4 kart).
    <ul className="grid grid-cols-[repeat(auto-fill,minmax(min(100%,11rem),1fr))] gap-4">
      {shown.map((view) => (
        <li key={view.friend.friendId} className="flex">
          <FriendCard view={view} online={online?.has(view.friend.friendId)} onIntent={onIntent} disabled={locked} />
        </li>
      ))}
    </ul>
  );
}
