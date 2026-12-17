import { fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { NextIntlClientProvider } from "next-intl";
import { beforeEach, describe, expect, it, vi } from "vitest";
import tr from "@/shared/lib/i18n/messages/tr.json";
import { ApiHttpError } from "@/shared/lib/api/client";
import { getProfileCards } from "@/features/user/services/profile-api";
import { hardwareApi } from "../services/hardware-api";
import type { DealComment, DealPost } from "../types/hardware";
import { DealDetailScreen } from "./deal-detail";

const push = vi.fn();
vi.mock("@/shared/lib/i18n/navigation", () => ({
  Link: ({ href, children, ...rest }: { href: unknown; children: React.ReactNode }) => <a href={typeof href === "string" ? href : "/detay"} {...rest}>{children}</a>,
  useRouter: () => ({ push })
}));
vi.mock("@/features/user/services/profile-api", () => ({ getProfileCards: vi.fn() }));
vi.mock("../services/hardware-api", () => ({
  dealImageUrl: (post: { id: string; image: unknown }) => (post.image ? `/img/${post.id}` : undefined),
  hardwareApi: { dealPost: vi.fn(), dealComments: vi.fn(), createDealComment: vi.fn(), deleteDealComment: vi.fn(), deleteDealPost: vi.fn(), voteDealPost: vi.fn(), unvoteDealPost: vi.fn(), reportDealPost: vi.fn(), reportDealComment: vi.fn() }
}));

const api = vi.mocked(hardwareApi);
const cards = vi.mocked(getProfileCards);
const post: DealPost = {
  id: "d1", category: "GAMES", title: "Oyun indirimi", body: "Büyük oyun indirimi başladı.", sourceName: null, sourceUrl: "https://www.shop.example/deal",
  oldPrice: 200, newPrice: 150, currency: "TRY", endsAt: "2030-01-01T10:00:00Z", expired: false, status: "ACTIVE", upvoteCount: 3, downvoteCount: 1, commentCount: 1,
  viewerVoted: false, viewerVote: null, mine: false, version: 1, createdAt: "2026-11-01T10:00:00Z", updatedAt: "2026-11-01T10:00:00Z", image: null
};
const comment = { id: "c1", body: "Fiyat iyi.", deleted: false, mine: true, version: 0, createdAt: "2026-11-02T10:00:00Z", updatedAt: "2026-11-02T10:00:00Z", replies: [] } as unknown as DealComment;
const pageOf = (items: DealComment[]) => ({ items, page: 0, size: 20, totalElements: items.length, totalPages: items.length ? 1 : 0 });
const show = () => render(<NextIntlClientProvider locale="tr" messages={tr} timeZone="UTC"><DealDetailScreen postId="d1" /></NextIntlClientProvider>);

beforeEach(() => {
  vi.clearAllMocks();
  api.dealPost.mockResolvedValue(post);
  api.dealComments.mockResolvedValue(pageOf([comment]));
});

describe("Kampanya detayı", () => {
  it("üstte kampanya (oylar, fiyat, bitiş, kaynak, açıklama), altta yazma kutusu ve yorumlar sırasıyla görünür", async () => {
    show();
    const title = await screen.findByRole("heading", { level: 1, name: post.title });
    const comments = await screen.findByRole("region", { name: /Yorumlar/ });
    expect(title.compareDocumentPosition(comments) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
    expect(screen.getByRole("button", { name: "Yukarı oy, 3" })).toBeEnabled();
    expect(screen.getByText("%25 indirim")).toBeInTheDocument();
    const source = screen.getByRole("link", { name: /^shop\.example sitesine git\s*\(yeni sekmede açılır\)$/ });
    expect(source).toHaveAttribute("href", post.sourceUrl);
    expect(source).toHaveAttribute("target", "_blank");
    expect(source.getAttribute("rel")).toBe("nofollow ugc noopener noreferrer");
    expect(screen.getByRole("heading", { level: 2, name: "Kampanya detayı" })).toBeInTheDocument();
    const box = within(comments).getByRole("textbox");
    expect(box.compareDocumentPosition(await within(comments).findByText("Fiyat iyi.")) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
    expect(screen.queryByText(/beyan|doğrulanmamış/i)).toBeNull();
  });
  it("yorum gönderilince sayfa yükleniyor durumuna düşmeden sayı ve liste tazelenir", async () => {
    api.createDealComment.mockResolvedValue(comment);
    show();
    const comments = await screen.findByRole("region", { name: /Yorumlar/ });
    await within(comments).findByText("Fiyat iyi.");
    api.dealPost.mockResolvedValue({ ...post, commentCount: 2 });
    fireEvent.change(within(comments).getByRole("textbox"), { target: { value: "  Aldım, sorunsuz.  " } });
    fireEvent.click(within(comments).getByRole("button", { name: /Gönder|Yorum yap/ }));
    await waitFor(() => expect(api.createDealComment).toHaveBeenCalledWith("d1", { body: "Aldım, sorunsuz." }));
    expect(screen.getByRole("heading", { level: 1, name: post.title })).toBeInTheDocument();
    expect(await screen.findByText("2 yorum")).toBeInTheDocument();
    expect(api.dealComments).toHaveBeenCalledTimes(2);
    expect(within(comments).getByRole("textbox")).toHaveValue("");
  });
  it("yanıt kutusu yalnız seçilen yorumun altında açılır ve üst yorum kimliğini gönderir", async () => {
    api.createDealComment.mockResolvedValue(comment);
    show();
    fireEvent.click(await screen.findByRole("button", { name: "Yanıtla" }));
    const reply = screen.getByLabelText("Yanıt yaz");
    expect(reply).toHaveFocus();
    fireEvent.change(reply, { target: { value: "Katılıyorum" } });
    fireEvent.submit(reply.closest("form")!);
    await waitFor(() => expect(api.createDealComment).toHaveBeenCalledWith("d1", { body: "Katılıyorum", parentId: "c1" }));
    await waitFor(() => expect(screen.queryByLabelText("Yanıt yaz")).toBeNull());
  });
  it("yorum sınırı (409) anlaşılır hata verir ve yazılan metin kaybolmaz", async () => {
    api.createDealComment.mockRejectedValue(new ApiHttpError(409));
    show();
    const comments = await screen.findByRole("region", { name: /Yorumlar/ });
    const box = within(comments).getByRole("textbox");
    fireEvent.change(box, { target: { value: "Kaybolmasın" } });
    fireEvent.submit(box.closest("form")!);
    expect(await within(comments).findByRole("alert")).toBeInTheDocument();
    expect(box).toHaveValue("Kaybolmasın");
  });
  it("kendi gönderisinde düzenle/sil vardır, bildir ve oy yoktur; silme onaydan sonra listeye döner", async () => {
    api.dealPost.mockResolvedValue({ ...post, mine: true });
    api.dealComments.mockResolvedValue(pageOf([]));
    api.deleteDealPost.mockResolvedValue(undefined as never);
    show();
    expect(await screen.findByRole("link", { name: "Düzenle" })).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Bildir" })).toBeNull();
    expect(screen.getByRole("button", { name: "Yukarı oy, 3" })).toBeDisabled();
    fireEvent.click(screen.getByRole("button", { name: "Sil" }));
    const dialog = document.querySelector("dialog")!;
    expect(api.deleteDealPost).not.toHaveBeenCalled();
    fireEvent.click(within(dialog).getByText(tr.Hardware.common.confirmDelete));
    await waitFor(() => expect(push).toHaveBeenCalledWith("/hardware/campaigns"));
  });
  it("yorum ve yanıt yazarları TEK toplu istekle çözülür; kendi yorumu profile bağlanır, erişilemeyen yazar nötr kalır", async () => {
    const ME = "11111111-1111-4111-8111-111111111111";
    const OTHER = "22222222-2222-4222-8222-222222222222";
    const GONE = "33333333-3333-4333-8333-333333333333";
    const reply = { ...comment, id: "r1", parentId: "c2", authorId: GONE, body: "Bence de.", mine: false } as DealComment;
    api.dealComments.mockResolvedValue(pageOf([
      { ...comment, authorId: ME } as DealComment,
      { ...comment, id: "c2", authorId: OTHER.toUpperCase(), body: "Stok az.", mine: false, replies: [reply] } as DealComment
    ]));
    cards.mockResolvedValue([
      { userId: ME, displayName: "Ada", username: "ada", avatar: null },
      { userId: OTHER, displayName: "Grace", username: "grace", avatar: null }
    ] as never);
    show();
    const own = (await screen.findByText("Ada")).closest("a")!;
    expect(own).toHaveAttribute("href", "/detay");
    expect(screen.getByText("@grace")).toBeInTheDocument();
    expect(screen.getByText("Senin yorumun")).toBeInTheDocument();
    expect(screen.getByText(tr.Hardware.author.unavailable).closest("a")).toBeNull();
    expect(cards).toHaveBeenCalledTimes(1);
    expect(cards.mock.calls[0][0]).toEqual([ME, OTHER, GONE].sort());
  });
  it("yanıt kutusu yorum metnini değil yanıt yönlendirmesini gösterir", async () => {
    show();
    fireEvent.click(await screen.findByRole("button", { name: "Yanıtla" }));
    expect(screen.getByLabelText("Yanıt yaz")).toHaveAttribute("placeholder", tr.Hardware.deals.comments.replyPlaceholder);
    expect(screen.getByLabelText("Yorum yaz")).toHaveAttribute("placeholder", tr.Hardware.deals.comments.placeholder);
  });
  it("bulunamayan gönderi anlaşılır mesaj verir", async () => {
    api.dealPost.mockRejectedValue(new ApiHttpError(404));
    show();
    expect(await screen.findByText(tr.Hardware.deals.errors.goneTitle)).toBeInTheDocument();
    expect(screen.getByRole("heading", { level: 1, name: tr.Hardware.deals.detail })).toHaveClass("sr-only");
  });
});
