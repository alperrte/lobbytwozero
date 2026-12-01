import { fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { NextIntlClientProvider } from "next-intl";
import { beforeEach, describe, expect, it, vi } from "vitest";
import tr from "@/shared/lib/i18n/messages/tr.json";
import { ApiHttpError } from "@/shared/lib/api/client";
import { hardwareApi } from "../services/hardware-api";
import type { DealComment, DealPost } from "../types/hardware";
import { DealDetailScreen } from "./deal-detail";

const push = vi.fn();
vi.mock("@/shared/lib/i18n/navigation", () => ({
  Link: ({ href, children, ...rest }: { href: unknown; children: React.ReactNode }) => <a href={typeof href === "string" ? href : "/detay"} {...rest}>{children}</a>,
  useRouter: () => ({ push })
}));
vi.mock("../services/hardware-api", () => ({
  dealImageUrl: (post: { id: string; image: unknown }) => (post.image ? `/img/${post.id}` : undefined),
  hardwareApi: { dealPost: vi.fn(), dealComments: vi.fn(), createDealComment: vi.fn(), deleteDealComment: vi.fn(), deleteDealPost: vi.fn(), voteDealPost: vi.fn(), unvoteDealPost: vi.fn(), reportDealPost: vi.fn(), reportDealComment: vi.fn() }
}));

const api = vi.mocked(hardwareApi);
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
    expect(screen.getByText("shop.example")).toBeInTheDocument();
    expect(screen.getByRole("link", { name: /Kaynağa git/ }).getAttribute("rel")).toContain("noopener");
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
  it("bulunamayan gönderi anlaşılır mesaj verir", async () => {
    api.dealPost.mockRejectedValue(new ApiHttpError(404));
    show();
    expect(await screen.findByText(tr.Hardware.deals.errors.goneTitle)).toBeInTheDocument();
  });
});
