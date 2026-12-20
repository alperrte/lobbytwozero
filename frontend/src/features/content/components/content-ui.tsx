"use client";

import { FieldError as SharedFieldError } from "@/shared/components/ui/field-error";
import type { ReactNode } from "react";
import { useLocale, useTranslations } from "next-intl";
import { Avatar } from "@/shared/components/ui/avatar";
import { buttonClass } from "@/shared/components/ui/button-styles";
import { Icon, type IconName } from "@/shared/components/ui/icons";
import { Link } from "@/shared/lib/i18n/navigation";
import { cn } from "@/shared/utils/cn";
import { usePathname } from "next/navigation";
import { errorKeyOf, retryAfterOf, type ContentOperation } from "../services/content-errors";
import type { AuthorCard, Campaign, ContentStatus, ContentType, Lookup } from "../types/content.types";
import "./content.css";

/*
 * Content ekranlarının ortak yapı taşları: sınıf sabitleri, rozetler, tarih/yazar gösterimi, kapak, boş/hata/yükleme durumları
 * ve form yardımcıları. Yalnız semantik renk tokenları kullanılır; paneller ovaldir (kesik/sivri köşe yok).
 */
export const panel = "rounded-2xl border border-border bg-surface";
/**
 * Content ekranlarının kök kapsayıcısı: projenin ortak oval görünümü (`globals.css` `.ltz-rounded`). Köşe tokenlarını yalnız bu
 * kapsayıcının altında büyütür; Topluluk sekme çerçevesi ve Community bileşenleri bu kapsamın dışında kalır.
 */
export const roundedScope = "ltz-rounded";
/** Klavye odağı halkası (bütün etkileşimli öğelerde aynı). */
export const focusRing = "focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus";
/** Tek satırlık alan ve metin kutusu sınıfı; hatalı (`aria-invalid`) alanın çerçevesi marka rengine döner. */
export const inputClass = `w-full min-w-0 rounded-xl border border-control-border bg-background px-3 py-2 text-sm text-text-primary placeholder:text-text-secondary disabled:opacity-60 aria-invalid:border-primary ${focusRing}`;
/** Alan etiketi sınıfı (zorunlu/isteğe bağlı işareti etiketin içinde yan yana durur). */
export const labelClass = "mb-1.5 flex items-center gap-1 text-sm font-medium text-text-primary";

/**
 * Oturum açmamış kullanıcıyı giriş sayfasına yollayan adres: giriş sonrası dönülecek sayfa `next` ile taşınır (doğrulamayı giriş
 * sayfası yapar). Link `href` ve `router.push` için ortak kullanılır.
 */
export function loginHref(next: string): { pathname: "/login"; query: { next: string } } {
  return { pathname: "/login", query: { next } };
}

/* ---------------------------------- Rozetler ---------------------------------- */

// Rozet ve etiketlerin ortak şekli; renk `Chip` tonundan gelir.
const chipBase = "inline-flex max-w-full items-center gap-1 rounded-control border px-2 py-0.5 text-xs font-semibold";

/** Küçük etiket. Durum yalnız renkle değil metinle de anlatılır; `tone` yalnız vurgu rengidir. */
export function Chip({ children, tone = "neutral" }: { children: ReactNode; tone?: "neutral" | "brand" | "success" | "warning" }) {
  return (
    <span
      className={cn(
        chipBase,
        tone === "brand" && "border-primary/60 bg-primary/10 text-brand-text",
        tone === "neutral" && "border-border bg-surface-elevated text-text-secondary",
        tone === "success" && "border-success/50 bg-success/10 text-success",
        tone === "warning" && "border-warning/50 bg-warning/10 text-warning"
      )}
    >
      {children}
    </span>
  );
}

/** Resmî duyuru kullanıcı içeriğinden görsel olarak ayrılır (web-rules §7.3): kalkan ikonlu marka rozeti. */
export function TypeBadge({ type }: { type: ContentType }) {
  const t = useTranslations("Content.type");
  if (type === "ANNOUNCEMENT") {
    return (
      <span className={cn(chipBase, "border-primary bg-primary text-primary-foreground")}>
        <Icon name="shield" className="size-3.5" />
        {t("ANNOUNCEMENT")}
      </span>
    );
  }
  return <Chip tone="brand">{t(type)}</Chip>;
}

