import { fireEvent, render, screen, within } from "@testing-library/react";
import { NextIntlClientProvider, createTranslator } from "next-intl";
import type { ReactNode } from "react";
import { beforeEach, describe, expect, it, vi } from "vitest";
import en from "@/shared/lib/i18n/messages/en.json";
import tr from "@/shared/lib/i18n/messages/tr.json";
import { GuestOnly, HomeTop, MemberOnly } from "./home-session";
import { HomeForYou } from "./home-for-you";
import { HomeCta } from "./home-cta";
import { HomeFeed } from "./home-feed";
import { HomeFeatures } from "./home-features";
import { HomeHero } from "./home-hero";
import { HomeNews } from "./home-news";
import { HomePopular } from "./home-popular";
import { HomeWelcome } from "./home-welcome";

vi.mock("next/navigation", () => ({
  usePathname: () => "/",
  useRouter: () => ({ replace: vi.fn(), push: vi.fn(), prefetch: vi.fn() }),
  redirect: vi.fn(),
  permanentRedirect: vi.fn()
}));

let activeMessages: typeof tr | typeof en = tr;
const localeOf = () => (activeMessages === tr ? "tr" : "en");

vi.mock("next-intl/server", () => ({
  getTranslations: async (namespace: string) =>
    createTranslator({ locale: localeOf(), messages: activeMessages, namespace: namespace as "Home" })
}));

const session = vi.hoisted(() => ({ status: "guest" as "guest" | "loading" | "authenticated" }));
vi.mock("@/features/auth", () => ({ useSession: () => session }));

const game = vi.hoisted(() => ({ result: {} as { data?: unknown; error?: unknown; loading?: boolean } }));
vi.mock("@/features/game/hooks/use-game-resource", () => ({ useGameResource: () => game.result }));
vi.mock("@/features/game/components/game-card", () => ({
  GameCard: ({ item }: { item: { game: { title: string } } }) => <li>{item.game.title}</li>
}));

const feed = vi.hoisted(() => ({ result: {} as { data?: unknown; error?: unknown; loading?: boolean } }));
vi.mock("@/features/content/hooks/use-resource", () => ({ useResource: () => feed.result }));
vi.mock("@/features/content/hooks/use-card-context", () => ({ useCardContext: () => ({}) }));
vi.mock("@/features/content/components/news-post-card", () => ({
  NewsPostCard: ({ card }: { card: { title: string } }) => <article>{card.title}</article>
}));

function provide(node: ReactNode) {
  return (
    <NextIntlClientProvider locale={localeOf()} messages={activeMessages}>
      {node}
    </NextIntlClientProvider>
  );
}

const library = vi.hoisted(() => ({ result: {} as { data?: unknown; error?: unknown; loading?: boolean } }));
vi.mock("@/features/library/hooks/use-library", () => ({ useLibrary: () => library.result }));
const unread = vi.hoisted(() => ({ value: 0 }));
vi.mock("@/features/messaging/hooks/use-unread-total", () => ({ useUnreadTotal: () => unread.value }));
const shell = vi.hoisted(() => ({
  user: null as { displayName: string; hideInitials?: boolean } | null,
  notifications: [] as { id: string; title: string; read: boolean }[]
}));
vi.mock("@/shared/hooks/use-shell-user", () => ({ useShellUser: () => shell.user }));
vi.mock("@/shared/hooks/use-shell-notifications", () => ({ useShellNotifications: () => ({ items: shell.notifications }) }));
const forYou = vi.hoisted(() => ({ value: { status: "loading" } as { status: string; gameIds?: string[] } }));
vi.mock("../hooks/use-home-for-you", () => ({ useHomeForYou: () => forYou.value }));

beforeEach(() => {
  library.result = { loading: true };
  unread.value = 0;
  shell.user = null;
  shell.notifications = [];
  forYou.value = { status: "loading" };
  activeMessages = tr;
  session.status = "guest";
  game.result = { loading: true };
  feed.result = { loading: true };
});

