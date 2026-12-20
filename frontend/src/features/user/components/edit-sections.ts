import { sectionSlug } from "./section-slugs";

/** Profil düzenleme sayfasının bölümleri; sayfadaki `id`leri dile göre `sectionSlug` verir. */
export const EDIT_SECTIONS = ["images", "info", "prefs"] as const;
/** Düzenleme sayfası bölüm anahtarı. */
export type EditSection = (typeof EDIT_SECTIONS)[number];

/** Düzenleme sayfasındaki bir bölüme giden bağlantı (tipli yol + dile göre çapa). */
export function editHref(section: EditSection, locale: string) {
  return { pathname: "/profile/edit", hash: sectionSlug(section, locale) } as const;
}
