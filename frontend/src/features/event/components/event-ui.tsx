"use client";

import { FieldError as SharedFieldError } from "@/shared/components/ui/field-error";
import type { ReactNode } from "react";
import { useLocale, useTranslations } from "next-intl";
import { Avatar } from "@/shared/components/ui/avatar";
import { buttonClass } from "@/shared/components/ui/button-styles";
import { Icon, type IconName } from "@/shared/components/ui/icons";
import { Link, usePathname } from "@/shared/lib/i18n/navigation";
import { cn } from "@/shared/utils/cn";
import type { Lookup } from "../hooks/use-directory";
import { errorKeyOf, retryAfterOf, type EventOperation } from "../services/event-errors";
import type { EventPhase } from "../services/event-time";
import type { EventType, ParticipationStatus, UserCard } from "../types/event.types";
import { TypeIcon } from "./event-art";
import "./event.css";

/* Yalnız semantik tokenlar. Panel kesik köşesi `event.css` içindedir. */
/** Event kartı/paneli: yumuşak yuvarlatılmış köşe (`--radius-float`); kesik köşe kullanılmaz. */
export const panel = "rounded-float border border-border bg-surface";
export const focusRing = "focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus";
export const inputClass = `w-full min-w-0 rounded-control border border-control-border bg-background px-3 py-2 text-sm text-text-primary placeholder:text-text-secondary disabled:opacity-60 aria-invalid:border-primary ${focusRing}`;
export const labelClass = "mb-1.5 flex items-center gap-1 text-sm font-medium text-text-primary";

export function SectionHeading({ id, icon, title, action, level = "h2" }: { id?: string; icon: IconName; title: string; action?: ReactNode; level?: "h2" | "h3" }) {
  const Heading = level;
  return (
    <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
      <Heading id={id} className="flex items-center gap-2.5 font-display text-lg font-semibold text-text-primary">
        <Icon name={icon} className="size-5 text-brand-text" />
        {title}
      </Heading>
      {action}
    </div>
  );
}

/* ---------------------------------- Rozetler ---------------------------------- */

const chipBase = "inline-flex max-w-full items-center gap-1 rounded-control border px-2 py-0.5 text-xs font-semibold";
type Tone = "neutral" | "brand" | "success" | "warning";

/** `solid`: görsel üstünde kullanılır; saydam zemin kapakla karışmasın diye yüzey rengi tam opaktır. */
export function Chip({ children, tone = "neutral", solid = false, className }: { children: ReactNode; tone?: Tone; solid?: boolean; className?: string }) {
  return (
    <span
      className={cn(
        chipBase,
        solid && "bg-surface shadow-float",
        tone === "brand" && cn("border-primary/60 text-brand-text", !solid && "bg-primary/10"),
        tone === "neutral" && cn("border-border text-text-secondary", !solid && "bg-surface-elevated"),
        tone === "success" && cn("border-success/50 text-success", !solid && "bg-success/10"),
        tone === "warning" && cn("border-warning/50 text-warning", !solid && "bg-warning/10"),
        className
      )}
    >
      {children}
    </span>
  );
}

export function TypeBadge({ type, solid = false }: { type: EventType; solid?: boolean }) {
  const t = useTranslations("Event.type");
  return (
    <Chip tone="brand" solid={solid}>
      <TypeIcon type={type} className="size-3.5" />
      {t(type)}
    </Chip>
  );
}

/* Planlanan amber, süren kırmızı (canlı), biten yeşil (tamamlandı), iptal gri. */
const PHASE: Record<EventPhase, { tone: Tone; icon: IconName }> = {
  upcoming: { tone: "warning", icon: "clock" },
  ongoing: { tone: "brand", icon: "play" },
  ended: { tone: "success", icon: "check" },
  cancelled: { tone: "neutral", icon: "ban" }
};

/** Zamandan hesaplanan durum (saklanan `status` ilerlemez). Renk tek başına anlam taşımaz: ikon ve metin birlikte. */
export function PhaseBadge({ phase, solid = false }: { phase: EventPhase; solid?: boolean }) {
  const t = useTranslations("Event.phase");
  return (
    <Chip tone={PHASE[phase].tone} solid={solid}>
      <Icon name={PHASE[phase].icon} className="size-3.5" />
      {t(phase)}
    </Chip>
  );
}

/** İzleyicinin kayıt durumu. "Katıldın" değil "Kayıtlısın/Kayıtlıydın": fiilî katılım doğrulanmaz. */
export function RegistrationBadge({ status, phase, solid = false }: { status: ParticipationStatus | null; phase: EventPhase; solid?: boolean }) {
  const t = useTranslations("Event.registration");
  if (!status) return null;
  return (
    <Chip tone="success" solid={solid}>
      <Icon name="userCheck" className="size-3.5" />
      {phase === "ended" || phase === "cancelled" ? t("past") : t("current")}
    </Chip>
  );
}

