import type { Metadata } from "next";
import { getLocale, getTranslations } from "next-intl/server";
import { notFound } from "next/navigation";
import {
  ContentDetailScreen,
  fetchPublicAuthorName,
  fetchPublishedContent,
  isContentId,
  type ContentDetail,
  type ContentLocale
} from "@/features/content";
import { SITE_NAME, formatPageTitle, getSiteUrl } from "@/shared/config/site";
import { getPathname } from "@/shared/lib/i18n/navigation";

type Props = { params: Promise<{ contentId: string }> };

/** Arama sonucu ve paylaşım açıklaması için en çok karakter. */
const DESCRIPTION_MAX = 160;
/** schema.org `headline` en çok 110 karakter önerir; uzun başlık yapılandırılmış veride kısaltılır. */
const HEADLINE_MAX = 110;

/** Meta açıklaması: özet, yoksa gövdenin başı; boşluklar tek boşluğa indirilir ve uzunsa `…` ile kısaltılır. */
function describe(detail: ContentDetail): string {
  const source = (detail.summary?.trim() || detail.body?.trim() || "").replace(/\s+/g, " ");
  return source.length > DESCRIPTION_MAX ? `${source.slice(0, DESCRIPTION_MAX - 1).trimEnd()}…` : source;
}

/** İçeriğin verilen dildeki yerelleştirilmiş yolu (canonical ve hreflang adresleri için). */
const pathFor = (contentId: string, locale: ContentLocale) =>
  getPathname({ href: { pathname: "/community/news/[contentId]", params: { contentId } }, locale });

/**
 * Haber / duyuru detayı metadata'sı. Yalnız YAYIMLANMIŞ içerik misafir olarak (çerezsiz) okunur; taslak, kaldırılmış ya da
 * okunamayan içerik `noindex` alır ve başlığı/özeti metadata'ya taşınmaz. Canonical ve hreflang yalnız doğrulanmış site
 * kökü varsa ve yalnız içeriğin gerçekten bulunduğu diller için yazılır.
 */
export async function generateMetadata({ params }: Props): Promise<Metadata> {
  const { contentId } = await params;
  const locale = (await getLocale()) as ContentLocale;
  const t = await getTranslations("Content.meta");
  const detail = isContentId(contentId) ? await fetchPublishedContent(contentId, locale) : null;
  if (!detail) {
    return { title: t("detail.title"), robots: { index: false, follow: false } };
  }

  const description = describe(detail);
  const siteUrl = getSiteUrl();
  // İlk görsel paylaşım önizlemesinin kapağıdır; görsel yoksa küçük (görselsiz) kart türü kullanılır.
  const cover = detail.images[0];
  const images = cover ? [{ url: cover.src, width: cover.width || undefined, height: cover.height || undefined }] : undefined;
  // Arayüz dilinde çeviri yoksa ana dil gösterilir: canonical o zaman içeriğin gösterilen dilindeki adrestir.
  const canonicalLocale = detail.availableLocales.includes(locale) ? locale : detail.locale;

  return {
    title: detail.title,
    description,
    // Topluluk (dashboard) grubu varsayılan olarak `noindex`tir; yayımlanmış haber herkese açık ve indekslenebilir kalır.
    robots: { index: true, follow: true },
    ...(siteUrl
      ? {
          alternates: {
            canonical: pathFor(detail.id, canonicalLocale),
            languages: {
              ...Object.fromEntries(detail.availableLocales.map((target) => [target, pathFor(detail.id, target)])),
              "x-default": pathFor(detail.id, detail.availableLocales[0] ?? detail.locale)
            }
          }
        }
      : {}),
    openGraph: {
      type: "article",
      title: formatPageTitle(detail.title),
      description,
      locale: detail.locale === "tr" ? "tr_TR" : "en_US",
      publishedTime: detail.publishedAt ?? undefined,
      modifiedTime: detail.updatedAt || undefined,
      ...(images ? { images } : {})
    },
    twitter: {
      card: images ? "summary_large_image" : "summary",
      title: formatPageTitle(detail.title),
      description,
      ...(images ? { images: images.map((image) => image.url) } : {})
    }
  };
}

/** Yapılandırılmış veri (schema.org NewsArticle). `<` kaçırılır: içerik metni betik bloğunu kapatamaz. */
function JsonLd({ detail, authorName, url }: { detail: ContentDetail; authorName: string | null; url: string | null }) {
  const official = detail.type === "ANNOUNCEMENT";
  const data = {
    "@context": "https://schema.org",
    "@type": "NewsArticle",
    headline: detail.title.slice(0, HEADLINE_MAX),
    description: describe(detail) || undefined,
    inLanguage: detail.locale,
    datePublished: detail.publishedAt ?? undefined,
    dateModified: detail.updatedAt || detail.publishedAt || undefined,
    image: detail.images.length > 0 ? detail.images.map((image) => image.src) : undefined,
    author: official || !authorName ? { "@type": "Organization", name: SITE_NAME } : { "@type": "Person", name: authorName },
    publisher: { "@type": "Organization", name: SITE_NAME },
    ...(url ? { mainEntityOfPage: { "@type": "WebPage", "@id": url }, url } : {})
  };
  return <script type="application/ld+json" dangerouslySetInnerHTML={{ __html: JSON.stringify(data).replace(/</g, "\\u003c") }} />;
}

/**
 * Topluluk → Haberler → haber detayı. Yayımlanmış içerik sunucuda misafir olarak okunur (SEO, ilk HTML); oy, yorum ve
 * yönetim istemcide, oturumla çalışır. Kimlik biçimi geçersizse 404; içerik okunamazsa (taslak, kaldırılmış, yetkisiz) sayfa yine
 * açılır ve istemci ekranı oturumla yeniden okuyup durumu gösterir.
 */
export default async function NewsDetailPage({ params }: Props) {
  const { contentId } = await params;
  if (!isContentId(contentId)) notFound();
  const locale = (await getLocale()) as ContentLocale;
  const detail = await fetchPublishedContent(contentId, locale);
  const official = detail?.type === "ANNOUNCEMENT";
  // Resmî duyuruda yazar adı sorgulanmaz (yapılandırılmış veride yayıncı kuruluş yazar sayılır).
  const authorName = detail && !official ? await fetchPublicAuthorName(detail.authorId) : null;
  const siteUrl = getSiteUrl();
  const url = detail && siteUrl ? new URL(pathFor(detail.id, detail.locale), siteUrl).toString() : null;

  return (
    <>
      {detail ? <JsonLd detail={detail} authorName={authorName} url={url} /> : null}
      <ContentDetailScreen contentId={contentId} initial={detail} />
    </>
  );
}
