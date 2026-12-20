"use client";

import { useId, useState } from "react";
import { useLocale, useTranslations } from "next-intl";
import { usePathname, useSearchParams } from "next/navigation";
import { buttonClass } from "@/shared/components/ui/button-styles";
import { ConfirmDialog } from "@/shared/components/ui/confirm-dialog";
import { Icon } from "@/shared/components/ui/icons";
import { Link, useRouter } from "@/shared/lib/i18n/navigation";
import { cn } from "@/shared/utils/cn";
import { useAction } from "../hooks/use-action";
import { categoryLabel, useCategories } from "../hooks/use-card-context";
import { useAuthors, useGames } from "../hooks/use-directory";
import { useResource } from "../hooks/use-resource";
import { useViewer, type Viewer } from "../hooks/use-viewer";
import { deleteContent, featureContent, fetchContent, fetchEvent, publishContent, reportContent, unfeatureContent } from "../services/content-api";
import { statusOf } from "../services/content-errors";
import { CAMPAIGN_CATEGORY, type ContentDetail, type ContentLocale, type Interaction } from "../types/content.types";
import { NewsComments } from "./news-comments";
import { NewsReportDialog } from "./news-report-dialog";
import { NewsVote } from "./news-vote";
import { CommentIcon, footerAction } from "./news-post-card";
import { ContentActionsMenu, type ContentAction } from "./content-actions-menu";
import { ContentGallery } from "./content-gallery";
import {
  ActionError,
  Byline,
  CampaignBadge,
  Chip,
  Cover,
  DateText,
  EmptyState,
  ErrorState,
  StatusBadge,
  TypeBadge,
  loginHref,
  panel,
  roundedScope,
  useImageAlt
} from "./content-ui";
import { BodyText } from "./body-text";
import { permissionsFor } from "../services/content-permissions";

/** Güncelleme notu yalnız yayından bu süreden (ms) sonra yapılan düzenlemelerde gösterilir (yayın anındaki kayıtlar not sayılmaz). */
const UPDATE_NOTICE_MIN_MS = 60_000;

/**
 * Haber / duyuru detayı (CONT-12). Yayımlanmış içerik sunucuda okunur ve ilk boyamaya gelir (SEO); taslak ve kaldırılmış içerik
 * yalnız yetkilisine istemcide okunur. Arayüz dilinde çeviri yoksa ana dil gösterilir ve bu açıkça yazılır; diğer dil varsa
 * okuyucu seçebilir. Yönetim işlemleri sağ üstteki üç nokta menüsündedir ve yalnız yetkili kullanıcıya görünür (arayüz denetimi
 * yalnız ipucudur, yetki content-service'tedir); her eylem sunucu yanıtıyla sonuçlanır. Kaynaklar (CONT-16) gövdenin altında
 * tek satırlık sade alanda gösterilir.
 *
 * Veri: `initial` sunucuda okunmuş yayımlanmış detaydır (arayüz diliyle okunuyorsa ikinci istek atılmaz); okuma dili değişince,
 * ya da `initial` yoksa (taslak/kaldırılmış) `GET /contents/{id}` ile istemcide okunur. 404/403 aynı "bulunamadı" ekranını verir;
 * diğer hatalarda "tekrar dene" sunulur.
 */