describe("HomeHero", () => {
  it("tek h1, birincil kayıt eylemi ve ikincil bağlantıları gösterir", async () => {
    render(provide(await HomeHero()));

    expect(screen.getByRole("heading", { level: 1 })).toHaveTextContent("Kütüphaneni topla, ekibini bul.");
    expect(screen.getByRole("link", { name: "Ücretsiz kayıt ol" })).toHaveAttribute("href", "/tr/kayit");
    expect(screen.getByRole("link", { name: "Oyunları keşfet" })).toHaveAttribute("href", "/tr/oyunlar");
    expect(screen.getByRole("link", { name: "Giriş yap" })).toHaveAttribute("href", "/tr/giris");
  });

  it("İngilizce metin ve adresleri kullanır", async () => {
    activeMessages = en;
    render(provide(await HomeHero()));

    expect(screen.getByRole("heading", { level: 1 })).toHaveTextContent("Gather your library, find your squad.");
    expect(screen.getByRole("link", { name: "Sign up for free" })).toHaveAttribute("href", "/en/register");
  });

  it("dekoratif görsel ekran okuyucudan gizlidir", async () => {
    const { container } = render(provide(await HomeHero()));

    expect(container.querySelector("svg")).toHaveAttribute("aria-hidden", "true");
  });
});

describe("HomeWelcome", () => {
  const stats = { totalGames: 12, favoriteGames: 3, completedGames: 5 };

  it("adıyla selamlar ve kütüphane sayısını favori ve bitirilen kırılımıyla gösterir", () => {
    shell.user = { displayName: "Ada" };
    library.result = { data: stats };
    render(provide(<HomeWelcome />));

    expect(screen.getByRole("heading", { level: 1 })).toHaveTextContent("Tekrar hoş geldin, Ada");
    const library_ = screen.getByRole("link", { name: /Kütüphanem/ });
    expect(library_).toHaveAttribute("href", "/tr/kutuphane");
    expect(library_).toHaveTextContent("12");
    expect(library_).toHaveTextContent("3 favori · 5 bitirilen");
  });

  it("gerçek bir ad yoksa adsız selam kullanır", () => {
    shell.user = { displayName: "Hesabım", hideInitials: true };
    render(provide(<HomeWelcome />));

    expect(screen.getByRole("heading", { level: 1 })).toHaveTextContent(/^Tekrar hoş geldin$/);
  });

  it("kütüphane sayısı yüklenirken iskelet, hatada tire gösterir; sahte sayı üretmez", () => {
    const { container, rerender } = render(provide(<HomeWelcome />));
    expect(container.querySelector("span[aria-hidden='true']")).not.toBeNull();

    library.result = { error: new Error("hata") };
    rerender(provide(<HomeWelcome />));
    expect(screen.getByRole("link", { name: /Kütüphanem/ })).toHaveTextContent("–");
  });

  it("okunmamış mesaj ve bildirim sayılarını gösterir; yoksa bunu söyler", () => {
    const { rerender } = render(provide(<HomeWelcome />));
    expect(screen.getByText("Yeni mesaj yok")).toBeInTheDocument();
    expect(screen.getByText("Yeni bildirim yok")).toBeInTheDocument();

    unread.value = 4;
    shell.notifications = [
      { id: "1", title: "a", read: false },
      { id: "2", title: "b", read: true },
      { id: "3", title: "c", read: false }
    ];
    rerender(provide(<HomeWelcome />));
    expect(screen.getByRole("link", { name: /Mesajlar/ })).toHaveTextContent("4 okunmamış mesaj");
    expect(screen.getByText(/2 okunmamış bildirim/)).toBeInTheDocument();
  });

  it("sık kullanılan yerlere dört bağlantı verir", () => {
    render(provide(<HomeWelcome />));

    const links = within(screen.getByRole("list")).getAllByRole("link");
    expect(links.map((link) => link.textContent)).toEqual(["Oyunlar", "Haberler", "Topluluk", "Takım bul"]);
  });

  it("İngilizce metin kullanır", () => {
    activeMessages = en;
    shell.user = { displayName: "Ada" };
    unread.value = 1;
    render(provide(<HomeWelcome />));

    expect(screen.getByRole("heading", { level: 1 })).toHaveTextContent("Welcome back, Ada");
    expect(screen.getByText("1 unread message")).toBeInTheDocument();
  });
});