/** İkonlu bilgi öğesi: değer kalın, altında açıklama (tarih/haftanın günü, saat/“Başlangıç”, sayı/“Katılımcı”). */
export function MetaStat({ icon, value, caption, className }: { icon: ReactNode; value: ReactNode; caption?: ReactNode; className?: string }) {
  return (
    <div className={cn("flex min-w-0 items-start gap-2", className)}>
      <span aria-hidden="true" className="mt-0.5 shrink-0 text-brand-text">{icon}</span>
      <div className="min-w-0">
        <div className="truncate text-sm font-semibold text-text-primary tabular-nums">{value}</div>
        {caption ? <div className="truncate text-xs text-text-secondary">{caption}</div> : null}
      </div>
    </div>
  );
}

/* --------------------------------- Tarih --------------------------------- */

/** Yerel saat diliminde biçimleme (backend UTC saklar). */
export function useDates() {
  const locale = useLocale();
  const format = (value: string, options: Intl.DateTimeFormatOptions) => {
    const date = new Date(value);
    return Number.isNaN(date.getTime()) ? "" : new Intl.DateTimeFormat(locale, options).format(date);
  };
  return {
    dateTime: (value: string) => format(value, { dateStyle: "medium", timeStyle: "short" }),
    date: (value: string) => format(value, { dateStyle: "medium" }),
    time: (value: string) => format(value, { timeStyle: "short" }),
    /** "18 Aralık 2026" */
    longDate: (value: string) => format(value, { day: "numeric", month: "long", year: "numeric" }),
    /** "18 Ara" (yıl yalnız bu yıl değilse: "18 Ara 2027"). Dar kart istatistikleri için. */
    shortDate: (value: string) => format(value, { day: "numeric", month: "short", year: new Date(value).getFullYear() === new Date().getFullYear() ? undefined : "numeric" }),
    /** "18 Ara 21:00" */
    shortDateTime: (value: string) => format(value, { day: "numeric", month: "short", year: new Date(value).getFullYear() === new Date().getFullYear() ? undefined : "numeric", hour: "2-digit", minute: "2-digit" }),
    /** "Cuma" */
    weekday: (value: string) => format(value, { weekday: "long" }),
    /** "21:00 – 00:00" (yalnız saatler; gün ayrıca yazılır). */
    timeRange: (start: string, end: string) => `${format(start, { timeStyle: "short" })} – ${format(end, { timeStyle: "short" })}`,
    /** Başlangıç–bitiş: aynı gündeyse gün bir kez yazılır (`Intl.DateTimeFormat.formatRange`). */
    range: (start: string, end: string) => {
      const from = new Date(start);
      const to = new Date(end);
      if (Number.isNaN(from.getTime()) || Number.isNaN(to.getTime())) return "";
      return new Intl.DateTimeFormat(locale, { day: "numeric", month: "short", year: from.getFullYear() === new Date().getFullYear() ? undefined : "numeric", hour: "2-digit", minute: "2-digit" }).formatRange(from, to);
    }
  };
}

/* ------------------------------- Kapasite ------------------------------- */

/** Katılımcı / kapasite. Sınırsızda çubuk çizilmez (yüzde anlamsız). Değerler sunucudan gelir; tahmin yok. */
/** `open`: etkinlik henüz bitmemiş ve iptal edilmemiş. Kapalı etkinlikte "yer kaldı" / "doldu" yazılmaz; yalnız sayı kalır. */
export function CapacityLine({ participantCount, capacity, remainingCapacity, compact = false, open = true, icon = true }: { participantCount: number; capacity: number | null; remainingCapacity: number | null; compact?: boolean; open?: boolean; icon?: boolean }) {
  const t = useTranslations("Event.capacity");
  const full = open && capacity !== null && remainingCapacity === 0;
  const ratio = capacity ? Math.min(1, participantCount / capacity) : 0;
  return (
    <div className={cn("min-w-0", compact ? "w-full" : "w-full")}>
      <p className="flex flex-wrap items-baseline gap-x-1.5 text-sm text-text-primary">
        {icon ? <Icon name="users" className="size-4 shrink-0 self-center text-text-secondary" /> : null}
        <span className="font-semibold tabular-nums">
          {capacity === null ? t("countUnlimited", { count: participantCount }) : t("count", { count: participantCount, capacity })}
        </span>
        {full ? <span className="text-xs font-semibold text-warning">{t("full")}</span> : null}
        {open && !compact && capacity !== null && !full && remainingCapacity !== null ? (
          <span className="text-xs text-text-secondary">{t("remaining", { count: remainingCapacity })}</span>
        ) : null}
      </p>
      {capacity !== null ? (
        <div
          role="meter"
          aria-label={t("meter")}
          aria-valuemin={0}
          aria-valuemax={capacity}
          aria-valuenow={participantCount}
          className="mt-1.5 h-1 w-full overflow-hidden rounded-full bg-surface-elevated"
        >
          <div className={cn("h-full rounded-full", full ? "bg-warning" : "bg-primary")} style={{ width: `${ratio * 100}%` }} />
        </div>
      ) : null}
    </div>
  );
}

