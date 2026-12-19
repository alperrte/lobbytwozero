"use client";
import { useFormatter, useTranslations } from "next-intl";
import { Link } from "@/shared/lib/i18n/navigation";
import { Icon } from "@/shared/components/ui/icons";
import { dealDiscountPercent, hasDealPrice } from "../services/deal-price";
import { safeExternalUrl } from "../schemas/hardware";
import type { DealPost } from "../types/hardware";
import { DealImage } from "./deal-image";
import { DealVoteControl, useDealVote } from "./deal-vote";
import { CatalogIcon } from "./catalog-icons";
import { ovalButtonClass, type OvalButtonSize } from "@/shared/components/ui/button-styles";
import { HardwareError } from "./hardware-ui";

export type DealView = "grid" | "list";

type Props = {
  post: DealPost;
  view?: DealView;
  /** Canlı önizleme: aynı kart, etkileşimsiz (oy/yorum/düzenle yok). */
  preview?: boolean;
  /** Kaydedilmemiş yerel görsel (blob URL), yalnız önizlemede. */
  previewSrc?: string;
  onEdit?: (post: DealPost) => void;
  onDelete?: (post: DealPost) => void;
  onReport?: (post: DealPost) => void;
};

const chip = "inline-flex items-center rounded-full px-2 py-0.5 text-xs font-semibold";
const action = ovalButtonClass({ variant: "quiet", size: "compact", iconOnly: true, className: "relative z-10" });

/**
 * Mağaza bağlantısı: alan adını taşıyan tek dış bağlantı ("{alan adı} sitesine git"), dış bağlantı ikonu ve yeni sekme duyurusu.
 * `url` yalnız `safeExternalUrl` ile doğrulanmış https adresi olabilir; kullanıcı içeriği olduğu için `rel` değeri korunur.
 */
export function DealSourceLink({ url, variant = "outline", size = "compact", className = "" }: { url: string; variant?: "outline" | "primary"; size?: OvalButtonSize; className?: string }) {
  const t = useTranslations("Hardware.deals");
  const domain = new URL(url).hostname.replace(/^www\./, "");
  return <a className={ovalButtonClass({ variant, size, className: `max-w-full ${className}` })} href={url} rel="nofollow ugc noopener noreferrer" target="_blank">
    <span className="min-w-0 truncate">{t("visitStore", { domain })}</span>
    <CatalogIcon name="external" className="size-4 shrink-0" />
    <span className="sr-only"> ({t("opensNewTab")})</span>
  </a>;
}

/**
 * Kampanya kartı: oylar alt satırın solundadır; indirim rozeti yalnız eski ve yeni fiyat geçerliyse çıkar.
 * Yazar adı/avatarı API'de olmadığı için gösterilmez ("Benim" yalnız `mine` ile).
 */
