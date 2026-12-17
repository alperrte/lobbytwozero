"use client";

import { useEffect, useRef, useState, type ReactNode } from "react";
import { useFormatter, useTranslations } from "next-intl";
import { Avatar } from "@/shared/components/ui/avatar";
import { buttonClass } from "@/shared/components/ui/button-styles";
import { ConfirmDialog } from "@/shared/components/ui/confirm-dialog";
import { Icon } from "@/shared/components/ui/icons";
import { SearchField } from "@/shared/components/ui/search-field";
import { iconButtonClass } from "@/shared/components/ui/styles";
import { cn } from "@/shared/utils/cn";
import { useMessaging } from "../hooks/use-messaging";
import { usePeople, type PersonView } from "../hooks/use-people";
import { messagingErrorKey } from "../services/messaging-errors";
import type { Conversation, ConversationId, MediaKind, Message, MessagePage } from "../types/messaging.types";
import { BlockToggle } from "./block-toggle";
import { GroupMembers } from "./conversation-dialogs";
import { isSafeGifUrl } from "./gif-picker";
import { ImageViewer } from "./image-viewer";
import { attachmentSrc } from "./message-bubble";
import { useMessageSnippet } from "./message-parts";
import { ProfileLink } from "./profile-link";
import { VoicePlayer } from "./voice-player";

const SEARCH_DELAY_MS = 300;
const MIN_SEARCH_LENGTH = 2;

type ConversationDetailsProps = {
  conversationId: ConversationId;
  type: Conversation["type"];
  title: string;
  peer: PersonView | null;
  muted: boolean;
  pins: Message[];
  onJump: (message: Message) => void;
  onClose: () => void;
  onLeft: () => void;
};

/**
 * Sohbet ayrıntıları paneli: kişi ya da grup üyeleri, sessize alma, sohbette arama, sabit mesajlar, medya ve sohbeti
 * silme. Mesaj alanının tamamını kaplar.
 */
export function ConversationDetails({ conversationId, type, title, peer, muted, pins, onJump, onClose, onLeft }: ConversationDetailsProps) {
  const t = useTranslations("Messaging");
  const { muteConversation, clearConversation } = useMessaging();
  const [error, setError] = useState<string | null>(null);
  const [confirming, setConfirming] = useState(false);
  const [busy, setBusy] = useState(false);
  const closeRef = useRef<HTMLButtonElement>(null);

  useEffect(() => closeRef.current?.focus(), []);

  async function run(task: () => Promise<void>) {
    setBusy(true);
    setError(null);
    try {
      await task();
      return true;
    } catch (cause) {
      setError(t(`errors.${messagingErrorKey(cause)}`));
      return false;
    } finally {
      setBusy(false);
    }
  }

  return (
    <aside
      aria-label={t("details.title")}
      onKeyDown={(event) => {
        if (event.key === "Escape" && !confirming && !(event.target as HTMLElement).closest('[role="dialog"]')) onClose();
      }}
      className="absolute inset-0 z-20 flex min-h-0 flex-col overflow-hidden rounded-panel border border-border bg-surface"
    >
      <header className="flex items-center gap-2 border-b border-border px-3 py-2.5">
        <button ref={closeRef} type="button" onClick={onClose} aria-label={t("details.back")} title={t("details.back")} className={iconButtonClass}>
          <Icon name="arrowLeft" />
        </button>
        <h2 className="font-display text-lg font-semibold">{t("details.title")}</h2>
      </header>

      <div className="min-h-0 flex-1 overflow-y-auto p-4 [scrollbar-width:thin]">
      <div className="mx-auto max-w-xl space-y-5">
        <div className="flex flex-col items-center gap-2 text-center">
          {type === "GROUP" ? (
            <span className="inline-flex size-16 items-center justify-center rounded-full bg-primary/12 text-brand-text ring-1 ring-primary/40">
              <Icon name="users" className="size-7" />
            </span>
          ) : (
            <Avatar seed={peer?.userId ?? conversationId} imageUrl={peer?.avatarUrl} name={peer?.name} />
          )}
          <div className="max-w-full">
            <p className="truncate font-display text-lg font-semibold">
              {type === "DIRECT" && peer ? <ProfileLink person={peer}>{title}</ProfileLink> : title}
            </p>
            {type === "DIRECT" && peer?.handle ? <p className="truncate text-xs text-text-secondary">{peer.handle}</p> : null}
          </div>
          <button
            type="button"
            disabled={busy}
            onClick={() => void run(() => muteConversation(conversationId, !muted))}
            className={buttonClass("secondary", "sm")}
          >
            <Icon name="bell" className="size-4" />
            {muted ? t("details.unmute") : t("details.mute")}
          </button>
          {muted ? <p className="text-xs text-text-secondary">{t("details.mutedHint")}</p> : null}
        </div>

        <ConversationSearch conversationId={conversationId} onJump={onJump} />

        {type === "GROUP" ? <GroupMembers conversationId={conversationId} onLeft={onLeft} /> : null}

        <Section title={t("details.pins")}>
          {pins.length === 0 ? (
            <p className="text-sm text-text-secondary">{t("details.noPins")}</p>
          ) : (
            <MessageResults messages={pins} onJump={onJump} />
          )}
        </Section>

        <ConversationMedia conversationId={conversationId} />

        {error ? <p role="alert" className="text-sm text-brand-text">{error}</p> : null}

        <div className="space-y-2 border-t border-border pt-4">
          {/* Escape önce onay penceresini kapatır, paneli değil. */}
          {type === "DIRECT" && peer && !peer.deleted ? <BlockToggle userId={peer.userId} name={peer.name} /> : null}
          <button type="button" onClick={() => setConfirming(true)} className={buttonClass("secondary", "md", "w-full text-brand-text")}>
            <Icon name="trash" className="size-4" />
            {t("details.delete")}
          </button>
        </div>
      </div>
      </div>

      {confirming ? (
        <ConfirmDialog
          title={t("details.deleteTitle")}
          description={t("details.deleteBody")}
          confirmLabel={t("details.deleteConfirm")}
          cancelLabel={t("dialog.cancel")}
          tone="danger"
          busy={busy}
          onConfirm={() =>
            void run(() => clearConversation(conversationId)).then((done) => {
              setConfirming(false);
              if (done) onLeft();
            })
          }
          onCancel={() => setConfirming(false)}
        />
      ) : null}
    </aside>
  );
}