describe("HomeForYou", () => {
  const cards = (titles: string[]) => ({ items: titles.map((title) => ({ gameId: title.toLowerCase(), title })), unavailable: [] });

  it("yüklenirken başlığı ve gizli iskeleti gösterir", () => {
    const { container } = render(provide(<HomeForYou />));

    expect(screen.getByRole("heading", { level: 2, name: "Sana özel" })).toBeInTheDocument();
    expect(container.querySelector("ul[aria-hidden='true']")).not.toBeNull();
  });

  it("kayıtlı öneri yoksa öneri sayfasına davet eder", () => {
    forYou.value = { status: "invite" };
    render(provide(<HomeForYou />));

    expect(screen.getByRole("heading", { level: 2, name: "Sana özel" })).toBeInTheDocument();
    expect(screen.getByRole("link", { name: "Önerilerimi aç" })).toHaveAttribute("href", "/tr/sana-ozel/oyunlar");
  });

  it("önerilen oyunları öneri sırasıyla listeler ve öneri sayfasına bağlanır", () => {
    forYou.value = { status: "ready", gameIds: ["b", "a"] };
    game.result = { data: cards(["A", "B"]) };
    render(provide(<HomeForYou />));

    const list = screen.getByRole("list", { name: "Sana özel oyun listesi" });
    expect(within(list).getAllByRole("listitem").map((item) => item.textContent)).toEqual(["B", "A"]);
    expect(screen.getByRole("link", { name: "Tümünü gör" })).toHaveAttribute("href", "/tr/sana-ozel/oyunlar");
  });

  it("öneri okunamazsa bölümü gizler", () => {
    forYou.value = { status: "failed" };
    const { container } = render(provide(<HomeForYou />));

    expect(container).toBeEmptyDOMElement();
  });

  it("oyun kartları yüklenemezse ya da boş gelirse bölümü gizler", () => {
    forYou.value = { status: "ready", gameIds: ["a"] };
    game.result = { error: new Error("ağ hatası") };
    const { container, rerender } = render(provide(<HomeForYou />));
    expect(container).toBeEmptyDOMElement();

    game.result = { data: cards([]) };
    rerender(provide(<HomeForYou />));
    expect(container).toBeEmptyDOMElement();
  });
});

describe("HomeFeatures", () => {
  it("dört yeteneği anlatır ve masaüstü uygulamasının yakında geleceğini söyler", async () => {
    render(provide(await HomeFeatures()));

    expect(screen.getByRole("heading", { level: 2 })).toHaveTextContent("LTZ ile neler yapabilirsin?");
    expect(screen.getAllByRole("heading", { level: 3 })).toHaveLength(4);
    expect(screen.getByText(/Masaüstü uygulaması yakında/)).toBeInTheDocument();
  });
});

describe("HomeTop ve GuestOnly", () => {
  const top = () => <HomeTop guest={<p>misafir hero</p>} member={<p>kişisel şerit</p>} />;

  it("misafirde hero'yu, oturum yüklenirken de hero'yu gösterir", () => {
    const { rerender } = render(top());
    expect(screen.getByText("misafir hero")).toBeInTheDocument();

    session.status = "loading";
    rerender(top());
    expect(screen.getByText("misafir hero")).toBeInTheDocument();
  });

  it("girişli kullanıcıda kişisel şeride geçer", () => {
    session.status = "authenticated";
    render(top());

    expect(screen.getByText("kişisel şerit")).toBeInTheDocument();
    expect(screen.queryByText("misafir hero")).not.toBeInTheDocument();
  });

  it("GuestOnly içeriği yalnız misafire gösterir", () => {
    const { rerender } = render(
      <GuestOnly>
        <p>kayıt çağrısı</p>
      </GuestOnly>
    );
    expect(screen.getByText("kayıt çağrısı")).toBeInTheDocument();

    session.status = "authenticated";
    rerender(
      <GuestOnly>
        <p>kayıt çağrısı</p>
      </GuestOnly>
    );
    expect(screen.queryByText("kayıt çağrısı")).not.toBeInTheDocument();
  });
});

