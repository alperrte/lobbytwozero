import type { Lookup } from "../hooks/use-directory";
import type { AuthorCard, GameCard } from "../types/content.types";

/**
 * Ekrandaki kartların ortak bağlamı (yazar, oyun ve kategori adı). Kartın kendisi `news-post-card.tsx` içindedir (Topluluk
 * gönderi kartıyla aynı düzen); eski ızgara/öne çıkan kartları Haberler Topluluk'a taşınınca kaldırıldı (2026-12-19).
 */
export type CardContext = {
  author: (id: string) => Lookup<AuthorCard>;
  game: (id: string | null) => Lookup<GameCard>;
  categoryName: (code: string) => string | null;
};
