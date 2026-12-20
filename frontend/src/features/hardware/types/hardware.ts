export const categories = ["CPU", "GPU", "RAM", "MOTHERBOARD", "STORAGE", "COOLING", "PSU", "MONITOR", "KEYBOARD", "MOUSE", "HEADSET", "OTHER"] as const;
export type Category = (typeof categories)[number];
// Katalog vitrininde yalnız bu beş kategori ve bu sırayla gösterilir (backend diğer kategorileri korur).
export const catalogCategories: Category[] = ["CPU", "GPU", "MOTHERBOARD", "RAM", "STORAGE"];
export type DeviceType = "DESKTOP" | "LAPTOP" | "OTHER";
/** Atölye sahnesindeki kasa rengi (V193). Eski kayıtlar sunucuda BLACK olarak gelir. */
export const caseColors = ["BLACK", "WHITE", "GRAPHITE", "RED"] as const;
export type CaseColor = (typeof caseColors)[number];
export type Visibility = "PRIVATE" | "FRIENDS" | "PUBLIC";
export const privacyFields = ["PROFILE_NAME", "DEVICE_TYPE", "COMPONENT_MODEL", "COMPONENT_BRAND", "COMPONENT_QUANTITY", "TECHNICAL_SPECIFICATIONS"] as const;
export type PrivacyField = (typeof privacyFields)[number];
export type Page<T> = { items: T[]; page: number; size: number; totalElements: number; totalPages: number };
export const specKeys = ["capacityGb", "clockMhz", "coreCount", "powerWatts", "memoryType", "socket", "interfaceType", "formFactor"] as const;
export type Specifications = { capacityGb: number | null; clockMhz: number | null; coreCount: number | null; powerWatts: number | null; memoryType: string | null; socket: string | null; interfaceType: string | null; formFactor: string | null };
export type FilterOption = { value: string; label: string; count: number };
export type FilterOptions = Record<string, FilterOption[]>;
export type CatalogFacets = { category: Category; facets: FilterOptions };
export type Brand = { id: string; name: string; status: "ACTIVE" | "ARCHIVED"; version: number };
export type TypedValue = { number: number | null; text: string | null; unit: string | null; featureId?: string | null };
export type ProductSource = { provider?: string; brand?: string; typedSpecifications?: Record<string, TypedValue> | null } | null;
export type CatalogReviewSummary = { reviewCount: number; averageRating: number | null };
export type Product = { id: string; category: Category; model: string; brands: Brand[]; specifications: Specifications; status: "ACTIVE" | "ARCHIVED"; version: number; source?: ProductSource; reviewSummary?: CatalogReviewSummary };
export type Profile = { id: string; name: string; deviceType: DeviceType; caseColor: CaseColor; source: string; version: number; createdAt: string; updatedAt: string };
export type Component = { id: string; category: Category; productId: string | null; brandId: string | null; modelName: string; brandName: string | null; quantity: number; source: string; version: number; specifications: Specifications };
export type ProfileDetail = { profile: Profile; components: Component[]; page: number; size: number; totalComponents: number; totalPages: number };
export type Privacy = { profileId: string; profileVersion: number; visibility: Visibility; fields: Partial<Record<PrivacyField, Visibility>>; categories: Partial<Record<Category, Visibility>> };
export type Statistics = { totalProfiles: number; profilesByDeviceType: Partial<Record<DeviceType, number>>; totalComponentEntries: number; totalComponentUnits: number; componentsByCategory: Partial<Record<Category, { entries: number; units: number }>>; recordedRamCapacityGb: number; ramUnitsWithoutCapacity: number; recordedStorageCapacityGb: number; storageUnitsWithoutCapacity: number };
/** `GET /reviews/mine` öğesindeki ürün özeti. Ürün satırı bulunamazsa sunucu `product` alanını null döner. */
export type ReviewProductSummary = { productName: string; brandName: string | null; category: Category };
/** `authorId` yazarın hesap kimliğidir; ad/avatar User toplu kartıyla çözülür. `product` yalnız `/reviews/mine`'da dolar. */
export type Review = { id: string; productId: string; authorId: string; body: string; rating: number | null; status: "VISIBLE" | "HIDDEN" | "DELETED"; version: number; ownedByActor: boolean; createdAt: string; updatedAt: string; product?: ReviewProductSummary | null };
export type ReviewPage = Page<Review> & { summary: { ratedReviews: number; averageRating: number | null } };
export type Campaign = { id: string; productId: string; title: string; sourceName: string; sourceUrl: string; originalPrice: number; salePrice: number; currency: string; discountPercent: number; startsAt: string; endsAt: string; observedAt: string; status: "ACTIVE" | "ARCHIVED"; version: number };
export type TechnicalItem = { id: string; category: Category; modelName: string; quantity: number | null; specifications: Specifications };
export type Comparison<T = TechnicalItem> = { left: T; right: T };
export type InsightPreference = "HIGHER" | "LOWER" | "MATCH";
export type InsightStatus = "LEADER" | "TIE" | "INCOMPLETE" | "CONFLICT" | "MATCH" | "MISMATCH";
export type InsightValue = { productId: string; number: number | null; text: string | null };
/** Tek ölçütün kayıtlı değerlerden çıkarılan karşılaştırması; genel performans veya genel kazanan içermez. */
export type CriterionInsight = {
  criterion: string; unit: string | null; preference: InsightPreference; status: InsightStatus;
  leaderProductIds: string[]; missingProductIds: string[]; values: InsightValue[];
};
export type ComparisonInsights = { category: Category; productIds: string[]; overall: "NO_SINGLE_WINNER" | "INSUFFICIENT_DATA"; criteria: CriterionInsight[] };
export type ProfileComparisonItem = { profileId: string; deviceType: DeviceType; categories: Partial<Record<Category, { entries: number; units: number }>>; ram: { knownCapacityGb: number; unitsWithoutCapacity: number }; storage: { knownCapacityGb: number; unitsWithoutCapacity: number } };
export type ComponentInput = { profileVersion: number; category: Category; quantity: number; productId?: string; brandId?: string; modelName?: string; brandName?: string; specifications?: Partial<Specifications> };
export const reportReasons = ["SPAM", "HARASSMENT", "HATE_SPEECH", "SEXUAL_CONTENT", "PERSONAL_DATA", "OTHER"] as const;