export function DealCard({ post, view = "grid", preview = false, previewSrc, onEdit, onDelete, onReport }: Props) {
  const t = useTranslations("Hardware");
  const format = useFormatter();
  const vote = useDealVote(post);
  const url = post.sourceUrl ? safeExternalUrl(post.sourceUrl) : undefined;
  const discount = dealDiscountPercent(post);
  const money = (value: number) => format.number(value, { style: "currency", currency: post.currency ?? "TRY" });
  const list = view === "list";
  const date = format.dateTime(new Date(post.createdAt), { dateStyle: "medium" });
  return <article className={`group flex min-w-0 overflow-hidden relative rounded-float border border-border bg-surface transition-colors hover:border-control-border focus-within:border-control-border ${list ? "flex-col @2xl:flex-row" : "flex-col"} ${post.expired ? "opacity-90" : ""}`}>
    <div className={`relative shrink-0 ${list ? "@2xl:w-64" : ""}`}>
      <DealImage post={post} previewSrc={previewSrc} />
      <div className="pointer-events-none absolute inset-x-2 top-2 flex items-start justify-between gap-2">
        {discount !== undefined ? <span className={`${chip} bg-primary text-primary-foreground`}>{t("deals.discount", { percent: discount })}</span> : <span />}
        {post.expired ? <span className={`${chip} border border-warning bg-surface text-warning`}>{t("deals.expired")}</span> : null}
      </div>
    </div>
    <div className="flex min-w-0 flex-1 flex-col gap-2 p-4">
      <p className="flex flex-wrap items-center gap-x-2 text-xs text-text-secondary">
        <span className="inline-flex items-center gap-1 font-medium text-brand-text">{t(`deals.categories.${post.category}`)}</span>
        {post.mine ? <span>{t("deals.mine")}</span> : null}
      </p>
      <h2 className="break-words font-display text-lg font-semibold leading-snug">
        {preview ? post.title : <Link className="text-start before:absolute before:inset-0 before:z-0 before:content-[''] hover:underline focus-visible:outline-2 focus-visible:outline-focus" href={{ pathname: "/hardware/campaigns/[dealId]", params: { dealId: post.id } }}>{post.title}</Link>}
      </h2>
      <p className="line-clamp-2 break-words text-sm leading-6 text-text-secondary">{post.body}</p>
      {hasDealPrice(post) ? <div className="flex flex-wrap items-baseline gap-x-2">
        {post.newPrice !== null && post.newPrice > 0 ? <strong className="font-display text-2xl">{money(post.newPrice)}</strong> : null}
        {post.oldPrice !== null && post.oldPrice > 0 ? <del className="text-sm text-text-secondary">{money(post.oldPrice)}</del> : null}
      </div> : null}
      {post.endsAt && !post.expired ? <p className="flex items-center gap-1 text-xs text-text-secondary"><Icon name="clock" className="size-3.5" />{t("deals.endsAt", { date: format.dateTime(new Date(post.endsAt), { dateStyle: "medium", timeStyle: "short" }) })}</p> : null}
      {url && !preview ? <DealSourceLink url={url} className="relative z-10 self-start" /> : null}
      {post.sourceUrl && !url ? <p className="text-xs text-warning">{t("campaigns.unsafeUrl")}</p> : null}
      <div className="mt-auto flex flex-wrap items-center gap-1 border-t border-border pt-3">
        <DealVoteControl vote={vote} own={post.mine} disabled={preview} className="relative z-10 me-2" />
        <span className="inline-flex min-h-9 items-center gap-1 text-xs text-text-secondary">
          <Icon name="message" className="size-4" />{t("deals.commentCount", { count: post.commentCount })}
        </span>
        <time className="ms-auto px-1 text-xs text-text-secondary" dateTime={post.createdAt}>{date}</time>
        {!preview && post.mine ? <>
          <button type="button" className={action} aria-label={t("common.edit")} onClick={() => onEdit?.(post)}><Icon name="pencil" className="size-4" /></button>
          <button type="button" className={action} aria-label={t("common.delete")} onClick={() => onDelete?.(post)}><Icon name="trash" className="size-4" /></button>
        </> : null}
        {!preview && !post.mine ? <button type="button" className={action} aria-label={t("deals.report.action")} onClick={() => onReport?.(post)}><Icon name="ban" className="size-4" /></button> : null}
      </div>
      <HardwareError error={vote.error} />
    </div>
  </article>;
}

/** Kart biçimli iskelet: yüklenirken yerleşim kaymaz. */
export function DealCardSkeleton({ view = "grid" }: { view?: DealView }) {
  const list = view === "list";
  return <div aria-hidden="true" className={`flex motion-safe:animate-pulse overflow-hidden rounded-float border border-border bg-surface ${list ? "flex-col @2xl:flex-row" : "flex-col"}`}>
    <div className={`aspect-[16/10] bg-surface-elevated ${list ? "@2xl:w-64" : "w-full"}`} />
    <div className="flex-1 space-y-3 p-4">
      <div className="h-3 w-20 rounded bg-surface-elevated" />
      <div className="h-5 w-4/5 rounded bg-surface-elevated" />
      <div className="h-3 w-full rounded bg-surface-elevated" />
      <div className="h-3 w-2/3 rounded bg-surface-elevated" />
      <div className="h-7 w-28 rounded bg-surface-elevated" />
    </div>
  </div>;
}