export function ContentDetailScreen({ contentId, initial }: { contentId: string; initial: ContentDetail | null }) {
  const t = useTranslations("Content.detail");
  const uiLocale = useLocale() as ContentLocale;
  // Bildirimden gelen `?comment=<id>` yorumları kendiliğinden açar ve ilgili yoruma kaydırır.
  const commentId = useSearchParams().get("comment");
  // Okuyucunun seçtiği dil; varsayılan arayüz dilidir. Anahtarda yer aldığı için dil değişince eski metin görünmez.
  const [readLocale, setReadLocale] = useState<ContentLocale>(uiLocale);
  const resource = useResource(
    `content:${contentId}:${readLocale}`,
    (signal) => fetchContent(contentId, readLocale, signal),
    readLocale === uiLocale && initial ? initial : undefined
  );

  if (resource.loading) {
    return (
      <div role="status" className={cn(roundedScope, "space-y-4")}>
        <span className="sr-only">{t("loading")}</span>
        <div aria-hidden="true" className="h-4 w-32 rounded-control bg-surface-elevated motion-safe:animate-pulse" />
        <div aria-hidden="true" className="h-10 w-3/4 rounded-control bg-surface-elevated motion-safe:animate-pulse" />
        <div aria-hidden="true" className="aspect-video w-full rounded-panel bg-surface-elevated motion-safe:animate-pulse" />
      </div>
    );
  }
  if (resource.error) {
    const status = statusOf(resource.error);
    if (status === 404 || status === 403) {
      return (
        <EmptyState icon="newspaper" headingLevel={1} title={t("notFoundTitle")} description={t("notFoundDescription")}>
          <Link href="/community/news" className={buttonClass("primary")}>
            {t("backToNews")}
          </Link>
        </EmptyState>
      );
    }
    return <ErrorState error={resource.error} retry={resource.reload} />;
  }
  const detail = resource.data;
  if (!detail) return null;

  // `key` yorum bağlantısı değişince Article'ı sıfırlar (yorum paneli yeni bağlantıya göre açılır).
  return (
    <Article
      key={`${detail.id}:${commentId ?? ""}`}
      detail={detail}
      uiLocale={uiLocale}
      initialCommentsOpen={Boolean(commentId)}
      onReadLocale={setReadLocale}
      // Sunucudan dönen detay aynı dildeyse doğrudan yerine konur; dil farklıysa güncel metin için yeniden okunur.
      onChanged={(next) => (next.locale === detail.locale ? resource.set(next) : resource.reload())}
    />
  );
}

/**
 * Detayın gövdesi: yazar satırı + yönetim menüsü, rozetler, başlık, galeri, (duyuruda) etkinlik bandı, özet, metin, kaynaklar,
 * oy/yorum çubuğu ve yan panel. Yetkiler `permissionsFor` ile yalnız menüde hangi eylemlerin görüneceğini belirler; oy ve yorum
 * yalnız yayımlanmış içerikte vardır. Oy ve yorum sayacı `onChanged` ile üst bileşendeki detaya yazılır (sunucu yanıtıyla).
 */
