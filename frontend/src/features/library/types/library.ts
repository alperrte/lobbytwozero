export type LibraryEntry = {
  id: string; gameId: string; inCollection: boolean; favorite: boolean; completed: boolean;
  addedAt: string; updatedAt: string; version: number;
};
export type LibraryGame = {
  gameId: string; title: string | null; coverUrl: string | null; origin: string | null;
  metadataCompleteness: string | null; gameType: string | null;
  status: "AVAILABLE" | "UNAVAILABLE" | "TEMPORARILY_UNAVAILABLE";
  metadataSource: "LIVE" | "LAST_KNOWN" | "NONE"; metadataRefreshedAt: string | null;
};
export type LibraryItem = { entry: LibraryEntry; game: LibraryGame };
export type LibraryPage = { items: LibraryItem[]; page: number; size: number; totalElements: number; metadataPartial: boolean };
export type LibraryStatistics = { totalGames: number; favoriteGames: number; completedGames: number };
export type LibraryQuery = { favorite?: boolean; completed?: boolean; sort: "ADDED_AT" | "TITLE"; direction: "ASC" | "DESC"; page: number; size: number };
/** Tek oyunun çağıran kullanıcıya ait durumu (`GET /api/v1/library/entries/{gameId}/state`); kayıt yoksa üçü de `false`. */
export type LibraryGameState = { gameId: string; inCollection: boolean; favorite: boolean; completed: boolean };
export type LibraryMutation =
  | { kind: "add" | "remove"; gameId: string }
  | { kind: "favorite" | "completed"; gameId: string; enabled: boolean };
export type LibraryResource =
  | { kind: "collection"; query: LibraryQuery }
  | { kind: "statistics" }
  | { kind: "profile"; userId: string; page: number; size: number }
  | { kind: "gameState"; gameId: string };