/** İçerik durumu rozeti: yayında yeşil, kaldırılmış uyarı rengi, diğerleri nötr. */
export function StatusBadge({ status }: { status: ContentStatus }) {
  const t = useTranslations("Content.status");
  const tone = status === "PUBLISHED" ? "success" : status === "REMOVED" ? "warning" : "neutral";
  return <Chip tone={tone}>{t(status)}</Chip>;
}

/** Kampanya geçerliliği: durum yanıtın üretildiği andadır; metinle de anlatılır (yalnız renk değil). */
export function CampaignBadge({ campaign }: { campaign: Campaign }) {
  const t = useTranslations("Content.campaign");
  const date = useDateFormatter();
  const tone = campaign.status === "ACTIVE" ? "success" : campaign.status === "UPCOMING" ? "warning" : "neutral";
  return (
    <Chip tone={tone}>
      <Icon name="tag" className="size-3.5" />
      {campaign.status === "ACTIVE"
        ? t("activeUntil", { date: date(campaign.endsAt, "date") })
        : campaign.status === "UPCOMING"
          ? t("upcoming", { date: date(campaign.startsAt ?? campaign.endsAt, "date") })
          : t("expired")}
    </Chip>
  );
}

/* --------------------------------- Tarih ve yazar --------------------------------- */

/** Yerel saat diliminde, arayüz diline göre tarih (backend UTC saklar). Geçersiz ya da boş değer boş metin olur. */
function useDateFormatter() {
  const locale = useLocale();
  return (value: string | null, style: "date" | "dateTime" = "date"): string => {
    if (!value) return "";
    const date = new Date(value);
    if (Number.isNaN(date.getTime())) return "";
    return new Intl.DateTimeFormat(locale, style === "date" ? { dateStyle: "medium" } : { dateStyle: "medium", timeStyle: "short" }).format(date);
  };
}

/** `<time>` öğesi: kısa tarih görünür, tam tarih-saat ipucu olarak (`title`) verilir. Değer yoksa hiçbir şey çizilmez. */
export function DateText({ value, className }: { value: string | null; className?: string }) {
  const format = useDateFormatter();
  if (!value) return null;
  return (
    <time dateTime={value} title={format(value, "dateTime")} className={className}>
      {format(value)}
    </time>
  );
}

/**
 * Yazar adı çözümleyici: görünen ad, yoksa kullanıcı adı, hiçbiri yoksa "anonim". Silinmiş hesap ve yükleniyor durumları ayrı
 * metin alır; ad uydurulmaz.
 */
export function useAuthorLabel() {
  const t = useTranslations("Content.author");
  return (lookup: Lookup<AuthorCard>): string => {
    if (lookup.state === "deleted") return t("deleted");
    if (lookup.state === "found") return lookup.value.displayName?.trim() || lookup.value.username?.trim() || t("anonymous");
    if (lookup.state === "loading") return t("loading");
    return t("anonymous");
  };
}

/** Yazar satırı: avatar (fotoğraf yoksa kimlikten türeyen portre), ad ve yayın tarihi. Resmî duyuruda "LTZ" kimliği eklenir. */
export function Byline({
  authorId,
  author,
  date,
  official = false
}: {
  authorId: string;
  author: Lookup<AuthorCard>;
  date: string | null;
  official?: boolean;
}) {
  const t = useTranslations("Content.author");
  const label = useAuthorLabel()(author);
  return (
    <div className="flex min-w-0 items-center gap-3">
      <Avatar seed={authorId} imageUrl={author.state === "found" ? author.value.avatarUrl : null} ring size="sm" />
      <div className="min-w-0 text-sm">
        <p className={cn("truncate font-semibold text-text-primary", author.state === "loading" && "text-text-secondary")}>{label}</p>
        <p className="flex flex-wrap items-center gap-x-1.5 text-xs text-text-secondary">
          <DateText value={date} />
          {official ? (
            <>
              <span aria-hidden="true">·</span>
              <span>{t("team")}</span>
            </>
          ) : null}
        </p>
      </div>
    </div>
  );
}

/* ------------------------------------- Kapak ------------------------------------- */

