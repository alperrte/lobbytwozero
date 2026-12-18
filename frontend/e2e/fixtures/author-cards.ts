import type { Page } from "@playwright/test";

/** Yalnız test: User toplu kart ucunun (`POST /api/v1/user/profiles/batch`) gateway çifti. */
export type AuthorCard = { userId: string; username: string; displayName: string };

/**
 * İstenen kimliklerden yalnız `cards` içinde olanları döner; diğerleri gerçek uç gibi sessizce atlanır.
 * Uç gateway kökenindedir, bu yüzden CORS ön isteği ve kimlikli yanıt başlıkları da karşılanır.
 */
export async function installAuthorCards(page: Page, cards: AuthorCard[]) {
  // Toplu kart isteği POST olduğundan istemci önce CSRF çerezini arar; yoksa gerçek gateway'e gider ve test kökeni
  // CORS'a takılır. Çerez port ayırt etmez; sabit test değeri yeterlidir (gerçek token değildir).
  await page.context().addCookies([{ name: "XSRF-TOKEN", value: "fixture-csrf", domain: "localhost", path: "/" }]);
  await page.route("**/api/v1/user/profiles/batch", async (route) => {
    const request = route.request();
    const origin = request.headers()["origin"] ?? new URL(page.url()).origin;
    const headers = {
      "access-control-allow-origin": origin,
      "access-control-allow-credentials": "true",
      "access-control-allow-headers": "content-type, x-xsrf-token, accept",
      "access-control-allow-methods": "POST, OPTIONS",
      "cache-control": "no-store"
    };
    if (request.method() === "OPTIONS") return route.fulfill({ status: 204, headers });
    const ids = (request.postDataJSON() as { userIds?: string[] } | null)?.userIds ?? [];
    const items = cards.filter((card) => ids.includes(card.userId)).map((card) => ({ ...card, avatar: null }));
    return route.fulfill({ json: { items }, headers });
  });
}