function Article({
  detail,
  uiLocale,
  initialCommentsOpen,
  onReadLocale,
  onChanged
}: {
  detail: ContentDetail;
  uiLocale: ContentLocale;
  initialCommentsOpen: boolean;
  onReadLocale: (locale: ContentLocale) => void;
  onChanged: (detail: ContentDetail) => void;
}) {
  const t = useTranslations("Content.detail");
  const tLocale = useTranslations("Content.locale");
  const viewer = useViewer();
  const can = permissionsFor(detail, viewer);
  const authors = useAuthors([detail.authorId]);
  const imageAlt = useImageAlt();
  const manage = useContentManage(detail, can, onChanged, viewer);
  const categories = useVisibleCategories(detail.categories);
  const official = detail.type === "ANNOUNCEMENT";
  const router = useRouter();
  const pathname = usePathname();
  const commentsId = useId();
  const [commentsOpen, setCommentsOpen] = useState(initialCommentsOpen);
  const published = detail.status === "PUBLISHED";
  // Oy ve yorum sayacı değişimi detaya yazılır; sayılar yalnız sunucu yanıtından gelir.
  const setInteraction = (change: (current: Interaction) => Interaction) => onChanged({ ...detail, interaction: change(detail.interaction) });
  // Galeri öğeleri: yazarın girdiği metin hem alt metin hem görünür açıklama olur; yoksa başlığa dayalı alt metin kullanılır.
  const images = detail.images.map((image) => {
    const caption = imageCaption(image, detail.locale);
    return { key: image.id, src: image.src, alt: caption?.text ?? imageAlt(image, detail.title), caption };
  });
  // Arayüz dilinde çeviri yoksa sunucu ana dili döner; okuyucuya bu açıkça söylenir.
  const fallbackShown = detail.locale !== uiLocale;
  // Yan panel (oyun + kategoriler) yalnız gösterilecek bir şey varsa açılır; yoksa ana kart tam genişlikte kalır.
  const hasAside = Boolean(detail.gameId) || categories.length > 0;

  return (
    <article lang={detail.locale} className={cn(roundedScope, "min-w-0")}>
      <nav aria-label={t("breadcrumb")} className="mb-5">
        <Link href="/community/news" className="inline-flex min-h-10 items-center gap-1.5 text-sm font-semibold text-text-secondary hover:text-text-primary focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus">
          <Icon name="arrowLeft" className="size-4" />
          {t("backToNews")}
        </Link>
      </nav>

      <StatusNotice detail={detail} />

      <div className={cn("grid gap-8", hasAside && "lg:grid-cols-[minmax(0,1fr)_minmax(16rem,20rem)]")}>
        {/* Tek ana kart: Community gönderi kartının kabuğuyla (`PostCardShell`) aynı kenarlık, köşe, yüzey ve iç boşluk. Menü
            kesilmesin diye `overflow` kapatılmaz. Sıra: yazar + tarih ve aynı satırda işlem menüsü, tür, başlık, görsel(ler) ve
            açıklaması, özet, gövde, kaynaklar. */}
        <div className="w-full min-w-0 self-start rounded-2xl border border-border bg-surface p-4 sm:px-6 sm:py-5">
          <header className="mb-6">
            <div className="flex items-center justify-between gap-3">
              <div className="flex min-w-0 flex-wrap items-center gap-x-4 gap-y-1">
                <Byline authorId={detail.authorId} author={authors(detail.authorId)} date={detail.publishedAt ?? detail.createdAt} official={official} />
                {/* "Güncellendi" notu yalnız yayından sonra yapılan gerçek düzenlemede görünür. */}
                {detail.publishedAt && detail.updatedAt && new Date(detail.updatedAt).getTime() - new Date(detail.publishedAt).getTime() > UPDATE_NOTICE_MIN_MS ? (
                  <p className="text-xs text-text-secondary">
                    {t("updated")} <DateText value={detail.updatedAt} />
                  </p>
                ) : null}
              </div>
              <ContentActionsMenu actions={manage.actions} />
            </div>
            {manage.feedback}
            <div className="mt-5 flex flex-wrap items-center gap-1.5">
              <TypeBadge type={detail.type} />
              {detail.status !== "PUBLISHED" ? <StatusBadge status={detail.status} /> : null}
              {detail.featured ? (
                <Chip tone="brand">
                  <Icon name="star" className="size-3.5" />
                  {t("featured")}
                </Chip>
              ) : null}
              {detail.campaign ? <CampaignBadge campaign={detail.campaign} /> : null}
            </div>
            <h1 className="mt-3 max-w-[24ch] font-display text-3xl font-bold leading-tight tracking-tight text-text-primary text-balance sm:text-4xl lg:text-5xl">
              {detail.title}
            </h1>
            <LanguageBar detail={detail} fallbackShown={fallbackShown} uiLocale={uiLocale} onReadLocale={onReadLocale} label={(locale) => tLocale(locale)} />
          </header>

          {images.length > 0 ? (
            <div className="mb-6">
              <ContentGallery images={images} label={t("gallery")} />
            </div>
          ) : null}

          {/* Etkinliğe bağlı resmî duyuruda güncel etkinlik durumu bandı. */}
          {detail.type === "ANNOUNCEMENT" && detail.eventId ? <EventBand eventId={detail.eventId} viewer={viewer} /> : null}

          {detail.summary ? <p className="mb-5 max-w-prose text-lg leading-relaxed text-text-secondary text-pretty">{detail.summary}</p> : null}

          {detail.body?.trim() ? <BodyText body={detail.body} className="max-w-prose" /> : <p className="text-sm text-text-secondary">{t("noBody")}</p>}

          <SourceLine sources={detail.sources} publicationDate={detail.sourcePublicationDate} />

          {/* Oy ve yorum yalnız yayımlanmış içerikte vardır; taslak ve kaldırılmış içerikte etkileşim çubuğu çizilmez. */}
          {published ? (
            <footer className="mt-6 flex flex-wrap items-center gap-1 border-t border-border pt-3">
              <NewsVote
                contentId={detail.id}
                interaction={detail.interaction}
                guest={viewer.status !== "authenticated"}
                onLogin={() => router.push(loginHref(pathname))}
                onChange={(interaction) => setInteraction(() => interaction)}
              />
              <button type="button" className={footerAction} aria-expanded={commentsOpen} aria-controls={`${commentsId}-comments`} onClick={() => setCommentsOpen((open) => !open)} aria-label={t("commentCount", { count: detail.interaction.commentCount })}>
                <CommentIcon className="size-5" />
                <span aria-hidden="true">{detail.interaction.commentCount}</span>
              </button>
            </footer>
          ) : null}
          {published && commentsOpen ? (
            <div id={`${commentsId}-comments`} className="mt-3 border-t border-border pt-3">
              <NewsComments
                contentId={detail.id}
                viewer={viewer}
                interactive={published}
                onCountChange={(next) => setInteraction((current) => ({ ...current, commentCount: next(current.commentCount) }))}
              />
            </div>
          ) : null}
        </div>

        {hasAside ? (
          <aside aria-label={t("aside")} className="space-y-5 lg:sticky lg:top-24 lg:self-start">
            <RelatedPanel gameId={detail.gameId} categories={categories} />
          </aside>
        ) : null}
      </div>
      {manage.dialog}
    </article>
  );
}

