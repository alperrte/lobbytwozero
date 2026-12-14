"use client";

import { useEffect, useState } from "react";
import { useTranslations } from "next-intl";
import { Icon } from "@/shared/components/ui/icons";
import { iconButtonClass } from "@/shared/components/ui/styles";
import { MessagingProvider, useMessaging } from "../hooks/use-messaging";
import { PeopleProvider, usePeople } from "../hooks/use-people";
import { undockChat, type DockedChat } from "../services/dock-store";
import { UnreadBadge } from "./message-parts";
import { ThreadView } from "./thread-view";

export function DockPanels({ meId, chats }: Readonly<{ meId: string; chats: DockedChat[] }>) {
  return (
    <PeopleProvider>
      <MessagingProvider meId={meId}>
        <Dock chats={chats} />
      </MessagingProvider>
    </PeopleProvider>
  );
}

/** Aynı anda tek küçük pencere açıktır; diğerleri çubukta bekler. Açık pencerenin sohbeti okundu sayılır. */
function Dock({ chats }: Readonly<{ chats: DockedChat[] }>) {
  const t = useTranslations("Messaging");
  const { state, setActive } = useMessaging();
  const { meId } = state;
  const [openId, setOpenId] = useState<string | null>(null);
  const expanded = chats.some((chat) => chat.id === openId) ? openId : null;
  const person = usePeople(state.conversations.flatMap((item) => (item.peerUserId ? [item.peerUserId] : [])));

  useEffect(() => {
    setActive(expanded);
    // `setActive` sağlayıcıda her çizimde yenidir; yalnız açık pencere değişince bildirilir.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [expanded]);

  return (
    <div className="ltz-rounded pointer-events-none fixed bottom-0 end-4 z-40 hidden items-end gap-3 lg:flex">
      {chats.map((chat) => {
        if (chat.id === expanded) {
          return (
            <div key={chat.id} className="pointer-events-auto mb-2 flex h-[30rem] max-h-[calc(100dvh-6rem)] w-[23rem] flex-col shadow-popover">
              <ThreadView
                conversationId={chat.id}
                onBack={() => setOpenId(null)}
                onLeft={() => undockChat(meId, chat.id)}
                onMinimize={() => setOpenId(null)}
                onClose={() => undockChat(meId, chat.id)}
              />
            </div>
          );
        }
        const summary = state.conversations.find((item) => item.id === chat.id);
        const title = summary?.type === "GROUP" ? summary.title ?? chat.title : summary?.peerUserId ? person(summary.peerUserId).name : chat.title;
        const unread = summary?.unreadCount ?? 0;
        return (
          <div key={chat.id} className="pointer-events-auto flex w-56 items-center gap-1 rounded-t-panel border border-b-0 border-border bg-surface ps-3 shadow-popover">
            <button
              type="button"
              onClick={() => setOpenId(chat.id)}
              aria-label={t("window.openNamed", { name: title, count: unread })}
              className="flex min-h-11 min-w-0 flex-1 items-center gap-2 text-start focus-visible:outline-2 focus-visible:outline-focus"
            >
              <Icon name="message" className="size-4 shrink-0 text-text-secondary" />
              <span className="truncate text-sm font-semibold">{title}</span>
              <UnreadBadge count={unread} label={t("list.unread", { count: unread >= 100 ? "99+" : unread })} />
            </button>
            <button type="button" onClick={() => undockChat(meId, chat.id)} aria-label={t("window.closeNamed", { name: title })} className={iconButtonClass}>
              <Icon name="close" className="size-4" />
            </button>
          </div>
        );
      })}
    </div>
  );
}
