import type { IconName } from "@/shared/components/ui/icons";
import type { AppPathname } from "@/shared/lib/i18n/routing";

/**
 * Global kenar çubuğu navigasyonu: 12 öğe: 3 grup (Genel, Sosyal, Donanım & Performans) ve alta sabit Mesajlar.
 * Ayarlar bağlantısı ve daralt/genişlet alt bölümdedir; ana listede yer almaz.
 *
 * - Menü, backend servislerine değil kullanıcının göreceği işlevlere göre kurulur; `service`
 *   yalnız hangi servisin ileride bu öğeyi besleyeceğini belgeler.
 * - Öğe, `href` taşıyorsa kullanılabilirdir. `href` olmayan öğe henüz yayınlanmamıştır:
 *   "Yakında" olarak, tıklanamaz biçimde gösterilir (kırık link ve sahte sayfa üretilmez).
 * - Bir özelliği açmak için yalnız ilgili öğeye gerçek rotasını `href` olarak yazmak yeterlidir:
 *   "Yakında" etiketi kalkar, bağlantı etkinleşir, aktif sayfa vurgusu otomatik çalışır.
 * - Menüye eklenmeyen servisler: auth, user, mail (mevcut akışlara gömülü), notification
 *   (navbar bildirimleri), admin (yalnız yetkililer için ayrı yüzey).
 * - Arkadaşlar ve Sana Özel kenar çubuğunda değil, navbar kullanıcı menüsünde yer alır (Arkadaşlar ayrıca profil
 *   sayfasının sekmesindedir). Sana Özel footer'da bağlantı olarak kaldığı için `forYouNavigation` ayrıca dışa aktarılır.
 * - Donanım Detayı katalogdan açılır; ayrı menü öğesi değildir.
 */
export type NavLabelKey =
  | "home"
  | "games"
  | "library"
  | "reviews"
  | "news"
  | "forYou"
  | "community"
  | "messages"
  | "findTeam"
  | "events"
  | "hardware"
  | "campaigns"
  | "performance"
  | "settings";

export type NavGroupId = "general" | "social" | "hardware";

export type NavItem = {
  id: string;
  labelKey: NavLabelKey;
  icon: IconName;
  /** Yalnız gerçekten var olan rota (dahili yol, `routing.ts` anahtarı). Yoksa öğe "Yakında" durumundadır. */
  href?: AppPathname;
  /** Öğeyi ileride besleyecek backend servisi (belgeleme amaçlıdır; arayüzde gösterilmez). */
  service?: string;
};

export type NavGroup = {
  id: NavGroupId;
  labelKey: NavGroupId;
  items: readonly NavItem[];
};

export const navigationGroups: readonly NavGroup[] = [
  {
    id: "general",
    labelKey: "general",
    items: [
      { id: "home", labelKey: "home", icon: "home", href: "/" },
      { id: "games", labelKey: "games", icon: "gamepad", service: "game-service", href: "/games" },
      { id: "library", labelKey: "library", icon: "library", service: "library-service", href: "/library" },
      { id: "reviews", labelKey: "reviews", icon: "star", service: "review-service", href: "/reviews" }
    ]
  },
  {
    id: "social",
    labelKey: "social",
    items: [
      { id: "community", labelKey: "community", icon: "users", service: "community-service", href: "/community" },
      { id: "findTeam", labelKey: "findTeam", icon: "usersRound", service: "lfp-service", href: "/find-team" },
      { id: "events", labelKey: "events", icon: "calendar", service: "event-service", href: "/events" }
    ]
  },
  {
    id: "hardware",
    labelKey: "hardware",
    items: [
      { id: "hardware", labelKey: "hardware", icon: "cpu", service: "hardware-service", href: "/hardware" },
      { id: "campaigns", labelKey: "campaigns", icon: "tag", service: "hardware-service", href: "/hardware/campaigns" },
      {
        id: "performance",
        labelKey: "performance",
        icon: "chart",
        service: "performance-service",
        href: "/performance"
      }
    ]
  }
];

/**
 * Sana Özel: kenar çubuğunda değil kullanıcı menüsünde durur; footer bağlantısı ve etiketi bu öğeden okunur.
 * `primaryNavigation` içinde olmadığı için kenar çubuğu sayımına ve aktif öğe vurgusuna girmez.
 */
export const forYouNavigation: NavItem = {
  id: "forYou",
  labelKey: "forYou",
  icon: "sparkles",
  service: "recommendation-service",
  href: "/for-you"
};

/**
 * Haberler: kenar çubuğunda ayrı öğe DEĞİLDİR (2026-12-19); Topluluk sayfasının "Haberler" sekmesidir. Footer bağlantısı ve
 * etiketi bu öğeden okunur. `primaryNavigation` içinde olmadığı için kenar çubuğunda görünmez.
 */
export const newsNavigation: NavItem = {
  id: "news",
  labelKey: "news",
  icon: "newspaper",
  service: "content-service",
  href: "/community/news"
};

/** Alt bölüm: Mesajlar kayan menüde değil, Ayarlar'ın hemen üstünde sabit durur. */
export const messagesNavigation: NavItem = {
  id: "messages",
  labelKey: "messages",
  icon: "messages",
  service: "messaging-service",
  href: "/messages"
};

/** Tüm gezinme öğeleri (grup sırasıyla, en sonda alta sabit Mesajlar). */
export const primaryNavigation: readonly NavItem[] = [
  ...navigationGroups.flatMap((group) => group.items),
  messagesNavigation
];

/** Alt bölüm: Ayarlar ayrı bir sayfadır (diyalog değil); ana gezinme listesinde yer almaz. */
export const settingsNavigation: NavItem = {
  id: "settings",
  labelKey: "settings",
  icon: "settings",
  href: "/settings"
};

/** Öğe yalnız gerçek bir rotaya sahipse kullanılabilir; aksi hâlde "Yakında" gösterilir. */
export function isNavItemAvailable(item: NavItem): item is NavItem & { href: AppPathname } {
  return item.href !== undefined;
}

export function isActivePath(pathname: string, href: string): boolean {
  if (href === "/") {
    return pathname === "/";
  }
  return pathname === href || pathname.startsWith(`${href}/`);
}

export function findActiveItem(
  pathname: string,
  items: readonly NavItem[] = primaryNavigation
): NavItem | undefined {
  return items.filter((item) => item.href && isActivePath(pathname, item.href))
    .sort((left, right) => (right.href?.length ?? 0) - (left.href?.length ?? 0))[0];
}
