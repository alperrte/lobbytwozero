"use client";

import { useEffect, useRef, useState, type ReactNode } from "react";
import { Icon, type IconName } from "@/shared/components/ui/icons";
import { cn } from "@/shared/utils/cn";
import { sectionFromHash, sectionSlug } from "./section-slugs";

/** Sayfa sonuna bu kadar (px) yaklaşınca son bölüm etkin sayılır; yuvarlama farkı son bölümü kaçırmasın. */
const PAGE_BOTTOM_TOLERANCE_PX = 4;

/**
 * Hesap ayarları ve profil düzenleme sayfalarının ortak görünümü: üst başlık kartı (breadcrumb ve geri düğmesi), simgeli
 * bölüm menüsü (kaydırınca etkin bölümü işaretler) ve simgeli bölüm kartı. Yalnız görünümdür; veri ve kaydetme mantığı
 * sayfalardadır.
 */

export type SettingsNavItem = {
  id: string;
  label: string;
  icon: IconName;
  /** `danger`: geri alınması zor işlemler (hesap silme). */
  tone?: "default" | "danger";
};

/** Yan menüde başlıklı (ya da başlıksız) bir öğe grubu. */
export type SettingsNavGroup = { id: string; label?: string; items: readonly SettingsNavItem[] };

/** Başlıktaki "Profilime dön" düğmesi; `Link` ya da `button` üzerinde aynı görünür. */
export const backButtonClass =
  "inline-flex min-h-10 cursor-pointer items-center gap-2 rounded-full border border-control-border bg-surface-elevated ps-3 pe-4 text-sm font-semibold text-text-primary transition-colors duration-150 hover:border-primary hover:text-brand-text focus-visible:outline-2 focus-visible:outline-focus";

/** Geri düğmesinin içeriği: sola bakan ok ve metin. */
export function BackLabel({ children }: { children: ReactNode }) {
  return (
    <>
      <Icon name="chevron" className="size-4 rotate-90" />
      {children}
    </>
  );
}

/** Sayfanın yolu: üst sayfa (bağlantı ya da düğme olarak verilir) ve bulunulan sayfa. */
export function SettingsBreadcrumb({ label, parent, current }: { label: string; parent: ReactNode; current: string }) {
  return (
    <nav aria-label={label} className="flex min-w-0 flex-wrap items-center gap-2 text-sm text-text-secondary">
      {parent}
      <span aria-hidden="true">/</span>
      <span aria-current="page" className="truncate font-medium text-text-primary">
        {current}
      </span>
    </nav>
  );
}

/** Breadcrumb'daki üst sayfa bağlantısının görünümü (`Link` ya da `button`). */
export const crumbLinkClass = "cursor-pointer transition-colors duration-150 hover:text-brand-text hover:underline";

