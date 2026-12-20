"use client";

import { useId, useState } from "react";
import { useTranslations } from "next-intl";
import { usePathname } from "next/navigation";
import { ConfirmDialog } from "@/shared/components/ui/confirm-dialog";
import { Icon } from "@/shared/components/ui/icons";
import { Link, useRouter } from "@/shared/lib/i18n/navigation";
import { useAction } from "../hooks/use-action";
import type { Viewer } from "../hooks/use-viewer";
import { deleteContent, reportContent } from "../services/content-api";
import { LIMITS } from "../schemas/content.schema";
import { permissionsFor } from "../services/content-permissions";
import { CAMPAIGN_CATEGORY, type CardContext, type ContentCard, type ContentStatus, type Interaction } from "../types/content.types";
import { ContentActionsMenu, type ContentAction } from "./content-actions-menu";
import { ActionError, Byline, CampaignBadge, Chip, Cover, StatusBadge, TypeBadge, loginHref, useImageAlt } from "./content-ui";
import { NewsReportDialog } from "./news-report-dialog";
import { NewsComments } from "./news-comments";
import { NewsVote } from "./news-vote";

/** Topluluk gönderi kartının kabuğuyla aynı: kenarlık, köşe (`rounded-2xl`), yüzey ve iç boşluk. */
const newsCardShell = "w-full min-w-0 rounded-2xl border border-border bg-surface p-4 sm:px-6 sm:py-5";

/** Kart ve detay alt satırındaki yorum düğmesi sınıfı (oy hapıyla aynı yükseklik ve odak halkası). */
export const footerAction =
  "inline-flex min-h-11 items-center gap-1.5 rounded-full px-3 text-sm font-medium text-text-secondary transition-colors hover:bg-surface-elevated hover:text-text-primary focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus";

/** Kısa yorum balonu (Topluluk yorum ikonuyla aynı çizgi kalınlığı); hem kart hem detay alt çubuğunda kullanılır. */
export function CommentIcon({ className }: { className?: string }) {
  return (
    <svg aria-hidden="true" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth={1.8} strokeLinecap="round" strokeLinejoin="round" className={className}>
      <path d="M21 12a8 8 0 0 1-11.6 7.1L4 20l1-4.4A8 8 0 1 1 21 12Z" />
    </svg>
  );
}

/**
 * Haber kartı (Topluluk → Haberler akışı ve profil "Haberler" sekmesi). Topluluk gönderi kartıyla aynı düzen ve sıra:
 * yazar + tarih (sağda işlem menüsü) → rozetler (resmî duyuru, kategori, oyun) → başlık → özet → kapak görseli → etkileşim
 * satırı (oy + yorum sayısı). Resmî duyuru kalkanlı rozetle ayrılır ve SABİTLENMEZ: akışta yayın tarihine göre yer alır.
 * Düzenle/Sil yalnız yetkiliye görünür (arayüz ipucu); karar sunucudadır.
 *
 * Veri dışarıdan gelir: `card` akış ya da profil listesinden, yazar/oyun/kategori adları `context`'ten (sayfa başına toplu okunur).
 * Oy ve yorum sayacı değişimi `onChange` ile listeye yazılır; silme başarılı olunca `onRemoved` çağrılır. Oy yalnız yayımlanmış
 * içerikte açıktır (profil listesindeki taslak/kaldırılmış kartta oy kapalıdır).
 */
