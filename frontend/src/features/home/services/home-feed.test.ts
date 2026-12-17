import { describe, expect, it } from "vitest";
import { arrangeFeed, loadHomeFeed, toDealItems, toEventItems, toListingItems, toPostItems, type FeedItem, type FeedSource } from "./home-feed";
import { relativeTime } from "./relative-time";

const NOW = Date.parse("2026-12-17T12:00:00Z");
const iso = (minutes: number) => new Date(NOW + minutes * 60_000).toISOString();
const item = (kind: FeedItem["kind"], id: string, minutes: number): FeedItem => ({ id, kind, title: id, at: iso(minutes) });
const context = { locale: "tr" as const, signal: new AbortController().signal };

describe("kaynak çözümleyiciler", () => {
  it("gönderide başlığı, yoksa metni kullanır; metinsiz ve bozuk kayıtları atar", () => {
    const items = toPostItems({
      items: [
        { id: "a", title: "Rehber", body: "gövde", createdAt: iso(-5) },
        { id: "b", title: null, body: "  uzun   \n metin  ", createdAt: iso(-6) },
        { id: "c", title: null, body: null, createdAt: iso(-7) },
        { id: "d", body: "tarihsiz", createdAt: "bozuk" },
        { body: "kimliksiz", createdAt: iso(-8) }
      ]
    });

    expect(items.map((entry) => [entry.id, entry.title])).toEqual([["a", "Rehber"], ["b", "uzun metin"]]);
  });

  it("çok uzun başlığı kırpar", () => {
    const [entry] = toPostItems({ items: [{ id: "a", body: "x".repeat(500), createdAt: iso(-1) }] });

    expect(entry.title).toHaveLength(110);
    expect(entry.title.endsWith("…")).toBe(true);
  });

  it("etkinlikte başlangıç zamanını, ilanda oyun adı ve kişi sayısını, fırsatta fiyatı alır; süresi dolmuş fırsatı atar", () => {
    expect(toEventItems({ items: [{ id: "e", title: "Gece", startsAt: iso(60) }] })[0]).toMatchObject({ kind: "event", at: iso(60) });
    expect(toListingItems({ items: [{ id: "l", gameTitle: "Oyun", playersNeeded: 3, createdAt: iso(-3) }] })[0]).toMatchObject({ kind: "listing", game: "Oyun", players: 3 });
    expect(
      toDealItems({
        items: [
          { id: "d1", title: "Kampanya", newPrice: 99, currency: "TRY", createdAt: iso(-3), expired: false },
          { id: "d2", title: "Bitti", createdAt: iso(-4), expired: true }
        ]
      }).map((entry) => [entry.id, entry.price])
    ).toEqual([["d1", "99 TRY"]]);
  });

  it("beklenmeyen yanıt biçiminde boş liste döner", () => {
    expect(toPostItems(null)).toEqual([]);
    expect(toEventItems({ items: "yok" })).toEqual([]);
  });
});

describe("arrangeFeed", () => {
  it("yaklaşan en çok iki etkinliği üste, kalanı yeniden eskiye dizer; geçmiş etkinliği düşürür", () => {
    const result = arrangeFeed(
      [item("post", "eski", -90), item("event", "e3", 3000), item("post", "yeni", -2), item("event", "e1", 60), item("event", "e2", 600), item("event", "bitmis", -600), item("news", "orta", -30)],
      NOW
    );

    expect(result.map((entry) => entry.id)).toEqual(["e1", "e2", "yeni", "orta", "eski"]);
  });
});

describe("loadHomeFeed", () => {
  const ok = (kind: FeedItem["kind"], member: boolean, minutes: number): FeedSource => ({ kind, member, load: async () => [item(kind, kind, minutes)] });
  const broken: FeedSource = { kind: "news", member: false, load: async () => Promise.reject(new Error("ağ")) };

  it("misafirde yalnız herkese açık kaynakları çağırır", async () => {
    const result = await loadHomeFeed(false, context, [ok("post", false, -1), ok("listing", true, -2)]);

    expect(result.map((entry) => entry.kind)).toEqual(["post"]);
  });

  it("girişlide tüm kaynakları çağırır", async () => {
    const result = await loadHomeFeed(true, context, [ok("post", false, -1), ok("listing", true, -2)]);

    expect(result.map((entry) => entry.kind)).toEqual(["post", "listing"]);
  });

  it("hata veren kaynak diğerlerini etkilemez", async () => {
    const result = await loadHomeFeed(true, context, [broken, ok("post", false, -1)]);

    expect(result.map((entry) => entry.kind)).toEqual(["post"]);
  });
});

describe("relativeTime", () => {
  it.each([
    [-30, "şimdi"],
    [-4 * 60, "4 dakika önce"],
    [-3 * 3600, "3 saat önce"],
    [3 * 3600, "3 saat sonra"],
    [86_400, "yarın"]
  ])("%i sn farkı %s olur", (seconds, expected) => {
    expect(relativeTime(new Date(NOW + seconds * 1000).toISOString(), "tr", NOW)).toBe(expected);
  });
});