/** Taslak ve kaldırılmış içerik herkese açık değildir; okuyucu bunu sayfanın başında görür (kaldırmada gerekçe de yazılır). */
function StatusNotice({ detail }: { detail: ContentDetail }) {
  const t = useTranslations("Content.detail");
  if (detail.status === "PUBLISHED") return null;
  const removed = detail.status === "REMOVED";
  return (
    <div role="note" className={cn(panel, "mb-6 border-s-2 p-4 text-sm", removed ? "border-s-warning" : "border-s-primary")}>
      <p className="flex items-center gap-2 font-semibold text-text-primary">
        <Icon name={removed ? "ban" : "eyeOff"} className={cn("size-4", removed ? "text-warning" : "text-brand-text")} />
        {removed ? t("removedTitle") : t("privateTitle")}
      </p>
      <p className="mt-1 leading-6 text-text-secondary">{removed ? t("removedDescription") : t("privateDescription")}</p>
      {removed && detail.removalReason ? (
        <p className="mt-2 whitespace-pre-line wrap-break-word text-text-primary">
          <span className="font-semibold">{t("removalReason")}</span> {detail.removalReason}
        </p>
      ) : null}
    </div>
  );
}

/**
 * Dil çubuğu: içerik iki dilde varsa okuma dili seçici, arayüz dilinde çeviri yokken de "ana dil gösteriliyor" notu çıkar.
 * Seçim `onReadLocale` ile üst bileşene gider ve detay o dilde yeniden okunur. Seçecek dil ve not yoksa hiçbir şey çizilmez.
 */
function LanguageBar({
  detail,
  fallbackShown,
  uiLocale,
  onReadLocale,
  label
}: {
  detail: ContentDetail;
  fallbackShown: boolean;
  uiLocale: ContentLocale;
  onReadLocale: (locale: ContentLocale) => void;
  label: (locale: ContentLocale) => string;
}) {
  const t = useTranslations("Content.detail");
  const hasChoice = detail.availableLocales.length > 1;
  if (!hasChoice && !fallbackShown) return null;
  return (
    <div className="mt-4 flex flex-wrap items-center gap-3 text-sm">
      {fallbackShown && !detail.availableLocales.includes(uiLocale) ? (
        <p className="flex items-center gap-1.5 text-text-secondary">
          <Icon name="info" className="size-4 shrink-0" />
          {t("fallbackLocale", { shown: label(detail.locale) })}
        </p>
      ) : null}
      {hasChoice ? (
        <div role="group" aria-label={t("readIn")} className="inline-flex rounded-control border border-border p-0.5">
          {detail.availableLocales.map((locale) => (
            <button
              key={locale}
              type="button"
              lang={locale}
              aria-pressed={detail.locale === locale}
              onClick={() => onReadLocale(locale)}
              className={cn(
                "min-h-9 rounded-control px-3 text-xs font-semibold transition-colors focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus",
                detail.locale === locale ? "bg-primary text-primary-foreground" : "text-text-secondary hover:text-text-primary"
              )}
            >
              {label(locale)}
            </button>
          ))}
        </div>
      ) : null}
    </div>
  );
}

/**
 * Etkinlik duyurusu bandı (CONT-19 §6): güncel durum yalnız oturumlu kullanıcıya Event'ten okunur (`GET /events/{id}`). İptal
 * ya da bitmişse uyarı satırı eklenir. Etkinlik okunamazsa (404/hata) bant yine çizilir, yalnız nötr "etkinliğe bağlı" metniyle;
 * oturumsuz ziyaretçiye giriş notu gösterilir. Aynı etkinliğin diğer duyurularına bağlantı herkese açıktır.
 */