function Section({ title, children }: Readonly<{ title: string; children: ReactNode }>) {
  return (
    <section className="space-y-2">
      <h3 className="text-sm font-semibold text-text-secondary">{title}</h3>
      {children}
    </section>
  );
}

function MessageResults({ messages, onJump }: Readonly<{ messages: Message[]; onJump: (message: Message) => void }>) {
  const format = useFormatter();
  const snippet = useMessageSnippet();
  const person = usePeople(messages.map((message) => message.senderId));
  return (
    <ul className="space-y-1">
      {messages.map((message) => (
        <li key={message.id}>
          <button
            type="button"
            onClick={() => onJump(message)}
            className="w-full rounded-panel px-2 py-1.5 text-start hover:bg-surface-elevated focus-visible:outline-2 focus-visible:outline-focus"
          >
            <span className="flex justify-between gap-2 text-xs text-text-secondary">
              <span className="truncate font-semibold">{person(message.senderId).name}</span>
              <time dateTime={message.createdAt}>{format.dateTime(new Date(message.createdAt), { day: "numeric", month: "short" })}</time>
            </span>
            <span className="block truncate text-sm">{snippet(message)}</span>
          </button>
        </li>
      ))}
    </ul>
  );
}

function ConversationSearch({ conversationId, onJump }: Readonly<{ conversationId: ConversationId; onJump: (message: Message) => void }>) {
  const t = useTranslations("Messaging");
  const { api } = useMessaging();
  const [query, setQuery] = useState("");
  const [found, setFound] = useState<{ q: string; page?: MessagePage; error?: unknown } | null>(null);
  const text = query.trim();
  const active = text.length >= MIN_SEARCH_LENGTH;

  useEffect(() => {
    if (!active) return;
    const controller = new AbortController();
    const timer = setTimeout(() => {
      api.search(conversationId, { q: text }, controller.signal).then(
        (page) => setFound({ q: text, page }),
        (error: unknown) => {
          if (!controller.signal.aborted) setFound({ q: text, error });
        }
      );
    }, SEARCH_DELAY_MS);
    return () => {
      clearTimeout(timer);
      controller.abort();
    };
  }, [api, conversationId, text, active]);

  const current = active && found?.q === text ? found : null;

  async function more(page: MessagePage) {
    const next = await api.search(conversationId, { q: text, before: page.items.at(-1)?.seq });
    setFound({ q: text, page: { items: [...page.items, ...next.items], hasMore: next.hasMore } });
  }

  return (
    <div className="space-y-2">
      <SearchField
        label={t("details.search")}
        placeholder={t("details.search")}
        size="sm"
        maxLength={100}
        value={query}
        onChange={(event) => setQuery(event.target.value)}
      />
      {current?.error ? (
        <p role="alert" className="text-sm text-brand-text">{t(`errors.${messagingErrorKey(current.error)}`)}</p>
      ) : current?.page ? (
        current.page.items.length === 0 ? (
          <p role="status" className="text-sm text-text-secondary">{t("details.noResults")}</p>
        ) : (
          <>
            <MessageResults messages={current.page.items} onJump={onJump} />
            {current.page.hasMore ? (
              <button type="button" onClick={() => void more(current.page!).catch((error: unknown) => setFound({ q: text, error }))} className={buttonClass("ghost", "sm")}>
                {t("details.more")}
              </button>
            ) : null}
          </>
        )
      ) : active ? (
        <p role="status" className="text-sm text-text-secondary">{t("states.loading")}</p>
      ) : null}
    </div>
  );
}

