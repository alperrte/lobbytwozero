import { fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { NextIntlClientProvider } from "next-intl";
import { createElement, type ReactNode } from "react";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { ApiHttpError } from "@/shared/lib/api/client";
import tr from "@/shared/lib/i18n/messages/tr.json";
import type { Viewer } from "../hooks/use-viewer";
import * as api from "../services/content-api";
import type { ContentDetail } from "../types/content.types";
import { BodyText, ContentDetailScreen, permissionsFor } from "./content-detail-screen";

const replace = vi.fn();
let viewer: Viewer = { status: "guest", accountId: null, isAdmin: false, canModerate: false };

vi.mock("../hooks/use-viewer", () => ({ useViewer: () => viewer }));
vi.mock("@/shared/lib/i18n/navigation", () => ({
  useRouter: () => ({ push: vi.fn(), replace }),
  usePathname: () => "/community/news",
  Link: ({ href, children, ...rest }: { href: unknown; children: ReactNode }) =>
    createElement("a", { href: typeof href === "string" ? href : JSON.stringify(href), ...rest }, children)
}));
vi.mock("next/navigation", () => ({
  usePathname: () => "/tr/topluluk/haberler/x",
  useSearchParams: () => new URLSearchParams()
}));
vi.mock("../services/content-api", () => ({
  fetchContent: vi.fn(),
  fetchCategories: vi.fn().mockResolvedValue([{ code: "PC", kind: "PLATFORM", nameTr: "PC", nameEn: "PC" }]),
  fetchAuthorCards: vi.fn().mockResolvedValue([]),
  fetchGameCards: vi.fn().mockResolvedValue([]),
  fetchEvent: vi.fn(),
  fetchModerationHistory: vi.fn().mockResolvedValue([]),
  publishContent: vi.fn(),
  featureContent: vi.fn(),
  unfeatureContent: vi.fn(),
  deleteContent: vi.fn(),
  voteContent: vi.fn(),
  clearContentVote: vi.fn(),
  fetchComments: vi.fn().mockResolvedValue({ items: [], nextCursor: null, commentCount: 0 }),
  createComment: vi.fn(),
  deleteComment: vi.fn()
}));

const ME = "11111111-1111-4111-8111-111111111111";
const OTHER = "22222222-2222-4222-8222-222222222222";
const ID = "33333333-3333-4333-8333-333333333333";

function detail(patch: Partial<ContentDetail> = {}): ContentDetail {
  return {
    interaction: { upvoteCount: 0, downvoteCount: 0, score: 0, commentCount: 0, myVote: null },
    id: ID,
    authorId: ME,
    type: "NEWS",
    status: "PUBLISHED",
    locale: "tr",
    title: "Yeni sezon başlıyor",
    summary: "Kısa özet",
    body: "İlk paragraf.\n\nİkinci paragraf <b>kalın değil</b>.",
    images: [],
    createdAt: "2026-12-01T10:00:00Z",
    updatedAt: "2026-12-01T10:00:00Z",
    gameId: null,
    categories: [],
    sources: [{ title: "Resmî blog", url: "https://ltz.example/blog", date: null }],
    sourcePublicationDate: null,
    featured: false,
    publishedAt: "2026-12-01T10:00:00Z",
    availableLocales: ["tr"],
    removedAt: null,
    removalReason: null,
    eventId: null,
    campaign: null,
    ...patch
  };
}

function renderScreen(initial: ContentDetail | null) {
  return render(
    <NextIntlClientProvider locale="tr" messages={tr}>
      <ContentDetailScreen contentId={ID} initial={initial} />
    </NextIntlClientProvider>
  );
}

beforeEach(() => {
  vi.clearAllMocks();
  viewer = { status: "guest", accountId: null, isAdmin: false, canModerate: false };
});

describe("permissionsFor", () => {
  const owner: Viewer = { status: "authenticated", accountId: ME, isAdmin: false, canModerate: false };
  const admin: Viewer = { status: "authenticated", accountId: OTHER, isAdmin: true, canModerate: true };

  it("yönetici başkasının haberini yönetemez, resmî duyuruyu yönetir", () => {
    expect(permissionsFor(detail(), admin)).toMatchObject({ edit: false, remove: false, feature: true });
    expect(permissionsFor(detail({ type: "ANNOUNCEMENT" }), admin)).toMatchObject({ edit: true, remove: true });
    expect(permissionsFor(detail({ type: "ANNOUNCEMENT" }), owner)).toMatchObject({ edit: false, remove: false });
  });

  it("kaldırılmış içerik düzenlenemez ve silinemez; kampanyayı sahibi yalnız silebilir", () => {
    expect(permissionsFor(detail({ status: "REMOVED" }), owner)).toMatchObject({ edit: false, remove: false });
    const campaign = { startsAt: null, endsAt: "2027-01-01T00:00:00Z", status: "ACTIVE" as const };
    expect(permissionsFor(detail({ campaign }), owner)).toMatchObject({ edit: false, remove: true });
    expect(permissionsFor(detail({ status: "DRAFT" }), owner)).toMatchObject({ edit: true, publish: true });
  });
});

describe("BodyText", () => {
  it("düz metni paragraflara böler, HTML yorumlamaz", () => {
    const { container } = render(<BodyText body={"bir\nsatır\n\n<script>x</script>"} />);
    const paragraphs = container.querySelectorAll("p");
    expect(paragraphs).toHaveLength(2);
    expect(paragraphs[1].textContent).toBe("<script>x</script>");
    expect(container.querySelector("script")).toBeNull();
  });
});

describe("ContentDetailScreen", () => {
  it("misafire işlem menüsü göstermez; kaynak gövdenin altında sade ve güvenli bağlantıyla gösterilir", () => {
    renderScreen(detail());
    expect(screen.getByRole("heading", { level: 1, name: "Yeni sezon başlıyor" })).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "İçerik işlemleri" })).not.toBeInTheDocument();
    expect(screen.getByText("Kaynak:")).toBeInTheDocument();
    const source = screen.getByRole("link", { name: /Resmî blog/ });
    expect(source).toHaveAttribute("target", "_blank");
    expect(source).toHaveAttribute("rel", "noopener noreferrer nofollow ugc");
    expect(screen.queryByRole("heading", { name: "Kaynaklar" })).not.toBeInTheDocument();
    expect(api.fetchContent).not.toHaveBeenCalled();
  });

  it("kaynak yoksa kaynak alanı çizilmez", () => {
    renderScreen(detail({ sources: [] }));
    expect(screen.queryByText(/^Kaynak/)).not.toBeInTheDocument();
  });

  it("sıra: yazar ve aynı satırda menü, tür, başlık, galeri, özet, gövde", () => {
    viewer = { status: "authenticated", accountId: ME, isAdmin: false, canModerate: false };
    const image = { id: "img-0", contentId: ID, width: 800, height: 450, sortOrder: 0, src: "https://ltz.example/0.png", altTr: null, altEn: null };
    renderScreen(detail({ images: [image] }));
    const menu = screen.getByRole("button", { name: "İçerik işlemleri" });
    const authorRow = menu.parentElement?.parentElement as HTMLElement;
    expect(authorRow).toHaveTextContent(/2026/);
    const order = [
      authorRow,
      screen.getByText("Haber"),
      screen.getByRole("heading", { level: 1 }),
      screen.getByRole("region", { name: "İçerik görselleri" }),
      screen.getByText("Kısa özet"),
      screen.getByText("İlk paragraf.")
    ];
    for (let index = 1; index < order.length; index += 1) {
      expect(order[index - 1].compareDocumentPosition(order[index]) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
    }
  });

  it("oyun bağlı değilken kategoriler boş oyun kartı olmadan aynı panelde görünür", async () => {
    renderScreen(detail({ categories: ["PC"] }));
    const panel = await screen.findByRole("region", { name: "İlgili oyun ve kategoriler" });
    expect(await within(panel).findByRole("link", { name: "PC" })).toBeInTheDocument();
    expect(within(panel).queryByText("İlgili oyun")).not.toBeInTheDocument();
  });

  it("galeri: küçük önizleme yok; oklar görseli ve görsele ait metni değiştirir", () => {
    const image = (n: number, altTr: string | null) => ({ id: `img-${n}`, contentId: ID, width: 1600, height: 900, sortOrder: n, src: `https://ltz.example/${n}.png`, altTr, altEn: null });
    renderScreen(detail({ images: [image(0, "Birinci fotoğrafın metni"), image(1, null), image(2, "Üçüncü fotoğrafın metni")] }));
    const gallery = screen.getByRole("region", { name: "İçerik görselleri" });
    expect(within(gallery).getAllByRole("img")).toHaveLength(1);
    expect(within(gallery).getByText("1/3")).toBeInTheDocument();
    expect(within(gallery).getByRole("img")).toHaveAttribute("alt", "Birinci fotoğrafın metni");
    expect(within(gallery).getByText("Birinci fotoğrafın metni")).toBeInTheDocument();
    fireEvent.click(within(gallery).getByRole("button", { name: "Sonraki görsel" }));
    expect(within(gallery).queryByText("Birinci fotoğrafın metni")).not.toBeInTheDocument();
    expect(within(gallery).getByRole("img")).toHaveAttribute("alt", "Yeni sezon başlıyor içeriğine ait görsel");
    fireEvent.keyDown(within(gallery).getByRole("group"), { key: "ArrowRight" });
    expect(within(gallery).getByText("Üçüncü fotoğrafın metni")).toBeInTheDocument();
    expect(within(gallery).getByRole("button", { name: "Sonraki görsel" })).toBeDisabled();
  });

  it("tek görselde ok ve sayaç gösterilmez", () => {
    renderScreen(detail({ images: [{ id: "img-0", contentId: ID, width: 800, height: 600, sortOrder: 0, src: "https://ltz.example/0.png", altTr: null, altEn: null }] }));
    const gallery = screen.getByRole("region", { name: "İçerik görselleri" });
    expect(within(gallery).queryByRole("button")).not.toBeInTheDocument();
    expect(within(gallery).queryByText("1/1")).not.toBeInTheDocument();
  });

  it("sahibi taslağı yayımlar; başarı yalnız sunucu yanıtından sonra görünür", async () => {
    viewer = { status: "authenticated", accountId: ME, isAdmin: false, canModerate: false };
    vi.mocked(api.fetchContent).mockResolvedValue(detail({ status: "DRAFT", publishedAt: null }));
    vi.mocked(api.publishContent).mockResolvedValue(detail());
    renderScreen(null);
    fireEvent.click(await screen.findByRole("button", { name: "İçerik işlemleri" }));
    const publish = screen.getByRole("menuitem", { name: "Yayımla" });
    expect(screen.getByText("Bu içerik henüz yayımlanmadı")).toBeInTheDocument();
    fireEvent.click(publish);
    expect(await screen.findByText("İçerik yayımlandı.")).toBeInTheDocument();
    expect(api.publishContent).toHaveBeenCalledWith(ID);
  });

  it("yayın kuralı hatasında başarı yerine hata gösterir", async () => {
    viewer = { status: "authenticated", accountId: ME, isAdmin: false, canModerate: false };
    vi.mocked(api.fetchContent).mockResolvedValue(detail({ status: "DRAFT", publishedAt: null }));
    vi.mocked(api.publishContent).mockRejectedValue(new ApiHttpError(422));
    renderScreen(null);
    fireEvent.click(await screen.findByRole("button", { name: "İçerik işlemleri" }));
    fireEvent.click(screen.getByRole("menuitem", { name: "Yayımla" }));
    expect(await screen.findByRole("alert")).toHaveTextContent("Yayın kuralları karşılanmadı");
    expect(screen.queryByText("İçerik yayımlandı.")).not.toBeInTheDocument();
  });

  it("silme onay penceresinden sonra Topluluk → Haberler akışına döner", async () => {
    viewer = { status: "authenticated", accountId: ME, isAdmin: false, canModerate: false };
    vi.mocked(api.deleteContent).mockResolvedValue(undefined);
    renderScreen(detail());
    fireEvent.click(screen.getByRole("button", { name: "İçerik işlemleri" }));
    expect(screen.getByRole("menuitem", { name: "Düzenle" })).toBeInTheDocument();
    fireEvent.click(screen.getByRole("menuitem", { name: "Sil" }));
    const dialog = await screen.findByRole("dialog");
    fireEvent.click(within(dialog).getByRole("button", { name: "Kalıcı olarak sil" }));
    await waitFor(() => expect(replace).toHaveBeenCalledWith("/community/news"));
  });

  it("bulunamayan içerikte dürüst boş durum gösterir", async () => {
    vi.mocked(api.fetchContent).mockRejectedValue(new ApiHttpError(404));
    renderScreen(null);
    expect(await screen.findByRole("heading", { level: 1, name: "İçerik bulunamadı" })).toBeInTheDocument();
  });

  it("kaldırılmış içerikte gerekçe yazarına gösterilir", async () => {
    viewer = { status: "authenticated", accountId: ME, isAdmin: false, canModerate: false };
    vi.mocked(api.fetchContent).mockResolvedValue(detail({ status: "REMOVED", removalReason: "Telif ihlali" }));
    renderScreen(null);
    expect(await screen.findByText("Bu içerik kaldırıldı")).toBeInTheDocument();
    expect(screen.getByText("Telif ihlali")).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "İçerik işlemleri" })).not.toBeInTheDocument();
  });

  it("yayımlanmış haberde oy ve yorum bölümü görünür; taslakta görünmez", async () => {
    renderScreen(detail({ interaction: { upvoteCount: 4, downvoteCount: 1, score: 3, commentCount: 2, myVote: null } }));
    const vote = screen.getByRole("group", { name: "Haber oyu: 4 yukarı oy, 1 aşağı oy" });
    expect(within(vote).getByRole("button", { name: "Yukarı oy ver, şu an 4 yukarı oy" })).toBeInTheDocument();
    const comments = screen.getByRole("button", { name: "2 yorum" });
    expect(comments).toHaveAttribute("aria-expanded", "false");
    expect(api.fetchComments).not.toHaveBeenCalled();
    fireEvent.click(comments);
    expect(comments).toHaveAttribute("aria-expanded", "true");
    expect(await screen.findByRole("heading", { name: "Yorumlar" })).toBeInTheDocument();
    expect(api.fetchComments).toHaveBeenCalledWith(ID, null, expect.any(AbortSignal));
    expect(comments.closest("footer")?.parentElement).toContainElement(screen.getByRole("heading", { name: "Yorumlar" }));
    fireEvent.click(comments);
    expect(screen.queryByRole("heading", { name: "Yorumlar" })).not.toBeInTheDocument();
  });

  it("taslakta oy ve yorum bölümü çizilmez, yorum isteği atılmaz", () => {
    viewer = { status: "authenticated", accountId: ME, isAdmin: false, canModerate: false };
    renderScreen(detail({ status: "DRAFT", publishedAt: null }));
    expect(screen.queryByRole("group", { name: /Haber oyu/ })).not.toBeInTheDocument();
    expect(screen.queryByRole("heading", { name: "Yorumlar" })).not.toBeInTheDocument();
    expect(api.fetchComments).not.toHaveBeenCalled();
  });

  it("resmî duyuruda yorum sayısı 0 gösterilir ve yorumlar kart içinde açılır", async () => {
    renderScreen(detail({ type: "ANNOUNCEMENT" }));
    const comments = screen.getByRole("button", { name: "0 yorum" });
    expect(comments).toHaveTextContent("0");
    expect(comments).toHaveAttribute("aria-expanded", "false");
    fireEvent.click(comments);
    expect(await screen.findByRole("heading", { name: "Yorumlar" })).toBeInTheDocument();
    expect(screen.queryByText("Yorum yok")).not.toBeInTheDocument();
  });

  it("moderatör detayında geçmiş paneli ve isteği bulunmaz", () => {
    viewer = { status: "authenticated", accountId: OTHER, isAdmin: false, canModerate: true };
    renderScreen(detail());
    expect(screen.queryByText("Bu içerik için moderasyon kararı yok.")).not.toBeInTheDocument();
    expect(api.fetchModerationHistory).not.toHaveBeenCalled();
  });
});
