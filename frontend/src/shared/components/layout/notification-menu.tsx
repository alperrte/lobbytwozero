"use client";

import { useId } from "react";
import { useTranslations } from "next-intl";
import { Icon } from "@/shared/components/ui/icons";
import {
  iconButtonClass,
  popoverPanelClass
} from "@/shared/components/ui/styles";
import { usePopover } from "@/shared/hooks/use-popover";
import type { ShellNotifications } from "@/shared/hooks/use-shell-notifications";
import { Link } from "@/shared/lib/i18n/navigation";
import { cn } from "@/shared/utils/cn";

type NotificationMenuProps = {
  /** Gerçek bildirim durumu (`features/notification` doldurur); sağlayıcı yoksa boş durum gelir, sahte kayıt yoktur. */
  notifications: ShellNotifications;
};

const textButtonClass =
  "rounded-md px-2 py-1 text-xs font-semibold text-brand-text transition-colors duration-150 hover:bg-primary/10 focus-visible:bg-primary/10 disabled:cursor-default disabled:opacity-60";

/** Sayaç rozetinde gösterilen metin; sunucu sayımı 100'de keser. */
function badgeText(count: number): string {
  return count > 99 ? "99+" : String(count);
}

/**
 * Bildirim zili ve paneli. Sayaç ve liste yalnız gerçek veriden çizilir. Panel açılınca liste ve sayaç tazelenir;
 * bildirime tıklamak onu okundu yapar ve ilgili sayfayı (ör. etkinlik detayı) açar.
 */
export function NotificationMenu({ notifications }: NotificationMenuProps) {
  const t = useTranslations("Navbar.notifications");
  const panelId = useId();
  const { open, setOpen, close, rootRef, triggerRef } = usePopover();
  const { items, unreadCount } = notifications;

  const toggle = () => {
    if (!open) notifications.onOpen();
    setOpen(!open);
  };

  return (
    <div ref={rootRef} className="sm:relative">
      <button
        ref={triggerRef}
        type="button"
        aria-expanded={open}
        aria-controls={open ? panelId : undefined}
        aria-label={unreadCount > 0 ? t("labelWithCount", { count: unreadCount }) : t("label")}
        onClick={toggle}
        className={cn(iconButtonClass, "relative")}
      >
        <Icon name="bell" />
        {unreadCount > 0 ? (
          // Sayı aria-label'dadır; rozet yalnız görsel göstergedir.
          <span
            aria-hidden="true"
            className="absolute end-1 top-1 flex h-4 min-w-4 items-center justify-center rounded-full bg-primary px-1 font-display text-[0.625rem] font-bold leading-none text-primary-foreground ring-2 ring-surface"
          >
            {badgeText(unreadCount)}
          </span>
        ) : null}
      </button>

      {open ? (
        <section
          id={panelId}
          aria-label={t("title")}
          className={cn(popoverPanelClass, "p-0 sm:w-80")}
        >
          <div className="flex min-h-9 items-center gap-2 border-b border-border py-0.5 ps-4 pe-1.5">
            <h2 className="me-auto font-display text-xs font-semibold">{t("title")}</h2>
            {unreadCount > 0 ? (
              <button type="button" onClick={notifications.markAllRead} className={textButtonClass}>
                {t("markAllRead")}
              </button>
            ) : null}
            {/* Yalnız paneli kapatır; bildirimleri okundu işaretlemez. */}
            <button
              type="button"
              aria-label={t("close")}
              onClick={() => close(true)}
              className="inline-flex size-7 shrink-0 items-center justify-center rounded-md text-primary transition-colors duration-150 hover:bg-primary/10 focus-visible:bg-primary/10 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus"
            >
              <Icon name="close" className="size-4" />
            </button>
          </div>
          <NotificationPanelBody notifications={notifications} onNavigate={() => setOpen(false)} />
          {items.length > 0 && notifications.hasMore ? (
            <div className="border-t border-border px-4 py-2 text-center">
              <button
                type="button"
                onClick={notifications.loadMore}
                disabled={notifications.loadingMore}
                aria-busy={notifications.loadingMore}
                className={textButtonClass}
              >
                {notifications.loadingMore ? t("loading") : t("loadMore")}
              </button>
            </div>
          ) : null}
        </section>
      ) : null}
    </div>
  );
}

function EmptyState({ title, body }: { title: string; body: string }) {
  return (
    <div className="flex flex-col items-center gap-2 px-6 py-8 text-center">
      <span className="flex size-10 items-center justify-center rounded-full bg-surface-elevated text-text-secondary">
        <Icon name="bell" />
      </span>
      <p className="font-display text-sm font-semibold">{title}</p>
      <p className="text-sm text-text-secondary">{body}</p>
    </div>
  );
}

function NotificationPanelBody({
  notifications,
  onNavigate
}: {
  notifications: ShellNotifications;
  onNavigate: () => void;
}) {
  const t = useTranslations("Navbar.notifications");
  const { items, status } = notifications;

  if (status === "signedOut") {
    return <EmptyState title={t("emptyTitle")} body={t("signedOutBody")} />;
  }
  if (items.length === 0 && (status === "loading" || status === "idle")) {
    return (
      <p aria-busy="true" className="px-6 py-8 text-center text-sm text-text-secondary">
        {t("loading")}
      </p>
    );
  }
  if (items.length === 0 && status === "error") {
    return (
      <div role="alert" className="flex flex-col items-center gap-3 px-6 py-8 text-center">
        <p className="text-sm text-text-secondary">{t("error")}</p>
        <button type="button" onClick={notifications.retry} className={textButtonClass}>
          {t("retry")}
        </button>
      </div>
    );
  }
  if (items.length === 0) {
    return <EmptyState title={t("emptyTitle")} body={t("emptyBody")} />;
  }

  return (
    <ul className="max-h-80 divide-y divide-border overflow-y-auto">
      {items.map((item) => {
        const content = (
          <span className="flex items-start gap-2">
            {item.read ? null : (
              <span aria-hidden="true" className="mt-1.5 size-2 shrink-0 rounded-full bg-primary" />
            )}
            <span className="min-w-0 flex-1">
              <span className={cn("block text-sm", item.read ? "font-medium text-text-secondary" : "font-semibold")}>
                {item.title}
                {item.read ? null : <span className="sr-only"> ({t("unread")})</span>}
              </span>
              {item.body ? (
                <span className="mt-0.5 block break-words text-sm text-text-secondary">{item.body}</span>
              ) : null}
              {item.time ? <span className="mt-1 block text-xs text-text-secondary">{item.time}</span> : null}
            </span>
          </span>
        );
        const rowClass =
          "block px-4 py-3 transition-colors duration-150 hover:bg-surface-elevated focus-visible:bg-surface-elevated";
        return (
          <li key={item.id}>
            {item.href ? (
              <Link
                href={item.href}
                className={rowClass}
                onClick={() => {
                  notifications.markRead(item.id);
                  onNavigate();
                }}
              >
                {content}
              </Link>
            ) : (
              <button
                type="button"
                className={cn(rowClass, "w-full text-start")}
                onClick={() => notifications.markRead(item.id)}
              >
                {content}
              </button>
            )}
          </li>
        );
      })}
    </ul>
  );
}
