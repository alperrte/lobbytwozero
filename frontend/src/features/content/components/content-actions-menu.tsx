"use client";

import { useEffect, useId, useRef } from "react";
import { useTranslations } from "next-intl";
import { Icon, type IconName } from "@/shared/components/ui/icons";
import { menuItemClass } from "@/shared/components/ui/styles";
import { focusFirstMenuItem, onMenuKeyDown, usePopover } from "@/shared/hooks/use-popover";
import { Link } from "@/shared/lib/i18n/navigation";
import { cn } from "@/shared/utils/cn";

// Düzenle eylemi bağlantıdır (sayfa değiştirir); diğer eylemler `onSelect` ile aynı sayfada çalışır.
type EditHref = { pathname: "/community/news/edit/[contentId]"; params: { contentId: string } };

/** Ortak ikon setine ek olarak Content'e özel `flag` (raporla); ortak `icons.tsx` değiştirilmez. */
type ContentActionIcon = IconName | "flag";

/** Menü satırı: ya düzenleme bağlantısı ya da seçilince çağrılan eylem (`danger` kırmızı vurgu, `disabled` işlem sürerken). */
export type ContentAction =
  | { id: string; label: string; icon: ContentActionIcon; href: EditHref; danger?: false }
  | { id: string; label: string; icon: ContentActionIcon; onSelect: () => void; danger?: boolean; disabled?: boolean };

/** Raporla bayrağı (ortak ikonlarla aynı çizgi kalınlığı ve ölçü). */
function FlagIcon({ className }: { className?: string }) {
  return (
    <svg aria-hidden="true" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth={1.75} strokeLinecap="square" strokeLinejoin="miter" className={className}>
      <path d="M5 21V4m0 0h11l-2 4 2 4H5" />
    </svg>
  );
}

/** 44 px dokunma alanı; Community gönderi menüsünün tetikleyicisiyle aynı görünüm. */
const TRIGGER_CLASS =
  "-me-2 inline-flex size-11 shrink-0 items-center justify-center rounded-xl text-text-secondary transition-colors duration-150 hover:bg-surface-elevated/70 hover:text-text-primary aria-expanded:bg-surface-elevated aria-expanded:text-text-primary aria-expanded:ring-1 aria-expanded:ring-inset aria-expanded:ring-border focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus";

/**
 * İçeriğin sağ üstündeki "İçerik işlemleri" (üç nokta) menüsü. Community'deki gönderi menüsüyle aynı yapı: ortak açılır panel
 * davranışı (`usePopover`: dışarı tıklama, Escape, odak dışarı çıkınca kapanma), ortak menü satırı stili ve ok tuşlarıyla gezinme.
 * Liste yalnız kullanıcının yetkisi olan işlemleri içerir (karar çağıranda; sunucu yine 403/404 ile korur); işlem yoksa menü
 * çizilmez. Bir işlem seçilince menü kapanır ve odak tetikleyiciye döner (onay diyaloğu kapanınca odak kaybolmaz).
 */
export function ContentActionsMenu({ actions }: { actions: readonly ContentAction[] }) {
  const t = useTranslations("Content.manage");
  const id = useId();
  const { open, setOpen, close, rootRef, triggerRef } = usePopover();
  const menuRef = useRef<HTMLDivElement>(null);

  // Menü açılınca odak ilk satıra taşınır (klavye ve ekran okuyucu kullanıcısı için).
  useEffect(() => {
    if (open) focusFirstMenuItem(menuRef.current);
  }, [open]);

  // Yetkili olunan eylem yoksa menü hiç çizilmez (misafir ve başkasının içeriğinde üç nokta görünmez).
  if (actions.length === 0) return null;

  return (
    <div ref={rootRef} className="relative shrink-0">
      <button
        ref={triggerRef}
        type="button"
        aria-haspopup="menu"
        aria-expanded={open}
        aria-controls={open ? `${id}-menu` : undefined}
        aria-label={t("actions")}
        onClick={() => setOpen(!open)}
        onKeyDown={(event) => {
          if (event.key === "ArrowDown" && !open) {
            event.preventDefault();
            setOpen(true);
          }
        }}
        className={TRIGGER_CLASS}
      >
        <Icon name="more" className="size-5" />
      </button>
      {open ? (
        <div
          ref={menuRef}
          id={`${id}-menu`}
          role="menu"
          aria-label={t("actions")}
          onKeyDown={onMenuKeyDown}
          className="absolute end-0 top-full z-40 mt-1 w-56 max-w-[calc(100vw-2rem)] rounded-xl border border-border bg-surface p-1.5 shadow-popover animate-pop-in"
        >
          {actions.map((action) => {
            const content = (
              <>
                {action.icon === "flag" ? <FlagIcon className="size-[18px] shrink-0" /> : <Icon name={action.icon} className="size-[18px] shrink-0" />}
                <span className="min-w-0 flex-1 truncate">{action.label}</span>
              </>
            );
            const className = cn(menuItemClass, action.danger && "text-brand-text");
            // Bağlantı eylemi (düzenle) menüyü odak çalmadan kapatır; sayfa zaten değişir.
            if ("href" in action) {
              return (
                <Link key={action.id} role="menuitem" href={action.href} className={className} onClick={() => close(false)}>
                  {content}
                </Link>
              );
            }
            return (
              <button
                key={action.id}
                type="button"
                role="menuitem"
                className={className}
                aria-disabled={action.disabled || undefined}
                onClick={() => {
                  // `aria-disabled` tıklamayı engellemez, bu yüzden devre dışı eylem burada elenir.
                  if (action.disabled) return;
                  close(true);
                  action.onSelect();
                }}
              >
                {content}
              </button>
            );
          })}
        </div>
      ) : null}
    </div>
  );
}