/**
 * İçerik kapağı. Görsel Gateway'in görsel yoludur (`no-store`, taslakta yalnız sahibine açık); bu yüzden optimizasyon vekili
 * yerine doğrudan `<img>` kullanılır (sunucu tarafı vekil oturum çerezi taşımaz). Boyut çerçeveyle sabittir, tembel yüklenir.
 * Görsel yoksa sahte fotoğraf yerine dürüst bir desen gösterilir.
 */
export function Cover({
  src,
  alt,
  className,
  eager = false,
  fit = "cover"
}: {
  src: string | null;
  alt: string;
  className?: string;
  eager?: boolean;
  /** `contain`: görsel kırpılmadan bütünüyle sığar (galeri); `cover`: çerçeveyi doldurur (kart kapakları). */
  fit?: "cover" | "contain";
}) {
  if (!src) {
    return (
      <div aria-hidden="true" className={cn("ltz-cover-fallback flex items-center justify-center", className)}>
        <Icon name="newspaper" className="size-8 text-text-secondary/70" />
      </div>
    );
  }
  return (
    // eslint-disable-next-line @next/next/no-img-element -- yukarıdaki açıklama: oturumlu, önbelleğe alınmayan Gateway görseli
    <img
      src={src}
      alt={alt}
      loading={eager ? "eager" : "lazy"}
      fetchPriority={eager ? "high" : undefined}
      decoding="async"
      referrerPolicy="no-referrer"
      className={cn("bg-surface-elevated", fit === "contain" ? "object-contain" : "object-cover", className)}
    />
  );
}

/** Alternatif metin: görselin kendi alt metni (arayüz dilinde, yoksa diğer dilde); boşsa başlığa dayalı metin (CONT-19 §3). */
export function useImageAlt() {
  const locale = useLocale();
  const t = useTranslations("Content.image");
  return (image: { altTr: string | null; altEn: string | null } | null, title: string, fallback?: string | null) => {
    const own = image ? (locale === "en" ? image.altEn || image.altTr : image.altTr || image.altEn) : fallback;
    return own?.trim() || t("altFallback", { title });
  };
}

/* ---------------------------------- Durumlar ---------------------------------- */

/** Liste yüklenirken iskelet kartlar (ekran okuyucuya tek "yükleniyor" metni; kartlar gizlidir). */
export function LoadingCards({ count = 3, layout = "grid" }: { count?: number; layout?: "grid" | "rows" | "tiles" }) {
  const t = useTranslations("Content.state");
  const tiles = layout === "tiles";
  return (
    <div role="status" className={layout === "grid" ? "grid gap-4 sm:grid-cols-2" : tiles ? "grid gap-4 sm:grid-cols-2 xl:grid-cols-3" : "space-y-3"}>
      <span className="sr-only">{t("loading")}</span>
      {Array.from({ length: count }, (_, index) => (
        <div key={index} aria-hidden="true" className={cn(panel, "flex gap-4 p-4 motion-safe:animate-pulse", tiles && "flex-col")}>
          {tiles ? (
            <div className="flex items-center gap-3">
              <div className="size-9 shrink-0 rounded-full bg-surface-elevated" />
              <div className="h-3.5 w-1/3 rounded-control bg-surface-elevated" />
            </div>
          ) : null}
          <div className={cn("shrink-0 rounded-panel bg-surface-elevated", tiles ? "aspect-video w-full" : "size-24")} />
          <div className="flex-1 space-y-3 pt-1">
            <div className="h-3.5 w-1/4 rounded-control bg-surface-elevated" />
            <div className="h-4 w-3/4 rounded-control bg-surface-elevated" />
            <div className="h-3.5 w-full rounded-control bg-surface-elevated" />
          </div>
        </div>
      ))}
    </div>
  );
}

/** `headingLevel` 1 yalnız sayfanın kendi başlığı olmayan durumlarda (ör. bulunamayan haber) kullanılır; sayfada tek h1 kalır. */
export function EmptyState({
  icon = "newspaper",
  title,
  description,
  children,
  headingLevel = 2
}: {
  icon?: IconName;
  title: string;
  description?: string;
  children?: ReactNode;
  headingLevel?: 1 | 2;
}) {
  const Heading = headingLevel === 1 ? "h1" : "h2";
  return (
    <div className={cn(panel, "flex flex-col items-center px-6 py-12 text-center")}>
      <span className="mb-4 flex size-12 items-center justify-center rounded-panel border border-border bg-surface-elevated text-text-secondary">
        <Icon name={icon} className="size-6" />
      </span>
      <Heading className="font-display text-lg font-semibold text-text-primary">{title}</Heading>
      {description ? <p className="mt-2 max-w-md text-sm leading-6 text-text-secondary">{description}</p> : null}
      {children ? <div className="mt-5 flex flex-wrap justify-center gap-3">{children}</div> : null}
    </div>
  );
}