function EventBand({ eventId, viewer }: { eventId: string; viewer: Viewer }) {
  const t = useTranslations("Content.event");
  const pathname = usePathname();
  const signedIn = viewer.status === "authenticated";
  const event = useResource(signedIn ? `event:${eventId}` : null, (signal) => fetchEvent(eventId, signal));
  // Bitiş karşılaştırması sayfanın açıldığı ana göredir (her yeniden çizimde değişmez; render sırasında saat okunmaz).
  const [openedAt] = useState(() => Date.now());
  const value = event.data ?? null;
  const ended = value && (value.status === "COMPLETED" || new Date(value.endsAt).getTime() < openedAt);
  const cancelled = value?.status === "CANCELLED";

  return (
    <section aria-label={t("label")} className={cn(panel, "mb-8 flex flex-wrap items-center justify-between gap-3 border-s-2 p-4", cancelled || ended ? "border-s-warning" : "border-s-primary")}>
      <div className="flex min-w-0 items-start gap-3">
        <Icon name="calendar" className="mt-0.5 size-5 shrink-0 text-brand-text" />
        <div className="min-w-0 text-sm">
          {value ? (
            <>
              <p className="font-semibold text-text-primary">{value.title}</p>
              <p className="mt-0.5 text-text-secondary">
                <DateText value={value.startsAt} /> – <DateText value={value.endsAt} />
              </p>
              {cancelled ? <p className="mt-1 font-semibold text-warning">{t("cancelled")}</p> : ended ? <p className="mt-1 font-semibold text-warning">{t("ended")}</p> : null}
            </>
          ) : signedIn ? (
            <p className="font-semibold text-text-primary">{event.loading ? t("loading") : t("linked")}</p>
          ) : (
            <>
              <p className="font-semibold text-text-primary">{t("linked")}</p>
              <p className="mt-0.5 text-text-secondary">
                <Link href={loginHref(pathname)} className="font-semibold text-brand-text underline-offset-4 hover:underline">
                  {t("signIn")}
                </Link>{" "}
                {t("signInHint")}
              </p>
            </>
          )}
        </div>
      </div>
      <Link href={{ pathname: "/community/news", query: { event: eventId } }} className={buttonClass("secondary", "sm")}>
        {t("related")}
      </Link>
    </section>
  );
}

/**
 * Kaynaklar (CONT-16): gövdenin altında tek satırlık sade alan — "Kaynak: <ad> (tarih)". Birden çok kaynak aynı satırda
 * virgülle sıralanır. Bağlantılar yeni sekmede, `noopener noreferrer nofollow ugc` ile açılır. Kaynak yoksa hiç çizilmez.
 */
function SourceLine({ sources, publicationDate }: { sources: ContentDetail["sources"]; publicationDate: string | null }) {
  const t = useTranslations("Content.detail");
  if (sources.length === 0 && !publicationDate) return null;
  return (
    <div className="mt-6 flex max-w-prose flex-wrap items-baseline gap-x-1.5 gap-y-1 text-sm text-text-secondary">
      {publicationDate ? <DateText value={publicationDate} /> : null}
      {sources.length > 0 ? <span id="content-sources-label" className="font-semibold text-text-primary">
        {t("sourcesLabel", { count: sources.length })}
      </span> : null}
      <ul aria-labelledby="content-sources-label" className="flex min-w-0 flex-wrap items-baseline gap-x-1.5 gap-y-1">
        {sources.map((source, index) => (
          <li key={`${index}-${source.title}`} className="min-w-0 wrap-break-word">
            {/* Bağlantı isteğe bağlıdır (V201): yoksa kaynak adı düz metindir. */}
            {source.url ? (
              <a
                href={source.url}
                target="_blank"
                rel="noopener noreferrer nofollow ugc"
                className="font-semibold text-brand-text underline decoration-brand-text/40 underline-offset-4 transition-colors hover:decoration-brand-text focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus"
              >
                {source.title || source.url}
                <span className="sr-only"> {t("newTab")}</span>
              </a>
            ) : (
              <span className="font-semibold text-text-primary">{source.title}</span>
            )}
            {index < sources.length - 1 ? "," : null}
          </li>
        ))}
      </ul>
    </div>
  );
}