const MEDIA_TABS = [
  { kind: "IMAGE", label: "photos", empty: "noPhotos" },
  { kind: "GIF", label: "gifs", empty: "noGifs" },
  { kind: "VOICE", label: "voices", empty: "noVoices" }
] as const;

/** Medya galerisi: fotoğraf, GIF ve sesli mesajlar ayrı sekmelerde; her sekme kendi sayfasını yükler. */
function ConversationMedia({ conversationId }: Readonly<{ conversationId: ConversationId }>) {
  const t = useTranslations("Messaging");
  const [tab, setTab] = useState<(typeof MEDIA_TABS)[number]>(MEDIA_TABS[0]);
  return (
    <>
      <div role="tablist" aria-label={t("details.media")} className="flex gap-1">
        {MEDIA_TABS.map((item) => (
          <button
            key={item.kind}
            type="button"
            role="tab"
            aria-selected={tab.kind === item.kind}
            onClick={() => setTab(item)}
            className={cn(
              "flex-1 rounded-control px-2.5 py-1.5 text-sm font-semibold text-text-secondary hover:bg-surface-elevated hover:text-text-primary focus-visible:outline-2 focus-visible:outline-focus",
              tab.kind === item.kind && "bg-surface-elevated text-text-primary"
            )}
          >
            {t(`details.${item.label}`)}
          </button>
        ))}
      </div>
      <div role="tabpanel" aria-label={t(`details.${tab.label}`)} className="space-y-2">
        <MediaPage key={tab.kind} conversationId={conversationId} kind={tab.kind} emptyText={t(`details.${tab.empty}`)} />
      </div>
    </>
  );
}

function MediaPage({ conversationId, kind, emptyText }: Readonly<{ conversationId: ConversationId; kind: MediaKind; emptyText: string }>) {
  const t = useTranslations("Messaging");
  const { api } = useMessaging();
  const [page, setPage] = useState<MessagePage | null>(null);
  const [error, setError] = useState<unknown>(null);
  const [viewing, setViewing] = useState<string | null>(null);

  useEffect(() => {
    const controller = new AbortController();
    api.media(conversationId, { type: kind }, controller.signal).then(setPage, (cause: unknown) => {
      if (!controller.signal.aborted) setError(cause);
    });
    return () => controller.abort();
  }, [api, conversationId, kind]);

  async function more(current: MessagePage) {
    try {
      const next = await api.media(conversationId, { type: kind, before: current.items.at(-1)?.seq });
      setPage({ items: [...current.items, ...next.items], hasMore: next.hasMore });
    } catch (cause) {
      setError(cause);
    }
  }

  const pictures = (page?.items ?? []).flatMap((message) => {
    if (message.type === "IMAGE" && message.attachment) {
      const src = attachmentSrc(message.attachment.url);
      return src ? [{ id: message.id, src, full: src }] : [];
    }
    if (message.type === "GIF" && message.gif && isSafeGifUrl(message.gif.url) && isSafeGifUrl(message.gif.previewUrl)) {
      return [{ id: message.id, src: message.gif.previewUrl, full: message.gif.url }];
    }
    return [];
  });
  const voices = (page?.items ?? []).flatMap((message) => {
    const src = message.type === "VOICE" && message.attachment ? attachmentSrc(message.attachment.url) : null;
    return src ? [{ id: message.id, src, durationMs: message.attachment?.durationMs ?? 0 }] : [];
  });

  return (
    <>
      {error ? <p role="alert" className="text-sm text-brand-text">{t(`errors.${messagingErrorKey(error)}`)}</p> : null}
      {!page ? (
        error ? null : <p role="status" className="text-sm text-text-secondary">{t("states.loading")}</p>
      ) : page.items.length === 0 ? (
        <p className="text-sm text-text-secondary">{emptyText}</p>
      ) : (
        <>
          {pictures.length > 0 ? (
            <ul className="grid grid-cols-3 gap-1 sm:grid-cols-4">
              {pictures.map((picture) => (
                <li key={picture.id}>
                  <button
                    type="button"
                    onClick={() => setViewing(picture.full)}
                    aria-label={t("bubble.openImage")}
                    className="block aspect-square w-full overflow-hidden rounded-control bg-surface-elevated focus-visible:outline-2 focus-visible:outline-focus"
                  >
                    {/* eslint-disable-next-line @next/next/no-img-element -- yetkili ek ya da sağlayıcı GIF'i */}
                    <img src={picture.src} alt="" loading="lazy" className="size-full object-cover" />
                  </button>
                </li>
              ))}
            </ul>
          ) : null}
          {voices.map((voice) => (
            <VoicePlayer key={voice.id} src={voice.src} durationMs={voice.durationMs} />
          ))}
          {page.hasMore ? (
            <button type="button" onClick={() => void more(page)} className={buttonClass("ghost", "sm")}>
              {t("details.more")}
            </button>
          ) : null}
        </>
      )}
      {viewing ? <ImageViewer src={viewing} onClose={() => setViewing(null)} /> : null}
    </>
  );
}