/**
 * Oturum gerektiren ekranın misafir durumu: giriş sayfasına `next` ile gider (doğrulamayı giriş sayfası yapar). Sahte içerik
 * ya da boş liste gösterilmez.
 */
export function SignInRequired({ title, description }: { title: string; description: string }) {
  const t = useTranslations("Content.state");
  const pathname = usePathname();
  return (
    <EmptyState icon="user" title={title} description={description}>
      <Link href={loginHref(pathname)} className={buttonClass("primary")}>
        {t("signIn")}
      </Link>
    </EmptyState>
  );
}

/** Hata metni: yalnız durum koduna ve işlem bağlamına göre çevrilir; sunucu metni gösterilmez. 429'da bekleme süresi yazılır. */
function useErrorText() {
  const t = useTranslations("Content.errors");
  return (error: unknown, operation: ContentOperation = "load"): string => {
    const key = errorKeyOf(error, operation);
    const base = t(key);
    const wait = retryAfterOf(error);
    if ((key === "rateLimited" || key === "quotaReached" || key === "imageBusy") && wait) {
      return `${base} ${wait >= 60 ? t("retryAfterMinutes", { minutes: Math.ceil(wait / 60) }) : t("retryAfterSeconds", { seconds: wait })}`;
    }
    return base;
  };
}

/** Sayfa/bölüm düzeyi hata kutusu: `retry` verilirse "tekrar dene" düğmesi çıkar. */
export function ErrorState({ error, retry, operation = "load" }: { error: unknown; retry?: () => void; operation?: ContentOperation }) {
  const t = useTranslations("Content.state");
  const describe = useErrorText();
  return (
    <div role="alert" className={cn(panel, "border-s-2 border-s-warning p-5")}>
      <p className="font-display font-semibold text-text-primary">{t("errorTitle")}</p>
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
export function ActionError({ error, operation, className }: { error: unknown; operation: ContentOperation; className?: string }) {
  const describe = useErrorText();
  if (!error) return null;
  return (
    <p role="alert" className={cn("rounded-control border border-warning/60 bg-warning/10 px-3 py-2 text-sm text-text-primary", className)}>
      {describe(error, operation)}
    </p>
  );
}

/** Alan hatası: ortak bileşenin ikonlu hâli; `id`, alanın `aria-describedby` bağlantısı içindir. */
export function FieldError({ id, children }: { id: string; children: ReactNode }) {
  return <SharedFieldError id={id} icon>{children}</SharedFieldError>;
}

/** "Daha fazla" düğmesi: sayfa kalmadıysa ve hata yoksa çizilmez; hata varsa mesajla birlikte "tekrar dene" olur. */
export function LoadMore({ hasMore, loading, error, onMore }: { hasMore: boolean; loading: boolean; error?: unknown; onMore: () => void }) {
  const t = useTranslations("Content.state");
  if (!hasMore && !error) return null;
  return (
    <div className="mt-6 flex flex-col items-center gap-3">
      <ActionError error={error} operation="load" />
      <button type="button" className={buttonClass("secondary")} onClick={onMore} disabled={loading} aria-busy={loading}>
        {loading ? t("loadingMore") : error ? t("retry") : t("loadMore")}
      </button>
    </div>
  );
}

/** Sayaç, sınırın bu oranını aşınca ekran okuyucuya duyurulmaya başlar. */
const NEAR_LIMIT_RATIO = 0.9;

/** Karakter sayacı: sınıra yaklaşınca ekran okuyucuya duyurulur (her tuşta değil). */
export function Counter({ id, value, max }: { id: string; value: number; max: number }) {
  const t = useTranslations("Content.editor");
  const near = value > max * NEAR_LIMIT_RATIO;
  return (
    <p id={id} className={cn("mt-1 text-end text-xs tabular-nums", value > max ? "text-brand-text" : "text-text-secondary")} aria-live={near ? "polite" : "off"}>
      {t("counter", { count: value, max })}
    </p>
  );
}