/* --------------------------------- Kişiler --------------------------------- */

export function useUserLabel() {
  const t = useTranslations("Event.person");
  return (lookup: Lookup<UserCard>): string => {
    if (lookup.state === "deleted") return t("deleted");
    if (lookup.state === "found") return lookup.value.displayName?.trim() || lookup.value.username?.trim() || t("unknown");
    if (lookup.state === "loading") return t("loading");
    return t("unknown");
  };
}

/** Kişi satırı: avatar (fotoğraf yoksa kimlikten türeyen portre), ad ve kullanıcı adı. Profil bağlantısı yalnız çözülen kişide. */
export function PersonLine({ userId, lookup, meta, size = "sm" }: { userId: string | null; lookup: Lookup<UserCard>; meta?: ReactNode; size?: "sm" | "md" }) {
  const label = useUserLabel()(lookup);
  const username = lookup.state === "found" ? lookup.value.username : null;
  return (
    <div className="flex min-w-0 items-center gap-3">
      <Avatar seed={userId ?? "deleted"} imageUrl={lookup.state === "found" ? lookup.value.avatarUrl : null} size={size} />
      <div className="min-w-0 text-sm">
        {userId && lookup.state === "found" ? (
          <Link href={{ pathname: "/players/[userId]", params: { userId } }} className={cn("block truncate font-semibold text-text-primary hover:underline", focusRing)}>
            {label}
          </Link>
        ) : (
          <p className={cn("truncate font-semibold", lookup.state === "found" ? "text-text-primary" : "text-text-secondary")}>{label}</p>
        )}
        {username || meta ? (
          <p className="flex flex-wrap items-center gap-x-2 text-xs text-text-secondary">
            {username ? <span className="truncate">@{username}</span> : null}
            {meta}
          </p>
        ) : null}
      </div>
    </div>
  );
}

/* ---------------------------------- Durumlar ---------------------------------- */

export function LoadingRows({ count = 4, label }: { count?: number; label?: string }) {
  const t = useTranslations("Event.state");
  return (
    <div role="status" className="space-y-3">
      <span className="sr-only">{label ?? t("loading")}</span>
      {Array.from({ length: count }, (_, index) => (
        <div key={index} aria-hidden="true" className={cn(panel, "flex gap-4 p-4 motion-safe:animate-pulse")}>
          <div className="h-20 w-16 shrink-0 rounded-control bg-surface-elevated" />
          <div className="flex-1 space-y-3 pt-1">
            <div className="h-3.5 w-1/4 rounded-control bg-surface-elevated" />
            <div className="h-4 w-2/3 rounded-control bg-surface-elevated" />
            <div className="h-3.5 w-1/2 rounded-control bg-surface-elevated" />
          </div>
        </div>
      ))}
    </div>
  );
}

/** Sonuç bulunmadığında bağlama uygun açıklamayı ve varsa sonraki işlemi gösterir. */
export function EmptyState({ icon = "calendar", title, description, children, headingLevel = 2 }: { icon?: IconName; title: string; description?: string; children?: ReactNode; headingLevel?: 1 | 2 | 3 }) {
  const Heading = headingLevel === 1 ? "h1" : headingLevel === 3 ? "h3" : "h2";
  return (
    <div className={cn(panel, "flex flex-col items-center px-6 py-10 text-center")}>
      <span className="mb-4 flex size-12 items-center justify-center rounded-panel border border-border bg-surface-elevated text-text-secondary">
        <Icon name={icon} className="size-6" />
      </span>
      <Heading className="font-display text-lg font-semibold text-text-primary">{title}</Heading>
      {description ? <p className="mt-2 max-w-md text-sm leading-6 text-text-secondary">{description}</p> : null}
      {children ? <div className="mt-5 flex flex-wrap justify-center gap-3">{children}</div> : null}
    </div>
  );
}

