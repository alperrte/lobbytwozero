"use client";

import { useId, useState } from "react";
import { useTranslations } from "next-intl";
import { Icon } from "@/shared/components/ui/icons";
import {
  iconButtonClass,
  popoverPanelClass
} from "@/shared/components/ui/styles";
import { usePopover } from "@/shared/hooks/use-popover";
import type { ShellNotification } from "@/shared/hooks/use-shell-notifications";
import { cn } from "@/shared/utils/cn";

type NotificationMenuProps = {
  /** Gerçek bildirimler; kayıt yoksa dürüst boş durum gösterilir, sahte kayıt üretilmez. */
  notifications: readonly ShellNotification[];
  onSelect?: (id: string) => void;
  onReadAll?: () => void;
  onOpen?: () => void;
};

const headerButtonClass =
  "whitespace-nowrap rounded-lg px-2 py-1 text-xs font-medium text-text-secondary hover:bg-surface-elevated hover:text-text-primary aria-pressed:bg-surface-elevated aria-pressed:text-text-primary";

/**
 * Bildirim zili ve paneli. Boş durum dürüsttür: sayaç ve liste yalnız gerçek veri varsa çizilir.
 */
export function NotificationMenu({ notifications, onSelect, onReadAll, onOpen }: NotificationMenuProps) {
  const t = useTranslations("Navbar.notifications");
  const panelId = useId();
  const { open, setOpen, close, rootRef, triggerRef } = usePopover();
  const [unreadOnly, setUnreadOnly] = useState(false);
  const unread = notifications.filter((item) => !item.read).length;
  const shown = unreadOnly ? notifications.filter((item) => !item.read) : notifications;

  return (
    <div ref={rootRef} className="sm:relative">
      <button
        ref={triggerRef}
        type="button"
        aria-expanded={open}
        aria-controls={open ? panelId : undefined}
        aria-label={unread > 0 ? t("labelWithCount", { count: unread }) : t("label")}
        onClick={() => {
          if (!open) onOpen?.();
          setOpen(!open);
        }}
        className={cn(iconButtonClass, "relative")}
      >
        <Icon name="bell" />
        {unread > 0 ? (
          // Sayı aria-label'dadır; görsel gösterge yalnız küçük bir kırmızı noktadır.
          <span
            aria-hidden="true"
            className="absolute end-2 top-2 size-2 rounded-full bg-primary ring-2 ring-surface"
          />
        ) : null}
      </button>

      {open ? (
        <section
          id={panelId}
          aria-label={t("title")}
          className={cn(popoverPanelClass, "p-0 sm:w-96")}
        >
          <div className="flex min-h-9 flex-wrap items-center gap-1 border-b border-border py-0.5 ps-4 pe-1.5">
            <h2 className="me-auto font-display text-xs font-semibold">{t("title")}</h2>
            {notifications.length > 0 ? (
              <button
                type="button"
                aria-pressed={unreadOnly}
                onClick={() => setUnreadOnly(!unreadOnly)}
                className={headerButtonClass}
              >
                {t("unreadOnly")}
              </button>
            ) : null}
            {unread > 0 && onReadAll ? (
              <button type="button" onClick={onReadAll} className={headerButtonClass}>
                {t("readAll")}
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
          {shown.length === 0 ? (
            <div className="flex flex-col items-center gap-2 px-6 py-8 text-center">
              <span className="flex size-10 items-center justify-center rounded-full bg-surface-elevated text-text-secondary">
                <Icon name="bell" />
              </span>
              <p className="font-display text-sm font-semibold">{t("emptyTitle")}</p>
              <p className="text-sm text-text-secondary">{t("emptyBody")}</p>
            </div>
          ) : (
            <ul className="max-h-80 divide-y divide-border overflow-y-auto">
              {shown.map((item) => (
                <li key={item.id}>
                  <button
                    type="button"
                    onClick={() => {
                      setOpen(false);
                      onSelect?.(item.id);
                    }}
                    className="flex w-full items-start gap-3 px-4 py-3 text-start hover:bg-surface-elevated focus-visible:bg-surface-elevated"
                  >
                    <span
                      aria-hidden="true"
                      className={cn("mt-1.5 size-2 shrink-0 rounded-full", item.read ? "bg-transparent" : "bg-primary")}
                    />
                    <span className="min-w-0">
                      <span className={cn("block break-words text-sm", item.read ? "text-text-secondary" : "font-medium")}>
                        {item.title}
                      </span>
                      {item.body ? (
                        <span
                          className={cn(
                            "block text-text-secondary",
                            item.time ? "mt-0.5 break-words text-sm" : "text-xs"
                          )}
                        >
                          {item.body}
                        </span>
                      ) : null}
                      {item.time ? <span className="mt-1 block text-xs text-text-secondary">{item.time}</span> : null}
                    </span>
                  </button>
                </li>
              ))}
            </ul>
          )}
        </section>
      ) : null}
    </div>
  );
}