/**
 * Görselin yazarın girdiği metni (V108 `alt_tr` / `alt_en`; API'de `altTr` / `altEn`). Backend'de ayrı bir "fotoğraf açıklaması"
 * alanı yoktur; bu metin hem `alt` niteliği hem de görselin altındaki görünür açıklama olarak kullanılır. Okunan dilin metni
 * öncelikli, yoksa diğer dilin metni (o zaman `lang` ona göre verilir). Metin girilmemişse açıklama yoktur.
 */
function imageCaption(image: { altTr: string | null; altEn: string | null }, locale: ContentLocale): { text: string; lang: ContentLocale } | null {
  const order: ContentLocale[] = locale === "en" ? ["en", "tr"] : ["tr", "en"];
  for (const lang of order) {
    const text = (lang === "en" ? image.altEn : image.altTr)?.trim();
    if (text) return { text, lang };
  }
  return null;
}

/** İçeriğin gösterilecek kategorileri (kampanya kendi rozetiyle gösterildiği için hariç), arayüz dilinde ad ile. */
function useVisibleCategories(codes: readonly string[]) {
  const locale = useLocale();
  const { categories } = useCategories();
  return codes
    .filter((code) => code !== CAMPAIGN_CATEGORY)
    .flatMap((code) => {
      const category = categories.find((item) => item.code === code);
      return category ? [{ code, label: categoryLabel(category, locale) }] : [];
    });
}

/**
 * İlgili oyun ve kategoriler tek panelde: oyun varsa görseli ve adı (oyun sayfasına bağlantı), altında kategoriler küçük
 * etiketler olarak. Oyun bağlanmamışsa (ya da Game Service'te bulunamazsa) boş oyun kartı çizilmez, yalnız kategoriler kalır.
 * İkisi de yoksa panel hiç çizilmez.
 */
function RelatedPanel({ gameId, categories }: { gameId: string | null; categories: ReadonlyArray<{ code: string; label: string }> }) {
  const t = useTranslations("Content.detail");
  const games = useGames([gameId]);
  const lookup = games(gameId);
  const game = gameId && lookup.state === "found" ? lookup.value : null;
  if (!game && categories.length === 0) return null;
  return (
    <section aria-labelledby="related-title" className={cn(panel, "overflow-hidden")}>
      <h2 id="related-title" className="sr-only">
        {t("related")}
      </h2>
      {game ? (
        <div className="relative">
          <Cover src={game.coverUrl} alt="" className="aspect-460/215 w-full" />
          <div className="flex items-center justify-between gap-3 px-4 pt-3">
            <div className="min-w-0">
              <p className="text-xs font-semibold text-text-secondary">{t("game")}</p>
              <p className="truncate font-display font-semibold text-text-primary">
                <Link
                  href={{ pathname: "/games/[gameId]", params: { gameId: game.gameId } }}
                  className="after:absolute after:inset-0 after:content-[''] hover:text-brand-text focus-visible:outline-none"
                >
                  {game.title}
                </Link>
              </p>
            </div>
            <Icon name="gamepad" className="size-5 shrink-0 text-brand-text" />
          </div>
        </div>
      ) : null}
      {categories.length > 0 ? (
        <div className={cn("px-4 pb-4", game ? "mt-3 border-t border-border pt-3" : "pt-4")}>
          <p id="related-categories" className="mb-2 text-xs font-semibold text-text-secondary">
            {t("categories")}
          </p>
          <ul aria-labelledby="related-categories" className="flex flex-wrap gap-1.5">
            {categories.map((category) => (
              <li key={category.code}>
                <Link
                  href={{ pathname: "/community/news", query: { categories: category.code } }}
                  className="inline-flex min-h-8 items-center rounded-control border border-border bg-surface-elevated px-2.5 text-xs font-semibold text-text-primary transition-colors hover:border-primary hover:text-brand-text focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus"
                >
                  {category.label}
                </Link>
              </li>
            ))}
          </ul>
        </div>
      ) : game ? (
        <div className="pb-4" />
      ) : null}
    </section>
  );
}

