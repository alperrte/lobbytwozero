"use client";

import { useId } from "react";
import { useTranslations } from "next-intl";
import { buttonClass } from "@/shared/components/ui/button-styles";
import { Icon } from "@/shared/components/ui/icons";
import { menuItemClass } from "@/shared/components/ui/styles";
import { focusFirstMenuItem, onMenuKeyDown, usePopover } from "@/shared/hooks/use-popover";
import { Link } from "@/shared/lib/i18n/navigation";
import { cn } from "@/shared/utils/cn";

export type FriendIntent = "remove" | "block";

type PersonActionsMenuProps = {
  userId: string;
  name: string;
  disabled: boolean;
  /** Arkadaşlıktan çıkarma satırı (yalnız arkadaşken). */
  canRemove?: boolean;
  /** "Profili Gör" satırı (profil sayfasının kendisinde gösterilmez). */
  showProfile?: boolean;
  onSelect: (intent: FriendIntent) => void;
};

/** Bir kişiye ait ⋯ menüsü: profil, arkadaşlıktan çıkarma ve engelleme. */
export function PersonActionsMenu({ userId, name, disabled, canRemove = true, showProfile = true, onSelect }: Readonly<PersonActionsMenuProps>) {
  const t = useTranslations("Social.card");
  const { open, setOpen, close, rootRef, triggerRef } = usePopover();
  const menuId = useId();
  const dangerClass = cn(menuItemClass, "text-brand-text hover:text-brand-text");

  function choose(intent: FriendIntent) {
    close();
    onSelect(intent);
  }

  return (
    <div ref={rootRef} className="relative">
      <button
        ref={triggerRef}
        type="button"
        aria-label={t("moreActions", { name })}
        aria-haspopup="menu"
        aria-expanded={open}
        aria-controls={open ? menuId : undefined}
        disabled={disabled}
        onClick={() => setOpen(!open)}
        onKeyDown={(event) => {
          if (event.key === "ArrowDown" && !open) {
            event.preventDefault();
            setOpen(true);
          }
        }}
        className={cn(buttonClass("secondary", "sm"), "w-9 px-0 aria-expanded:border-primary/60")}
      >
        <Icon name="more" className="size-5" />
      </button>
      {open ? (
        <ul
          id={menuId}
          role="menu"
          aria-label={t("moreActions", { name })}
          ref={(element) => focusFirstMenuItem(element)}
          onKeyDown={onMenuKeyDown}
          className="absolute end-0 top-full z-30 mt-2 w-56 rounded-panel border border-border bg-surface p-1.5 shadow-popover animate-pop-in"
        >
          {showProfile ? (
            <li role="none">
              <Link href={{ pathname: "/players/[userId]", params: { userId } }} role="menuitem" className={menuItemClass}>
                <Icon name="user" className="size-4" />
                {t("viewProfile")}
              </Link>
            </li>
          ) : null}
          {canRemove ? (
            <li role="none">
              <button type="button" role="menuitem" onClick={() => choose("remove")} className={dangerClass}>
                <Icon name="userMinus" className="size-4" />
                {t("removeFriend")}
              </button>
            </li>
          ) : null}
          <li role="none">
            <button type="button" role="menuitem" onClick={() => choose("block")} className={dangerClass}>
              <Icon name="ban" className="size-4" />
              {t("block")}
            </button>
          </li>
        </ul>
      ) : null}
    </div>
  );
}