describe("MemberOnly", () => {
  it("içeriği yalnız oturumu doğrulanmış kullanıcıya gösterir", () => {
    const view = () => (
      <MemberOnly>
        <p>kişisel bölüm</p>
      </MemberOnly>
    );
    const { rerender } = render(view());
    expect(screen.queryByText("kişisel bölüm")).not.toBeInTheDocument();

    session.status = "loading";
    rerender(view());
    expect(screen.queryByText("kişisel bölüm")).not.toBeInTheDocument();

    session.status = "authenticated";
    rerender(view());
    expect(screen.getByText("kişisel bölüm")).toBeInTheDocument();
  });
});

describe("HomeCta", () => {
  it("kayıt sayfasına giden tek eylemi gösterir", async () => {
    render(provide(await HomeCta()));

    expect(screen.getByRole("link", { name: "Kayıt ol" })).toHaveAttribute("href", "/tr/kayit");
  });
});

const discovery = (titles: string[]) => ({ items: titles.map((title, index) => ({ game: { gameId: String(index), title }, editorialRank: index + 1 })) });

describe("HomePopular", () => {
  it("yüklenirken başlığı ve gizli iskeleti gösterir", () => {
    const { container } = render(provide(<HomePopular />));

    expect(screen.getByRole("heading", { level: 2, name: "Editörün seçtikleri" })).toBeInTheDocument();
    expect(container.querySelector("ul[aria-hidden='true']")).not.toBeNull();
  });

  it("veri gelince oyunları listeler ve tüm oyunlara bağlanır", () => {
    game.result = { data: discovery(["Gölge Şehri", "Kızıl Vadi"]) };
    render(provide(<HomePopular />));

    const list = screen.getByRole("list", { name: "Editörün seçtiği oyunlar" });
    expect(within(list).getAllByRole("listitem").map((item) => item.textContent)).toEqual(["Gölge Şehri", "Kızıl Vadi"]);
    expect(screen.getByRole("link", { name: "Tüm oyunlar" })).toHaveAttribute("href", "/tr/oyunlar");
  });

  it("liste boşsa bölümü gizler", () => {
    game.result = { data: discovery([]) };
    const { container } = render(provide(<HomePopular />));

    expect(container).toBeEmptyDOMElement();
  });

  it("istek başarısızsa bölümü gizler", () => {
    game.result = { error: new Error("ağ hatası") };
    const { container } = render(provide(<HomePopular />));

    expect(container).toBeEmptyDOMElement();
  });
});

const newsFeed = (titles: string[]) => ({ items: titles.map((title, index) => ({ id: String(index), title, authorId: "a", gameId: null })) });

describe("HomeNews", () => {
  it("yüklenirken başlığı ve gizli iskeleti gösterir", () => {
    const { container } = render(provide(<HomeNews />));

    expect(screen.getByRole("heading", { level: 2, name: tr.Home.news.title })).toBeInTheDocument();
    expect(container.querySelector("ul[aria-hidden='true']")).not.toBeNull();
  });

  it("en çok üç haber gösterir ve tüm haberlere bağlanır", () => {
    feed.result = { data: newsFeed(["Bir", "İki", "Üç", "Dört"]) };
    render(provide(<HomeNews />));

    expect(screen.getAllByRole("article").map((card) => card.textContent)).toEqual(["Bir", "İki", "Üç"]);
    expect(screen.getByRole("link", { name: "Tüm haberler" })).toHaveAttribute("href", "/tr/topluluk/haberler");
  });

  it("haber yoksa bölümü gizler", () => {
    feed.result = { data: newsFeed([]) };
    const { container } = render(provide(<HomeNews />));

    expect(container).toBeEmptyDOMElement();
  });

  it("istek başarısızsa bölümü gizler", () => {
    feed.result = { error: new Error("ağ hatası") };
    const { container } = render(provide(<HomeNews />));

    expect(container).toBeEmptyDOMElement();
  });
});