/** Sayfa başlığı: ince marka şeridi, breadcrumb ve geri düğmesi, başlık, açıklama ve isteğe bağlı özet alanı. */
export function SettingsHeader({
  breadcrumb,
  back,
  icon,
  title,
  description,
  children
}: {
  breadcrumb: ReactNode;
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
        <div className="flex flex-wrap items-center justify-between gap-3">
          {breadcrumb}
          {back}
        </div>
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
      className="group flex min-w-0 items-center gap-3 rounded-xl border border-border bg-surface-elevated px-3 py-2.5 transition-colors duration-150 hover:border-control-border focus-visible:outline-2 focus-visible:outline-focus"
    >
      <span
        aria-hidden="true"
        className={cn(
          "grid size-8 shrink-0 place-items-center rounded-full bg-surface",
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

/** Bölüm başlığı ekranın bu kadar üstüne (navbar altı + pay) gelince o bölüm etkin sayılır. */
const ACTIVE_LINE_PX = 160;

/**
 * Menüde işaretlenecek bölüm. Kural: başlığı etkin çizgiyi geçmiş son bölüm. Sayfanın sonunda alttaki kısa bölümler bu çizgiye
 * hiç çıkamadığı için son bölüm seçilir. Menüden tıklanan bölüm, kullanıcı kendisi kaydırana kadar etkin kalır; yoksa tıklanan
 * "Yaş" gibi alt bölüm yerine üstündeki bölüm işaretlenirdi.
 */
export function useActiveSection(ids: readonly string[]): string {
  const key = ids.join("|");
  const [active, setActive] = useState(ids[0] ?? "");

  useEffect(() => {
    const list = key.split("|");
    const last = list[list.length - 1] ?? "";
    let pinned: string | null = null;
    let frame = 0;

    function current(): string {
      const root = document.documentElement;
      if (window.innerHeight + window.scrollY >= root.scrollHeight - PAGE_BOTTOM_TOLERANCE_PX) return last;
      let found = list[0] ?? "";
      for (const id of list) {
        const element = document.getElementById(id);
        if (element && element.getBoundingClientRect().top <= ACTIVE_LINE_PX) found = id;
      }
      return found;
    }

    function update() {
      frame = 0;
      setActive(pinned ?? current());
    }
    function schedule() {
      if (frame === 0) frame = window.requestAnimationFrame(update);
    }
    function onHash() {
      const id = decodeURIComponent(window.location.hash.slice(1));
      if (list.includes(id)) {
        pinned = id;
        setActive(id);
      }
    }
    // Kullanıcı kendisi kaydırınca ya da sayfada bir yere basınca (kaydırma çubuğu dahil) tıklama sabitlemesi biter.
    function release() {
      pinned = null;
    }

    onHash();
    if (pinned === null) update();
    window.addEventListener("scroll", schedule, { passive: true });
    window.addEventListener("resize", schedule);
    window.addEventListener("hashchange", onHash);
    window.addEventListener("wheel", release, { passive: true });
    window.addEventListener("touchstart", release, { passive: true });
    window.addEventListener("pointerdown", release);
    window.addEventListener("keydown", release);
    return () => {
      if (frame !== 0) window.cancelAnimationFrame(frame);
      window.removeEventListener("scroll", schedule);
      window.removeEventListener("resize", schedule);
      window.removeEventListener("hashchange", onHash);
      window.removeEventListener("wheel", release);
      window.removeEventListener("touchstart", release);
      window.removeEventListener("pointerdown", release);
      window.removeEventListener("keydown", release);
    };
  }, [key]);

  return active;
}

/** Bölümü geç yüklenen içerik için beklenen en uzun süre; sonra vazgeçilir. */
const HASH_WAIT_MS = 5000;

/**
 * Adresteki çapanın bölümüne kaydırır. Çapa öbür dildeyse (`#age` Türkçe sayfada) bu dilin adına çevrilir. Hedef ya da
 * üstündeki bölümler sunucudan geç gelebildiği için (ör. Güvenlik içindeki "Hesap bağla") sayfa değiştikçe hedefe yeniden
 * kaydırılır; kullanıcı kendisi kaydırınca ya da süre dolunca bırakılır.
 */
export function useHashTarget(locale: string) {
  useEffect(() => {
    let observer: MutationObserver | null = null;
    let timer = 0;

    function stop() {
      observer?.disconnect();
      observer = null;
      window.clearTimeout(timer);
    }

    function follow() {
      stop();
      const key = sectionFromHash(decodeURIComponent(window.location.hash));
      if (key === null) return;
      const slug = sectionSlug(key, locale);
      if (window.location.hash !== `#${slug}`) {
        window.history.replaceState(window.history.state, "", `#${slug}`);
      }
      const reveal = () => document.getElementById(slug)?.scrollIntoView({ block: "start" });
      reveal();
      observer = new MutationObserver(reveal);
      observer.observe(document.body, { childList: true, subtree: true });
      timer = window.setTimeout(stop, HASH_WAIT_MS);
    }

    follow();
    window.addEventListener("hashchange", follow);
    window.addEventListener("wheel", stop, { passive: true });
    window.addEventListener("touchstart", stop, { passive: true });
    window.addEventListener("pointerdown", stop);
    window.addEventListener("keydown", stop);
    return () => {
      stop();
      window.removeEventListener("hashchange", follow);
      window.removeEventListener("wheel", stop);
      window.removeEventListener("touchstart", stop);
      window.removeEventListener("pointerdown", stop);
      window.removeEventListener("keydown", stop);
    };
  }, [locale]);
}

/**
 * Sol bölüm menüsü: masaüstünde dikey liste, dar ekranda yatay kaydırılan şerit; ikisi de kaydırırken üstte kalır.
 * Navbar aşağı kaydırınca gizlenir (`data-hidden`); o zaman menü de boşluk bırakmadan en üste çıkar.
 */
export function SettingsNav({ label, groups, active }: { label: string; groups: readonly SettingsNavGroup[]; active: string }) {
  const strip = useRef<HTMLUListElement>(null);

  // Dar ekranda etkin başlık şeridin dışında kalmasın. `scrollIntoView` sayfayı da dikey oynatacağı için yalnız şerit kaydırılır.
  useEffect(() => {
    const list = strip.current;
    const link = list?.querySelector("[aria-current]");
    if (!list || !link) return;
    const view = list.getBoundingClientRect();
    const item = link.getBoundingClientRect();
    if (item.left < view.left) list.scrollLeft -= view.left - item.left;
    else if (item.right > view.right) list.scrollLeft += item.right - view.right;
  }, [active]);

  return (
    <nav
      aria-label={label}
      className={cn(
        "sticky top-header-offset z-20 min-w-0 bg-background py-2 transition-[top] duration-300 ease-out",
        "[[data-hidden=true]~main_&]:top-0",
        "lg:self-start lg:bg-transparent lg:py-0 lg:[[data-hidden=true]~main_&]:top-3"
      )}
    >
      <ul ref={strip} className="flex gap-2 overflow-x-auto pb-1 lg:flex-col lg:gap-5 lg:overflow-visible lg:rounded-float lg:border lg:border-border lg:bg-surface lg:p-3 lg:pb-3">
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
                        "flex min-h-10 w-full cursor-pointer items-center gap-2.5 whitespace-nowrap rounded-full px-3.5 text-sm transition-colors duration-150",
                        "focus-visible:outline-2 focus-visible:outline-focus",
                        current
                          ? "bg-primary/15 font-semibold text-text-primary ring-1 ring-inset ring-primary/50"
                          : "bg-surface text-text-secondary hover:bg-surface-elevated hover:text-text-primary lg:bg-transparent",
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
      // Dar ekranda yapışkan menü şeridi de üstte durduğu için kart biraz daha aşağıda durur.
      className={cn(
        "scroll-mt-16 rounded-float border bg-surface transition-colors duration-150 lg:scroll-mt-2",
        danger ? "border-primary/50" : "border-border hover:border-control-border/60"
      )}
    >
      <div className={cn("flex flex-wrap items-start gap-4 border-b px-5 py-4 sm:px-6", danger ? "border-primary/30" : "border-border")}>
        <span
          aria-hidden="true"
          className={cn(
            "grid size-10 shrink-0 place-items-center rounded-xl border bg-surface-elevated",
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