export const dealCategories = ["HARDWARE", "SOFTWARE", "GAMES", "PHONES_TABLETS", "CLOTHING", "GROCERY", "HOME", "SERVICES", "OTHER"] as const;
export const dealCurrencies = ["TRY", "USD", "EUR", "GBP"] as const;
export const dealSorts = ["NEW", "POPULAR", "COMMENTED"] as const;
export const dealReportReasons = ["EXPIRED", "WRONG_INFO", "SPAM", "SUSPICIOUS_LINK", "INAPPROPRIATE", "OTHER"] as const;
export type DealCategory = (typeof dealCategories)[number];
export type DealCurrency = (typeof dealCurrencies)[number];
export type DealSort = (typeof dealSorts)[number];
export type DealImage = { width: number; height: number; mimeType: string; version: number };
export type DealPost = {
  id: string; category: DealCategory; title: string; body: string; sourceName: string | null; sourceUrl: string | null;
  oldPrice: number | null; newPrice: number | null; currency: DealCurrency | null; endsAt: string | null; expired: boolean;
  status: string; upvoteCount: number; downvoteCount: number; commentCount: number; viewerVoted: boolean; viewerVote: DealVoteDirection | null; mine: boolean; version: number; createdAt: string; updatedAt: string;
  image: DealImage | null;
};
export type DealComment = { id: string; parentId: string | null; authorId: string | null; body: string | null; deleted: boolean; mine: boolean; version: number; createdAt: string; replies: DealComment[] };
export type DealVoteDirection = "UP" | "DOWN";
export type DealVote = { voted: boolean; upvoteCount: number; downvoteCount: number; viewerVote: DealVoteDirection | null };
/** Moderatör görünümündeki tek rapor. `REVIEWED` yalnız kampanya, `RESOLVED` yalnız inceleme raporlarında görülür. */
export type ModerationReport = { id: string; reporterId: string; reason: string; details: string | null; status: "PENDING" | "RESOLVED" | "REVIEWED" | "DISMISSED"; createdAt: string };
type ModerationReportPage = { reports: ModerationReport[]; page: number; size: number; totalReports: number; totalPages: number };
/** `GET /moderation/reviews/{reviewId}`: moderatör yanıtında `authorId` boştur; sahip kimliği moderasyon vakasındadır. */
export type ReviewModerationDetail = ModerationReportPage & { review: Omit<Review, "authorId"> & { authorId: string | null } };
/** `GET /moderation/deals/{postId}`: silinmiş gönderide içerik alanları `null` gelir. */
export type DealModerationDetail = ModerationReportPage & {
  id: string; category: DealCategory; title: string | null; body: string | null; sourceName: string | null; sourceUrl: string | null;
  oldPrice: number | null; newPrice: number | null; currency: DealCurrency | null; endsAt: string | null; status: Review["status"];
  authorId: string; image: DealImage | null; createdAt: string; updatedAt: string; version: number;
};
export type DealLinkPreview = { status: "OK" | "UNSUPPORTED_HOST" | "UNAVAILABLE"; title: string | null; description: string | null; image: { mimeType: string; base64: string } | null };
export type DealPostInput = {
  category: DealCategory; title: string; body: string; sourceName?: string; sourceUrl?: string;
  oldPrice?: number; newPrice?: number; currency?: DealCurrency; endsAt?: string;
};