/** Tüm Event uçları oturum ister (misafir 401): misafire sahte liste yerine giriş çağrısı gösterilir. */
export function SignInRequired({ headingLevel = 2 }: { headingLevel?: 1 | 2 }) {
  const t = useTranslations("Event.state");
  const pathname = usePathname();
  return (
    <EmptyState icon="user" title={t("signInTitle")} description={t("signInDescription")} headingLevel={headingLevel}>
      <Link href={{ pathname: "/login", query: { next: pathname } }} className={buttonClass("primary")}>
        {t("signIn")}
      </Link>
    </EmptyState>
  );
}

/** Hata metni: yalnız durum koduna, sunucu `code` alanına ve işlem bağlamına göre çevrilir; sunucu metni gösterilmez. */
function useErrorText() {
  const t = useTranslations("Event.errors");
  return (error: unknown, operation: EventOperation = "load"): string => {
    const key = errorKeyOf(error, operation);
    const base = t(key);
    const wait = retryAfterOf(error);
    if (key === "rateLimited" && wait) {
      return `${base} ${wait >= 60 ? t("retryAfterMinutes", { minutes: Math.ceil(wait / 60) }) : t("retryAfterSeconds", { seconds: wait })}`;
    }
    return base;
  };
}

/** `inline`: bir bölüm panelinin içinde kullanılır; panel içinde ikinci panel çizilmez. */
export function ErrorState({ error, retry, operation = "load", title, inline = false }: { error: unknown; retry?: () => void; operation?: EventOperation; title?: string; inline?: boolean }) {
  const t = useTranslations("Event.state");
  const describe = useErrorText();
  return (
    <div role="alert" className={inline ? undefined : cn(panel, "p-5")}>
      <p className="flex items-center gap-2 font-display font-semibold text-text-primary">
        <Icon name="info" className="size-5 text-warning" />
        {title ?? t("errorTitle")}
      </p>
      <p className="mt-1 text-sm leading-6 text-text-secondary">{describe(error, operation)}</p>
      {retry ? (
        <button type="button" className={buttonClass("secondary", "md", "mt-4")} onClick={retry}>
          <Icon name="refresh" className="size-4" />
          {t("retry")}
        </button>
      ) : null}
    </div>
  );
}

/** Eylem hatası (mutasyon): başarısız istekte başarı metni asla gösterilmez. */
export function ActionError({ error, operation, className }: { error: unknown; operation: EventOperation; className?: string }) {
  const describe = useErrorText();
  if (!error) return null;
  return (
    <p role="alert" className={cn("flex items-start gap-2 rounded-control border border-warning/60 bg-warning/10 px-3 py-2 text-sm text-text-primary", className)}>
      <Icon name="info" className="mt-0.5 size-4 shrink-0 text-warning" />
      <span>{describe(error, operation)}</span>
    </p>
  );
}

/** Alan hatasını ortak form bileşeninin erişilebilir hata gösterimine aktarır. */
export function FieldError({ id, children }: { id: string; children: ReactNode }) {
  return <SharedFieldError id={id} icon>{children}</SharedFieldError>;
}

/** Sonraki sayfa alınamazsa mevcut kayıtları koruyarak yeniden deneme sunar. */
export function LoadMore({ hasMore, loading, error, onMore, operation = "list" }: { hasMore: boolean; loading: boolean; error?: unknown; onMore: () => void; operation?: EventOperation }) {
  const t = useTranslations("Event.state");
  if (!hasMore && !error) return null;
  return (
    <div className="mt-5 flex flex-col items-center gap-3">
      <ActionError error={error} operation={operation} />
      <button type="button" className={buttonClass("secondary")} onClick={onMore} disabled={loading} aria-busy={loading}>
        {loading ? t("loadingMore") : error ? t("retry") : t("loadMore")}
      </button>
    </div>
  );
}

/** Karakter sayacı: sınıra yaklaşınca ekran okuyucuya duyurulur (her tuşta değil). */
export function Counter({ id, value, max }: { id: string; value: number; max: number }) {
  const t = useTranslations("Event.form");
  const near = value > max * 0.9;
  return (
    <p id={id} className={cn("mt-1 text-end text-xs tabular-nums", value > max ? "text-brand-text" : "text-text-secondary")} aria-live={near ? "polite" : "off"}>
      {t("counter", { count: value, max })}
    </p>
  );
}

/** Başarı bildirimi: yalnız sunucu onayından sonra gösterilir. */
export function SuccessNote({ children }: { children: ReactNode }) {
  return (
    <p role="status" className="flex items-start gap-2 rounded-control border border-success/50 bg-success/10 px-3 py-2 text-sm text-text-primary">
      <Icon name="check" className="mt-0.5 size-4 shrink-0 text-success" />
      <span>{children}</span>
    </p>
  );
}