export function NewsPostCard({
  card,
  context,
  viewer,
  status = "PUBLISHED",
  onChange,
  onRemoved
}: {
  card: ContentCard;
  context: CardContext;
  viewer: Viewer;
  /** Profil listesinde kartın durumu; akışta her zaman yayımlanmıştır. */
  status?: ContentStatus;
  onChange: (card: ContentCard) => void;
  onRemoved: (contentId: string) => void;
}) {
  const t = useTranslations("Content.newsCard");
  const tm = useTranslations("Content.manage");
  const headingId = useId();
  const router = useRouter();
  const pathname = usePathname();
  const alt = useImageAlt();
  const [confirming, setConfirming] = useState(false);
  const [reporting, setReporting] = useState(false);
  const [commentsOpen, setCommentsOpen] = useState(false);
  const remove = useAction(deleteContent);
  const guest = viewer.status !== "authenticated";
  const official = card.type === "ANNOUNCEMENT";
  const can = permissionsFor({ type: card.type, authorId: card.authorId, status, campaign: card.campaign }, viewer);
  const detailHref = { pathname: "/community/news/[contentId]", params: { contentId: card.id } } as const;
  // Kampanya kategorisi kendi rozetiyle gösterildiği için hariç; adı çözülemeyen kod gösterilmez; kartta en çok `cardCategories` etiket.
  const categories = card.categories
    .filter((code) => code !== CAMPAIGN_CATEGORY)
    .flatMap((code) => {
      const name = context.categoryName(code);
      return name ? [{ code, name }] : [];
    })
    .slice(0, LIMITS.cardCategories);
  const game = context.game(card.gameId);

  // Menü yalnız yetkili olunan eylemleri içerir (yetki arayüz ipucudur; sunucu yine 403/404 verir).
  const actions: ContentAction[] = [];
  if (can.edit) actions.push({ id: "edit", label: tm("edit"), icon: "pencil", href: { pathname: "/community/news/edit/[contentId]", params: { contentId: card.id } } });
  if (can.remove) actions.push({ id: "delete", label: tm("delete"), icon: "trash", danger: true, onSelect: () => setConfirming(true), disabled: remove.pending });
  // Raporlama: giriş yapmış, haberin sahibi olmayan kişi yayımlanmış haberi raporlar (sunucu 422/409 ile yine korur).
  if (viewer.status === "authenticated" && viewer.accountId !== card.authorId && status === "PUBLISHED") {
    actions.push({ id: "report", label: tm("report"), icon: "flag", onSelect: () => setReporting(true) });
  }

  // Misafir oy vermeye çalışınca giriş sayfasına gider ve girişten sonra aynı sayfaya döner.
  function goLogin() {
    router.push(loginHref(pathname));
  }

  return (
    <article aria-labelledby={headingId} className={newsCardShell}>
      <header className="flex items-start justify-between gap-3">
        <div className="flex min-w-0 flex-1 flex-wrap items-center gap-x-4 gap-y-2">
          <Byline authorId={card.authorId} author={context.author(card.authorId)} date={card.publishedAt} official={official} />
          <div className="flex flex-wrap items-center gap-1.5">
            {official ? <TypeBadge type={card.type} /> : null}
            {status !== "PUBLISHED" ? <StatusBadge status={status} /> : null}
            {categories.map((category) => (
              <Chip key={category.code} tone="brand">
                {category.name}
              </Chip>
            ))}
            {card.campaign ? <CampaignBadge campaign={card.campaign} /> : null}
            {game.state === "found" ? (
              <Chip>
                <Icon name="gamepad" className="size-3.5" />
                <span className="max-w-40 truncate">{game.value.title}</span>
              </Chip>
            ) : null}
          </div>
        </div>
        <ContentActionsMenu actions={actions} />
      </header>

      <h2 id={headingId} className="mt-3 line-clamp-2 break-words font-display text-lg font-semibold leading-snug text-text-primary">
        <Link href={detailHref} className="hover:underline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus">
          {card.title}
        </Link>
      </h2>
      {card.summary ? <p className="mt-2 line-clamp-3 whitespace-pre-line break-words text-sm leading-6 text-text-primary">{card.summary}</p> : null}
      {card.coverSrc ? (
        <Link href={detailHref} tabIndex={-1} aria-hidden="true" className="mt-4 block">
          <Cover src={card.coverSrc} alt={alt(null, card.title, card.coverAlt)} fit="contain" className="aspect-video max-h-64 w-full rounded-xl" />
        </Link>
      ) : null}

      <footer className="mt-4 flex flex-wrap items-center gap-1 border-t border-border pt-2">
        <NewsVote
          contentId={card.id}
          interaction={card.interaction}
          guest={guest}
          disabled={status !== "PUBLISHED"}
          onLogin={goLogin}
          onChange={(interaction: Interaction) => onChange({ ...card, interaction })}
        />
        <button type="button" className={footerAction} aria-expanded={commentsOpen} aria-controls={`${headingId}-comments`} onClick={() => setCommentsOpen((open) => !open)} aria-label={t("commentsAria", { count: card.interaction.commentCount })}>
          <CommentIcon className="size-5" />
          <span aria-hidden="true">{card.interaction.commentCount}</span>
        </button>
      </footer>

      {/* Yorumlar yalnız düğmeyle açılınca yüklenir (kart başına yorum isteği atılmaz). */}
      {commentsOpen ? (
        <div id={`${headingId}-comments`} className="mt-3 border-t border-border pt-3">
          <NewsComments
            contentId={card.id}
            viewer={viewer}
            interactive={status === "PUBLISHED"}
            onCountChange={(next) => onChange({ ...card, interaction: { ...card.interaction, commentCount: next(card.interaction.commentCount) } })}
          />
        </div>
      ) : null}

      <NewsReportDialog
        open={reporting}
        title={tm("reportTitle")}
        send={(reason, detail) => reportContent(card.id, reason, detail)}
        onClose={() => setReporting(false)}
      />

      {confirming ? (
        <ConfirmDialog
          title={tm("deleteTitle")}
          description={tm("deleteDescription")}
          confirmLabel={remove.pending ? tm("deleting") : tm("deleteConfirm")}
          cancelLabel={tm("cancel")}
          tone="danger"
          busy={remove.pending}
          onConfirm={async () => {
            const result = await remove.run(card.id);
            if (result.ok) {
              setConfirming(false);
              onRemoved(card.id);
            }
          }}
          onCancel={() => {
            remove.clearError();
            setConfirming(false);
          }}
        >
          <ActionError error={remove.error} operation="delete" className="mt-3" />
        </ConfirmDialog>
      ) : null}
    </article>
  );
}
