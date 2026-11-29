"use client";

import { useEffect, useState, type ReactNode } from "react";
import { Icon, type IconName } from "@/shared/components/ui/icons";
import { cn } from "@/shared/utils/cn";

/**
 * Hesap ayarları ve profil düzenleme sayfalarının ortak görünümü: üst başlık kartı, simgeli bölüm menüsü (kaydırınca etkin
 * bölümü işaretler) ve simgeli bölüm kartı. Yalnız görünümdür; veri ve kaydetme mantığı sayfalardadır.
 */

export type SettingsNavItem = {
  id: string;
  label: string;
  icon: IconName;
  /** `danger`: geri alınması zor işlemler (hesap silme). */
  tone?: "default" | "danger";
};

export type SettingsNavGroup = { id: string; label?: string; items: readonly SettingsNavItem[] };

/** Sayfa başlığı: ince marka şeridi, geri bağlantısı, başlık, açıklama ve isteğe bağlı özet alanı. */
export function SettingsHeader({
  back,
  icon,
  title,
  description,
  children
}: {
  back: ReactNode;
  icon: IconName;
  title: string;
  description: string;
  /** Başlığın altındaki özet (durum rozetleri, önizleme vb.). */
  children?: ReactNode;
}) {
  return (
    <header className="relative overflow-hidden rounded-float border border-border bg-surface">
      <div aria-hidden="true" className="h-1 w-full bg-gradient-to-r from-primary via-secondary to-accent" />
      <div className="flex flex-col gap-5 p-5 sm:p-6">
        <div>{back}</div>
        <div className="flex items-start gap-4">
          <span
            aria-hidden="true"
            className="grid size-12 shrink-0 place-items-center rounded-float border border-border bg-surface-elevated text-brand-text"
          >
            <Icon name={icon} className="size-6" />
          </span>
          <div className="min-w-0">
            <h1 className="font-display text-2xl font-semibold sm:text-3xl">{title}</h1>
            <p className="mt-1 max-w-2xl text-sm text-text-secondary sm:text-base">{description}</p>
          </div>
        </div>
        {children}
      </div>
    </header>
  );
}

/** Başlıktaki küçük durum rozeti; tıklanınca ilgili bölüme götürür. Durum yalnız renkle değil, metinle de verilir. */
export function StatusChip({
  href,
  icon,
  label,
  value,
  tone = "neutral"
}: {
  href: string;
  icon: IconName;
  label: string;
  value: string;
  tone?: "neutral" | "good" | "warn";
}) {
  return (
    <a
      href={href}
      className="group flex min-w-0 items-center gap-3 rounded-panel border border-border bg-surface-elevated px-3 py-2.5 transition-colors duration-150 hover:border-control-border focus-visible:outline-2 focus-visible:outline-focus"
    >
      <span
        aria-hidden="true"
        className={cn(
          "grid size-8 shrink-0 place-items-center rounded-control bg-surface",
          tone === "good" ? "text-success" : tone === "warn" ? "text-warning" : "text-text-secondary"
        )}
      >
        <Icon name={icon} className="size-4" />
      </span>
      <span className="min-w-0">
        <span className="block text-xs text-text-secondary">{label}</span>
        <span className="block truncate text-sm font-semibold text-text-primary group-hover:text-brand-text">{value}</span>
      </span>
    </a>
  );
}

/** Görünürdeki bölümü izler (menüde etkin satır). `IntersectionObserver` yoksa ilk bölüm etkin kalır. */
export function useActiveSection(ids: readonly string[]): string {
  const key = ids.join("|");
  const [active, setActive] = useState(ids[0] ?? "");

  useEffect(() => {
    const list = key.split("|");
    if (typeof IntersectionObserver === "undefined") return;
    const visible = new Map<string, number>();
    const observer = new IntersectionObserver(
      (entries) => {
        for (const entry of entries) {
          if (entry.isIntersecting) visible.set(entry.target.id, entry.boundingClientRect.top);
          else visible.delete(entry.target.id);
        }
        const first = list.find((id) => visible.has(id));
        if (first) setActive(first);
      },
      { rootMargin: "-96px 0px -55% 0px" }
    );
    for (const id of list) {
      const element = document.getElementById(id);
      if (element) observer.observe(element);
    }
    return () => observer.disconnect();
  }, [key]);

  return active;
}

