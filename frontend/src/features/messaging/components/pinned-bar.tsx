"use client";

import { useTranslations } from "next-intl";
import { Icon } from "@/shared/components/ui/icons";
import { iconButtonClass } from "@/shared/components/ui/styles";
import type { PersonView } from "../hooks/use-people";
import type { Message } from "../types/messaging.types";
import { useMessageSnippet } from "./message-parts";

type PinnedBarProps = {
  messages: Message[];
  meId: string;
  person: (id: string) => PersonView;
  onJump: (messageId: string) => void;
  onUnpin: (message: Message) => void;
};

/** Sohbetin sabit mesajları (en fazla üç, sohbete ortak): tıklayınca mesaja gider, herkes kaldırabilir. */
export function PinnedBar({ messages, meId, person, onJump, onUnpin }: Readonly<PinnedBarProps>) {
  const t = useTranslations("Messaging");
  const snippet = useMessageSnippet();
  if (messages.length === 0) return null;
  return (
    <ul aria-label={t("pins.title")} className="border-b border-border bg-surface-elevated/60 px-3 py-1 sm:px-4">
      {messages.map((message) => {
        const name = message.senderId === meId ? t("list.you") : person(message.senderId).name;
        return (
          <li key={message.id} className="flex items-center gap-2">
            <Icon name="pin" className="size-3.5 shrink-0 text-brand-text" />
            <button
              type="button"
              onClick={() => onJump(message.id)}
              className="min-w-0 flex-1 truncate rounded-control py-1 text-start text-sm text-text-secondary hover:text-text-primary focus-visible:outline-2 focus-visible:outline-focus"
            >
              <span className="font-semibold text-text-primary">{name}: </span>
              {snippet(message)}
            </button>
            <button type="button" onClick={() => onUnpin(message)} aria-label={t("pins.unpin")} className={iconButtonClass}>
              <Icon name="close" className="size-4" />
            </button>
          </li>
        );
      })}
    </ul>
  );
}
