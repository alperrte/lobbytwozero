import { getLocale } from "next-intl/server";
import { redirect } from "@/shared/lib/i18n/navigation";

type SearchParams = Promise<Record<string, string | string[] | undefined>>;

/** Yalnız yeni akışın anladığı süzgeçler taşınır (arama, kategori, oyun, dönem, etkinlik). */
const KEPT = ["q", "category", "categories", "game", "period", "event"] as const;

/** Eski "Haberler ve Duyurular" adresi: haberler Topluluk → Haberler sekmesindedir (2026-12-19). */
export default async function LegacyNewsPage({ searchParams }: { searchParams: SearchParams }) {
  const raw = await searchParams;
  const query = Object.fromEntries(
    KEPT.flatMap((key) => {
      const value = raw[key];
      const text = Array.isArray(value) ? value.join(",") : value;
      return text ? [[key === "category" ? "categories" : key, text]] : [];
    })
  );
  return redirect({ href: { pathname: "/community/news", query }, locale: await getLocale() });
}