/** Sol bölüm menüsü: masaüstünde yapışkan dikey liste, dar ekranda yatay kaydırılan şerit. */
export function SettingsNav({ label, groups, active }: { label: string; groups: readonly SettingsNavGroup[]; active: string }) {
  return (
    <nav aria-label={label} className="min-w-0 lg:sticky lg:top-24 lg:self-start">
      <ul className="flex gap-2 overflow-x-auto pb-1 lg:flex-col lg:gap-5 lg:overflow-visible lg:rounded-panel lg:border lg:border-border lg:bg-surface lg:p-3 lg:pb-3">
        {groups.map((group) => (
          <li key={group.id} className="shrink-0 lg:shrink">
            {group.label ? (
              <p className="hidden px-3 pb-1.5 font-mono text-[11px] uppercase tracking-[0.14em] text-text-secondary lg:block">
                {group.label}
              </p>
            ) : null}
            <ul className="flex gap-1 lg:flex-col">
              {group.items.map((item) => {
                const current = item.id === active;
                const danger = item.tone === "danger";
                return (
                  <li key={item.id} className="shrink-0">
                    <a
                      href={`#${item.id}`}
                      aria-current={current ? "location" : undefined}
                      className={cn(
                        "flex min-h-10 w-full items-center gap-2.5 whitespace-nowrap rounded-control px-3 text-sm transition-colors duration-150",
                        "focus-visible:outline-2 focus-visible:outline-focus",
                        current
                          ? "bg-surface-elevated font-semibold text-text-primary shadow-[inset_2px_0_0_var(--ltz-primary)]"
                          : "text-text-secondary hover:bg-surface-elevated hover:text-text-primary",
                        danger && "text-brand-text hover:text-brand-text"
                      )}
                    >
                      <Icon name={item.icon} className={cn("size-4 shrink-0", current && !danger && "text-brand-text")} />
                      <span>{item.label}</span>
                    </a>
                  </li>
                );
              })}
            </ul>
          </li>
        ))}
      </ul>
    </nav>
  );
}

/** Bölüm kartı: simge kutusu, başlık, kısa açıklama, isteğe bağlı sağ eylem ve içerik. */
export function SettingsCard({
  id,
  icon,
  title,
  description,
  action,
  tone = "default",
  children
}: {
  id: string;
  icon: IconName;
  title: string;
  description?: string;
  action?: ReactNode;
  tone?: "default" | "danger";
  children: ReactNode;
}) {
  const danger = tone === "danger";
  return (
    <section
      id={id}
      aria-labelledby={`${id}-title`}
      className={cn(
        "scroll-mt-24 overflow-hidden rounded-panel border bg-surface transition-colors duration-150",
        danger ? "border-primary/50" : "border-border hover:border-control-border/60"
      )}
    >
      <div className={cn("flex flex-wrap items-start gap-4 border-b px-5 py-4 sm:px-6", danger ? "border-primary/30" : "border-border")}>
        <span
          aria-hidden="true"
          className={cn(
            "grid size-10 shrink-0 place-items-center rounded-control border bg-surface-elevated",
            danger ? "border-primary/40 text-brand-text" : "border-border text-brand-text"
          )}
        >
          <Icon name={icon} className="size-5" />
        </span>
        <div className="min-w-0 flex-1">
          <h2 id={`${id}-title`} className={cn("font-display text-base font-semibold sm:text-lg", danger && "text-brand-text")}>
            {title}
          </h2>
          {description ? <p className="mt-0.5 max-w-2xl text-sm text-text-secondary">{description}</p> : null}
        </div>
        {action ? <div className="shrink-0">{action}</div> : null}
      </div>
      <div className="px-5 py-5 sm:px-6">{children}</div>
    </section>
  );
}