const feedState = vi.hoisted(() => ({ value: { loading: false, items: [] as unknown[], loadedAt: 0 } }));
vi.mock("../hooks/use-home-feed", () => ({ useHomeFeed: () => feedState.value }));

describe("HomeFeed", () => {
  const NOW = Date.parse("2026-12-17T12:00:00Z");
  const at = (minutes: number) => new Date(NOW + minutes * 60_000).toISOString();
  const entries = [
    { id: "e1", kind: "event", title: "Cuma Oyun Gecesi", at: at(180) },
    { id: "p1", kind: "post", title: "Build rehberi", at: at(-4) },
    { id: "l1", kind: "listing", title: "Gölge Şehri", at: at(-9), game: "Gölge Şehri", players: 3 }
  ];

  beforeEach(() => {
    feedState.value = { loading: false, items: entries, loadedAt: NOW };
  });

  it("satırları tür etiketi, zaman ve detay bağlantısıyla listeler", async () => {
    render(provide(<HomeFeed />));

    const rows = within(screen.getByRole("complementary")).getAllByRole("listitem");
    expect(rows).toHaveLength(3);
    expect(within(rows[0]).getByRole("link")).toHaveAttribute("href", "/tr/etkinlikler/e1");
    expect(rows[0]).toHaveTextContent("3 saat sonra");
    expect(within(rows[1]).getByRole("link")).toHaveAttribute("href", "/tr/topluluk/gonderi/p1");
    expect(rows[2]).toHaveTextContent("3 kişi aranıyor");
  });

  it("çiple türe göre süzer ve seçili durumu bildirir", async () => {
    render(provide(<HomeFeed />));

    const chip = screen.getByRole("button", { name: "Gönderi" });
    fireEvent.click(chip);

    expect(chip).toHaveAttribute("aria-pressed", "true");
    expect(within(screen.getByRole("complementary")).getAllByRole("listitem")).toHaveLength(1);
  });

  it("tek tür varsa filtre çiplerini göstermez", async () => {
    feedState.value = { loading: false, items: [entries[1]], loadedAt: NOW };
    render(provide(<HomeFeed />));

    expect(screen.queryByRole("button", { name: "Gönderi" })).not.toBeInTheDocument();
  });

  it("boşsa nedenini ve sonraki adımı gösterir", async () => {
    feedState.value = { loading: false, items: [], loadedAt: NOW };
    render(provide(<HomeFeed />));

    expect(screen.getByText("Akış şu an sessiz")).toBeInTheDocument();
    expect(screen.getByRole("link", { name: "Topluluğa göz at" })).toHaveAttribute("href", "/tr/topluluk");
  });

  it("yüklenirken gizli iskelet gösterir", async () => {
    feedState.value = { loading: true, items: [], loadedAt: 0 };
    render(provide(<HomeFeed />));

    expect(screen.getByRole("list", { name: "Akış yükleniyor" })).toBeInTheDocument();
  });

  it("misafirde giriş yapma ipucu çıkar, girişlide çıkmaz", async () => {
    const { rerender } = render(provide(<HomeFeed />));
    expect(screen.getByRole("link", { name: "giriş yap" })).toHaveAttribute("href", "/tr/giris");

    session.status = "authenticated";
    rerender(provide(<HomeFeed />));
    expect(screen.queryByRole("link", { name: "giriş yap" })).not.toBeInTheDocument();
  });
});
