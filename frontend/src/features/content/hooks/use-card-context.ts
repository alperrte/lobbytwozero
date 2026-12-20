"use client";

import { useLocale } from "next-intl";
import { fetchCategories } from "../services/content-api";
import type { CardContext, Category } from "../types/content.types";
import { useAuthors, useGames } from "./use-directory";
import { useResource } from "./use-resource";

/** Sabit kategori listesi (herkese açık). Okunamazsa kartlarda kategori adı gösterilmez; içerik yine görünür. */
export function useCategories() {
  const resource = useResource<Category[]>("content-categories", (signal) => fetchCategories(signal));
  return { categories: resource.data ?? [], loading: resource.loading, error: resource.error, reload: resource.reload };
}

/** Kategorinin arayüz dilindeki adı. */
export function categoryLabel(category: Category, locale: string): string {
  return locale === "en" ? category.nameEn : category.nameTr;
}

/**
 * Ekrandaki kartların ortak bağlamı: yazarlar ve oyunlar sayfa başına TOPLU okunur (kart başına istek yok), kategori adları
 * arayüz dilindedir. Aynı ekranın bütün listeleri tek bağlamı paylaşır.
 */
export function useCardContext(cards: ReadonlyArray<{ authorId: string; gameId: string | null }>): CardContext & { categories: Category[] } {
  const locale = useLocale();
  const { categories } = useCategories();
  const authors = useAuthors(cards.map((card) => card.authorId));
  const games = useGames(cards.map((card) => card.gameId));
  // Kategori adı araması her kartta tekrarlandığı için kod → kategori haritası bir kez kurulur.
  const byCode = new Map(categories.map((category) => [category.code, category]));
  return {
    categories,
    author: (id) => authors(id),
    game: (id) => games(id),
    categoryName: (code) => {
      const category = byCode.get(code);
      return category ? categoryLabel(category, locale) : null;
    }
  };
}
