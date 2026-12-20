import { defineRouting } from "next-intl/routing";
import { defaultLocale, localeCookieName, locales } from "./config";

/**
 * Dil önekli rota sözleşmesi (tek strateji): her URL dil önekiyle başlar (`/tr/...`, `/en/...`).
 *
 * - Anahtarlar DAHİLİ yollardır (klasör adları, `src/app/[locale]/(public)/...`). Kod, link ve test
 *   her zaman bu dahili yolu kullanır; kullanıcıya görünen adres `pathnames` ile dil bazında üretilir.
 * - Türkçe sitede Türkçe slug: `/tr/hakkimizda`, `/tr/sss`, `/tr/iletisim`, `/tr/ayarlar`, `/tr/yasal/...`.
 *   İngilizce sitede İngilizce slug: `/en/about`, `/en/faq`, `/en/contact`, `/en/settings`, `/en/legal/...`.
 * - Yeni sayfa eklerken önce klasörü aç, sonra buraya iki dilde slug yaz (`pages.ts` ile birlikte).
 * - Dil çerezi adı eski sözleşmeyle aynı (`locale`); next-intl proxy'si onu yönetir.
 */
export const pathnames = {
  "/": "/",
  "/library": { tr: "/kutuphane", en: "/library" },
  "/library/favorites": { tr: "/kutuphane/favoriler", en: "/library/favorites" },
  "/library/completed": { tr: "/kutuphane/bitirilenler", en: "/library/completed" },
  "/library/add": { tr: "/kutuphane/oyun-ekle", en: "/library/add" },
  "/library/privacy": { tr: "/kutuphane/gizlilik", en: "/library/privacy" },
  "/library/users/[userId]": { tr: "/kutuphane/oyuncu/[userId]", en: "/library/users/[userId]" },
  "/reviews": { tr: "/incelemeler", en: "/reviews" },
  "/reviews/mine": { tr: "/incelemeler/incelemelerim", en: "/reviews/mine" },
  "/reviews/games/[gameId]": { tr: "/incelemeler/oyun/[gameId]", en: "/reviews/games/[gameId]" },
  "/reviews/games/[gameId]/write": { tr: "/incelemeler/oyun/[gameId]/yaz", en: "/reviews/games/[gameId]/write" },
  "/reviews/games/[gameId]/statistics": { tr: "/incelemeler/oyun/[gameId]/istatistikler", en: "/reviews/games/[gameId]/statistics" },
  "/reviews/[reviewId]": { tr: "/incelemeler/[reviewId]", en: "/reviews/[reviewId]" },
  "/games": { tr: "/oyunlar", en: "/games" },
  "/games/manage": { tr: "/oyunlar/yonetim", en: "/games/manage" },
  "/games/[gameId]": { tr: "/oyunlar/[gameId]", en: "/games/[gameId]" },
  "/about": { tr: "/hakkimizda", en: "/about" },
  "/faq": { tr: "/sss", en: "/faq" },
  "/contact": { tr: "/iletisim", en: "/contact" },
  "/settings": { tr: "/ayarlar", en: "/settings" },
  "/friends": { tr: "/arkadaslar", en: "/friends" },
  "/friends/requests": { tr: "/arkadaslar/istekler", en: "/friends/requests" },
  "/friends/sent": { tr: "/arkadaslar/gonderilenler", en: "/friends/sent" },
  "/friends/blocked": { tr: "/arkadaslar/engellenenler", en: "/friends/blocked" },
  "/messages": { tr: "/mesajlar", en: "/messages" },
  "/find-team": { tr: "/takim-bul", en: "/find-team" },
  "/find-team/new": { tr: "/takim-bul/ilan-olustur", en: "/find-team/new" },
  "/find-team/mine": { tr: "/takim-bul/ilanlarim", en: "/find-team/mine" },
  "/find-team/[listingId]/edit": { tr: "/takim-bul/[listingId]/duzenle", en: "/find-team/[listingId]/edit" },
  "/profile": { tr: "/profil", en: "/profile" },
  "/profile/edit": { tr: "/profil/duzenle", en: "/profile/edit" },
  "/profile/settings": { tr: "/profil/ayarlar", en: "/profile/settings" },
  "/players": { tr: "/oyuncular", en: "/players" },
  "/players/[userId]": { tr: "/oyuncular/[userId]", en: "/players/[userId]" },
  "/onboarding": { tr: "/baslangic", en: "/onboarding" },
  "/login": { tr: "/giris", en: "/login" },
  "/register": { tr: "/kayit", en: "/register" },
  "/verify-email": { tr: "/eposta-dogrulama", en: "/verify-email" },
  "/forgot-password": { tr: "/sifremi-unuttum", en: "/forgot-password" },
  // Auth e-postalarındaki bağlantı yolu (dil öneksiz, token URL parçasında); docs-auth/AUTH_REHBERI.md §8.
  "/auth/reset-password": { tr: "/auth/sifre-sifirla", en: "/auth/reset-password" },
  "/account/cancel-deletion": { tr: "/hesap/silmeyi-iptal-et", en: "/account/cancel-deletion" },
  "/account/delete": { tr: "/hesap/sil", en: "/account/delete" },
  "/auth/callback": { tr: "/auth/geri-donus", en: "/auth/callback" },
  "/for-you": { tr: "/sana-ozel", en: "/for-you" },
  "/for-you/games": { tr: "/sana-ozel/oyunlar", en: "/for-you/games" },
  "/for-you/hardware": { tr: "/sana-ozel/donanim", en: "/for-you/hardware" },
  "/for-you/friends": { tr: "/sana-ozel/arkadaslar", en: "/for-you/friends" },
  "/for-you/players": { tr: "/sana-ozel/oyuncular", en: "/for-you/players" },
  "/for-you/events": { tr: "/sana-ozel/etkinlikler", en: "/for-you/events" },
  "/for-you/history": { tr: "/sana-ozel/gecmis", en: "/for-you/history" },
  "/for-you/history/[runId]": { tr: "/sana-ozel/gecmis/[runId]", en: "/for-you/history/[runId]" },
  "/performance/dashboard": { tr: "/performans/panel", en: "/performance/dashboard" },
  "/performance": { tr: "/performans", en: "/performance" },
  "/hardware": { tr: "/donanimlar", en: "/hardware" },
  "/hardware/campaigns": { tr: "/donanimlar/kampanyalar", en: "/hardware/campaigns" },
  "/hardware/campaigns/new": { tr: "/donanimlar/kampanyalar/yeni", en: "/hardware/campaigns/new" },
  "/hardware/campaigns/[dealId]": { tr: "/donanimlar/kampanyalar/[dealId]", en: "/hardware/campaigns/[dealId]" },
  "/hardware/campaigns/[dealId]/edit": { tr: "/donanimlar/kampanyalar/[dealId]/duzenle", en: "/hardware/campaigns/[dealId]/edit" },
  "/hardware/compare": { tr: "/donanimlar/karsilastir", en: "/hardware/compare" },
  "/hardware/[productId]": { tr: "/donanimlar/[productId]", en: "/hardware/[productId]" },
  "/profile/computers": { tr: "/profil/bilgisayarlarim", en: "/profile/computers" },
  "/community": { tr: "/topluluk", en: "/community" },
  "/admin/moderation": { tr: "/yonetim/moderasyon", en: "/admin/moderation" },
  "/community/new": { tr: "/topluluk/yeni", en: "/community/new" },
  "/community/mine": { tr: "/topluluk/gonderilerim", en: "/community/mine" },
  "/community/mine/reposts": { tr: "/topluluk/gonderilerim/yeniden-paylasimlarim", en: "/community/mine/reposts" },
  "/community/forums": { tr: "/topluluk/forumlar", en: "/community/forums" },
  "/community/forums/[forumId]": { tr: "/topluluk/forumlar/[forumId]", en: "/community/forums/[forumId]" },
  "/community/forums/[forumId]/new": { tr: "/topluluk/forumlar/[forumId]/yeni-konu", en: "/community/forums/[forumId]/new" },
  "/community/posts/[postId]": { tr: "/topluluk/gonderi/[postId]", en: "/community/posts/[postId]" },
  "/community/users/[userId]": { tr: "/topluluk/oyuncu/[userId]", en: "/community/users/[userId]" },
  // Haberler Topluluk'un sekmesidir (2026-12-19). Eski /news adresleri buralara kalıcı yönlenir.
  "/community/news": { tr: "/topluluk/haberler", en: "/community/news" },
  "/community/news/new": { tr: "/topluluk/haberler/paylas", en: "/community/news/new" },
  "/community/news/announcements/new": { tr: "/topluluk/haberler/duyuru/paylas", en: "/community/news/announcements/new" },
  "/community/news/edit/[contentId]": { tr: "/topluluk/haberler/duzenle/[contentId]", en: "/community/news/edit/[contentId]" },
  "/community/news/[contentId]": { tr: "/topluluk/haberler/[contentId]", en: "/community/news/[contentId]" },
  "/events": { tr: "/etkinlikler", en: "/events" },
  "/events/calendar": { tr: "/etkinlikler/takvim", en: "/events/calendar" },
  "/events/mine": { tr: "/etkinlikler/katilimlarim", en: "/events/mine" },
  "/events/new": { tr: "/etkinlikler/yeni", en: "/events/new" },
  "/events/[eventId]": { tr: "/etkinlikler/[eventId]", en: "/events/[eventId]" },
  "/events/[eventId]/edit": { tr: "/etkinlikler/[eventId]/duzenle", en: "/events/[eventId]/edit" },
  "/news": { tr: "/haberler", en: "/news" },
  "/news/announcements": { tr: "/haberler/duyurular", en: "/news/announcements" },
  "/news/announcements/new": { tr: "/haberler/duyurular/yeni", en: "/news/announcements/new" },
  "/news/mine": { tr: "/haberler/iceriklerim", en: "/news/mine" },
  "/news/drafts": { tr: "/haberler/taslaklarim", en: "/news/drafts" },
  "/news/new": { tr: "/haberler/yeni", en: "/news/new" },
  "/news/edit/[contentId]": { tr: "/haberler/duzenle/[contentId]", en: "/news/edit/[contentId]" },
  "/news/[contentId]": { tr: "/haberler/[contentId]", en: "/news/[contentId]" },
  "/legal/kvkk": { tr: "/yasal/kvkk", en: "/legal/kvkk" },
  "/legal/privacy": { tr: "/yasal/gizlilik", en: "/legal/privacy" },
  "/legal/terms": { tr: "/yasal/kullanim-kosullari", en: "/legal/terms" },
  "/legal/cookies": { tr: "/yasal/cerezler", en: "/legal/cookies" }
} as const;

/** Uygulamadaki dahili sayfa yolu (ör. "/about"); görünen adres dile göre değişir. */
export type AppPathname = Exclude<keyof typeof pathnames, `${string}[${string}`>;

export const routing = defineRouting({
  locales,
  defaultLocale,
  localePrefix: "always",
  localeCookie: {
    name: localeCookieName,
    maxAge: 60 * 60 * 24 * 365,
    sameSite: "lax"
  },
  pathnames
});