/**
 * Sahip / yönetici işlemleri (üç nokta menüsünün içeriği, onay diyaloğu ve geri bildirim). Her işlem tek uçuşludur; başarısızlıkta
 * hata metni kalır, başarı sunucu yanıtıyla görünür. Silme mevcut onay diyaloğundan geçer.
 */
function useContentManage(detail: ContentDetail, can: ReturnType<typeof permissionsFor>, onChanged: (detail: ContentDetail) => void, viewer: Viewer) {
  const t = useTranslations("Content.manage");
  const router = useRouter();
  const [confirming, setConfirming] = useState(false);
  const [reporting, setReporting] = useState(false);
  const [notice, setNotice] = useState<string | null>(null);
  // Her eylem tek uçuşludur (`useAction`); `busy` menüdeki bütün eylemleri bir arada kilitler.
  const publish = useAction(publishContent);
  const feature = useAction((id: string, on: boolean) => (on ? featureContent(id) : unfeatureContent(id)));
  const remove = useAction(deleteContent);
  const busy = publish.pending || feature.pending || remove.pending;

  async function onPublish() {
    setNotice(null);
    const result = await publish.run(detail.id);
    if (result.ok) {
      onChanged(result.value);
      setNotice(t("published"));
    }
  }

  async function onFeature() {
    setNotice(null);
    const result = await feature.run(detail.id, !detail.featured);
    if (result.ok) {
      onChanged(result.value);
      setNotice(result.value.featured ? t("featuredOn") : t("featuredOff"));
    }
  }

  async function onDelete() {
    const result = await remove.run(detail.id);
    if (result.ok) {
      setConfirming(false);
      router.replace("/community/news");
    }
  }

  // Menü yalnız yetkili olunan eylemleri içerir (yetki arayüz ipucudur; sunucu yine 403/404 verir).
  const actions: ContentAction[] = [];
  if (can.edit) actions.push({ id: "edit", label: t("edit"), icon: "pencil", href: { pathname: "/community/news/edit/[contentId]", params: { contentId: detail.id } } });
  if (can.publish) actions.push({ id: "publish", label: publish.pending ? t("publishing") : t("publish"), icon: "send", onSelect: onPublish, disabled: busy });
  if (can.feature) actions.push({ id: "feature", label: detail.featured ? t("unfeature") : t("feature"), icon: "star", onSelect: onFeature, disabled: busy });
  if (can.remove) actions.push({ id: "delete", label: t("delete"), icon: "trash", danger: true, onSelect: () => setConfirming(true), disabled: busy });
  // Raporlama: giriş yapmış, haberin sahibi olmayan kişi yayımlanmış haberi raporlar.
  if (viewer.status === "authenticated" && viewer.accountId !== detail.authorId && detail.status === "PUBLISHED") {
    actions.push({ id: "report", label: t("report"), icon: "flag", onSelect: () => setReporting(true) });
  }

  // Menü dışındaki geri bildirim: kampanya kilidi notu, eylem hataları ve ekran okuyucuya duyurulan başarı mesajı.
  const feedback = (
    <>
      {detail.campaign && !can.edit && can.remove ? <p className="mt-3 text-xs leading-5 text-text-secondary">{t("campaignLocked")}</p> : null}
      <ActionError error={publish.error} operation="publish" className="mt-3" />
      <ActionError error={feature.error} operation="feature" className="mt-3" />
      <p role="status" className={cn("text-sm font-semibold text-success", notice ? "mt-3" : "sr-only")}>
        {notice}
      </p>
    </>
  );

  const reportDialog = (
    <NewsReportDialog
      open={reporting}
      title={t("reportTitle")}
      send={(reason, note) => reportContent(detail.id, reason, note)}
      onClose={() => setReporting(false)}
    />
  );

  const deleteDialog = confirming ? (
    <ConfirmDialog
      title={t("deleteTitle")}
      description={t("deleteDescription")}
      confirmLabel={remove.pending ? t("deleting") : t("deleteConfirm")}
      cancelLabel={t("cancel")}
      tone="danger"
      busy={remove.pending}
      onConfirm={onDelete}
      onCancel={() => {
        remove.clearError();
        setConfirming(false);
      }}
    >
      <ActionError error={remove.error} operation="delete" className="mt-3" />
    </ConfirmDialog>
  ) : null;

  const dialog = (
    <>
      {reportDialog}
      {deleteDialog}
    </>
  );

  return { actions, feedback, dialog };
}
