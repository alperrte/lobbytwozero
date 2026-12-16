/**
 * `features/social` açık export'u. Sayfalar (`src/app`) özelliğe yalnız buradan erişir; iç dosyalar doğrudan import edilmez.
 * Her görünüm oturum kapısının arkasındadır: oturum doğrulanmadan sosyal istek atılmaz, misafir girişe yönlenir.
 */
export { BlockedView, FriendsView, RequestsView, SentRequestsView } from "./components/social-screens";

// Oyuncu profili (features/user): arkadaş ekleme ve engelleme düğmeleri.
export { ProfileSocialActions } from "./components/profile-social-actions";

// Mesajlaşma (features/messaging) için: kişi adları/avatarları ve yeni sohbette arkadaş seçimi.
export { fetchProfileCards } from "./services/user-profiles";
export type { ProfileCard } from "./services/user-profiles";
export { socialApi } from "./services/social-api";
export { getRelationship, searchPeople } from "./services/social-service";

// Takım Bul (features/lfp) için: sosyal sayfalarla aynı başlık kartı.
