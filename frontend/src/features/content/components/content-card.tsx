"use client";

import { useTranslations } from "next-intl";
import { Icon } from "@/shared/components/ui/icons";
import { Link } from "@/shared/lib/i18n/navigation";
import { cn } from "@/shared/utils/cn";
import type { Lookup } from "../hooks/use-directory";
import { CAMPAIGN_CATEGORY, type AuthorCard, type ContentCard, type GameCard } from "../types/content.types";
import { Byline, CampaignBadge, Chip, Cover, TypeBadge, panel, useImageAlt } from "./content-ui";

export type CardContext = {
  author: (id: string) => Lookup<AuthorCard>;
  game: (id: string | null) => Lookup<GameCard>;
  categoryName: (code: string) => string | null;
};

/** Kartın tamamını kaplayan tek bağlantı (başlık bağlantının adıdır; iç içe etkileşimli öğe yok). */
const stretched = "after:absolute after:inset-0 after:content-[''] focus-visible:outline-none";
const cardFocus = "has-[a:focus-visible]:outline-2 has-[a:focus-visible]:outline-offset-2 has-[a:focus-visible]:outline-focus";

/** Kartın en altındaki etiketler: içerik türü, kategori, kampanya, ilgili oyun ve etkinlik. */
function Tags({ card, context }: { card: ContentCard; context: CardContext }) {
  const t = useTranslations("Content.card");
  const category = card.categories.find((code) => code !== CAMPAIGN_CATEGORY);
  const categoryLabel = category ? context.categoryName(category) : null;
  const game = context.game(card.gameId);
  return (
    <div className="flex flex-wrap items-center gap-1.5">
      <TypeBadge type={card.type} />
      {categoryLabel ? <Chip tone="brand">{categoryLabel}</Chip> : null}
      {card.campaign ? <CampaignBadge campaign={card.campaign} /> : null}
      {game.state === "found" ? (
        <Chip>
          <Icon name="gamepad" className="size-3.5" />
          <span className="max-w-40 truncate">{game.value.title}</span>
        </Chip>
      ) : null}
      {card.eventId ? (
        <Chip>
          <Icon name="calendar" className="size-3.5" />
          {t("event")}
        </Chip>
      ) : null}
    </div>
  );
}

function Author({ card, context }: { card: ContentCard; context: CardContext }) {
  return <Byline authorId={card.authorId} author={context.author(card.authorId)} date={card.publishedAt} official={card.type === "ANNOUNCEMENT"} />;
}

/**
 * Öne çıkan haber. Bilgi sırası haber kartlarıyla aynıdır: yazar ve tarih, görsel, başlık, özet, etiketler. Geniş ekranda görsel
 * solda kalır, yazar satırı metin sütununun en üstündedir; dar ekranda her şey alt alta (yazar en üstte) dizilir.
 */
export function FeaturedCard({ card, context }: { card: ContentCard; context: CardContext }) {
  const alt = useImageAlt();
  const hasCover = Boolean(card.coverSrc);
  return (
    <article
      className={cn(
        panel,
        "ltz-cut-lg ltz-cut-accent relative grid gap-4 overflow-hidden p-4 sm:p-5",
        hasCover && "md:grid-cols-[minmax(0,1.1fr)_minmax(0,1fr)] md:grid-rows-[auto_1fr] md:gap-x-6",
        cardFocus
      )}
    >
      <div className={cn("min-w-0", hasCover && "md:col-start-2 md:row-start-1")}>
        <Author card={card} context={context} />
      </div>
      {hasCover ? (
        <Cover
          src={card.coverSrc}
          alt={alt(null, card.title, card.coverAlt)}
          eager
          className="aspect-video w-full rounded-panel md:col-start-1 md:row-span-2 md:row-start-1 md:h-full md:min-h-64"
        />
      ) : null}
      <div className={cn("flex min-w-0 flex-col gap-3", hasCover && "md:col-start-2 md:row-start-2")}>
        <h3 className="font-display text-2xl font-bold leading-tight text-text-primary text-balance sm:text-3xl">
          <Link href={{ pathname: "/news/[contentId]", params: { contentId: card.id } }} className={cn(stretched, "hover:text-brand-text")}>
            {card.title}
          </Link>
        </h3>
        {card.summary ? <p className="line-clamp-4 text-base leading-relaxed text-text-secondary">{card.summary}</p> : null}
        <div className="mt-auto pt-2">
          <Tags card={card} context={context} />
        </div>
      </div>
    </article>
  );
}

/**
 * Haber kartı (ana sayfa, sonuçlar ve resmî duyurular aynı yapıyı kullanır): yazar ve yayın tarihi en üstte, ardından görsel
 * (yalnız varsa; görselsiz haberde boş çerçeve çizilmez), başlık, özet ve en altta etiketler. Görsel 16:9 çerçevede kırpılarak
 * gösterilir, esnetilmez. Kartlar ızgarada eşit yüksekliktedir; etiketler kartın altına yaslanır.
 */
export function NewsCard({ card, context, headingLevel = "h3" }: { card: ContentCard; context: CardContext; headingLevel?: "h2" | "h3" }) {
  const alt = useImageAlt();
  const Heading = headingLevel;
  return (
    <article className={cn(panel, "relative flex h-full flex-col gap-3 p-4 transition-colors hover:border-control-border", cardFocus)}>
      <Author card={card} context={context} />
      {card.coverSrc ? <Cover src={card.coverSrc} alt={alt(null, card.title, card.coverAlt)} className="aspect-video w-full rounded-panel" /> : null}
      <Heading className="line-clamp-2 font-display text-lg font-semibold leading-snug text-text-primary">
        <Link href={{ pathname: "/news/[contentId]", params: { contentId: card.id } }} className={cn(stretched, "hover:text-brand-text")}>
          {card.title}
        </Link>
      </Heading>
      {card.summary ? <p className="line-clamp-3 text-sm leading-6 text-text-secondary">{card.summary}</p> : null}
      <div className="mt-auto pt-1">
        <Tags card={card} context={context} />
      </div>
    </article>
  );
}
