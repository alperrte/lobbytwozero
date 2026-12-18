import { fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { NextIntlClientProvider } from "next-intl";
import { beforeEach, describe, expect, it, vi } from "vitest";
import tr from "@/shared/lib/i18n/messages/tr.json";
import en from "@/shared/lib/i18n/messages/en.json";
import { ApiHttpError } from "@/shared/lib/api/client";
import { hardwareApi } from "../services/hardware-api";
import type { DealPost } from "../types/hardware";
import { DealCard } from "./deal-card";
import { DealCreateForm, DealEditForm } from "./deal-form";

vi.mock("../services/hardware-api", () => ({
  dealImageUrl: (post: { id: string; image: unknown }) => (post.image ? `/img/${post.id}` : undefined),
  hardwareApi: { createDealPost: vi.fn(), updateDealPost: vi.fn(), putDealImage: vi.fn(), deleteDealImage: vi.fn(), voteDealPost: vi.fn(), unvoteDealPost: vi.fn(), dealLinkPreview: vi.fn() }
}));

const api = vi.mocked(hardwareApi);
const base: DealPost = {
  id: "d1", category: "GAMES", title: "Oyun indirimi", body: "Büyük oyun indirimi başladı, kaçırma.", sourceName: "Mağaza", sourceUrl: "https://shop.example/deal",
  oldPrice: 200, newPrice: 150, currency: "TRY", endsAt: null, expired: false, status: "ACTIVE", upvoteCount: 3, downvoteCount: 1, commentCount: 2, viewerVoted: false, viewerVote: null,
  mine: false, version: 1, createdAt: "2026-11-01T10:00:00Z", updatedAt: "2026-11-01T10:00:00Z", image: null
};
const wrap = (node: React.ReactNode, messages: typeof tr = tr, locale = "tr") => render(<NextIntlClientProvider locale={locale} messages={messages}>{node}</NextIntlClientProvider>);
const png = (name = "a.png", type = "image/png", size = 10) => new File([new Uint8Array(size)], name, { type });

beforeEach(() => {
  vi.clearAllMocks();
  localStorage.clear();
  Object.assign(URL, { createObjectURL: vi.fn(() => "blob:preview"), revokeObjectURL: vi.fn() });
});

describe("Kampanya kartı", () => {
  it("geçerli eski ve yeni fiyatla indirim rozeti ve üstü çizili fiyat gösterir; kaynak bağlantısı güvenli öznitelikler taşır", () => {
    wrap(<DealCard post={base} />);
    expect(screen.getByText("%25 indirim")).toBeInTheDocument();
    expect(screen.getByText(/200/).tagName).toBe("DEL");
    const link = screen.getByRole("link", { name: /^shop\.example sitesine git\s*\(yeni sekmede açılır\)$/ });
    expect(link).toHaveAttribute("target", "_blank");
    expect(link.getAttribute("rel")).toContain("noopener");
    expect(link.getAttribute("rel")).toContain("nofollow");
  });
  it("fiyat yoksa ya da 0 ise fiyat ve rozet uydurulmaz", () => {
    wrap(<DealCard post={{ ...base, oldPrice: null, newPrice: 0, sourceUrl: null }} />);
    expect(screen.queryByText(/%\d+ indirim/)).toBeNull();
    expect(screen.queryByText(/₺/)).toBeNull();
    expect(screen.queryByText(/ücretsiz/i)).toBeNull();
  });
  it("yalnız tek fiyat varsa rozet çıkmaz", () => {
    wrap(<DealCard post={{ ...base, oldPrice: null }} />);
    expect(screen.queryByText(/indirim$/)).toBeNull();
    expect(screen.getByText(/150/)).toBeInTheDocument();
  });
  it("süresi dolmuş kampanyada süresi doldu rozeti görünür", () => {
    wrap(<DealCard post={{ ...base, expired: true, endsAt: "2026-10-01T10:00:00Z" }} />);
    expect(screen.getAllByText("Süresi doldu").length).toBeGreaterThan(0);
  });
  it("görsel yoksa kategori yer tutucusu, görsel yüklenemezse hata yedeği gösterir", () => {
    const { unmount } = wrap(<DealCard post={base} />);
    expect(screen.getByRole("img", { name: "Görsel yok" })).toBeInTheDocument();
    unmount();
    wrap(<DealCard post={{ ...base, image: { width: 800, height: 500, mimeType: "image/png", version: 1 } }} />);
    const image = screen.getByAltText(base.title);
    expect(image).toHaveAttribute("loading", "lazy");
    fireEvent.error(image);
    expect(screen.getByRole("img", { name: "Görsel yüklenemedi" })).toBeInTheDocument();
  });
  it("yetkiye göre düzenle/sil (kendi gönderisi) ya da bildir gösterir; kendi gönderisine oy verilemez", () => {
    const onEdit = vi.fn();
    const onReport = vi.fn();
    const { rerender } = wrap(<DealCard post={base} onReport={onReport} />);
    expect(screen.queryByRole("button", { name: "Düzenle" })).toBeNull();
    fireEvent.click(screen.getByRole("button", { name: "Bildir" }));
    expect(onReport).toHaveBeenCalledWith(base);
    rerender(<NextIntlClientProvider locale="tr" messages={tr}><DealCard post={{ ...base, mine: true }} onEdit={onEdit} /></NextIntlClientProvider>);
    expect(screen.queryByRole("button", { name: "Bildir" })).toBeNull();
    fireEvent.click(screen.getByRole("button", { name: "Düzenle" }));
    expect(onEdit).toHaveBeenCalled();
    expect(screen.getByRole("button", { name: "Yukarı oy, 3" })).toBeDisabled();
    expect(screen.getByRole("button", { name: "Aşağı oy, 1" })).toBeDisabled();
  });
  it("oylar: seçili değilken içi boş, seçilince yeşil/kırmızı dolar; karşı yöne geçer, tekrar basınca geri alınır", async () => {
    api.voteDealPost.mockResolvedValueOnce({ voted: true, upvoteCount: 4, downvoteCount: 1, viewerVote: "UP" })
      .mockResolvedValueOnce({ voted: true, upvoteCount: 3, downvoteCount: 2, viewerVote: "DOWN" });
    api.unvoteDealPost.mockResolvedValueOnce({ voted: false, upvoteCount: 3, downvoteCount: 1, viewerVote: null });
    wrap(<DealCard post={base} />);
    const up = () => screen.getByRole("button", { name: /^Yukarı oy/ });
    const down = () => screen.getByRole("button", { name: /^Aşağı oy/ });
    expect(up()).toHaveAttribute("aria-pressed", "false");
    expect(up().className).not.toContain("bg-success");
    expect(down().className).not.toContain("bg-primary");
    fireEvent.click(up());
    await waitFor(() => expect(up()).toHaveAttribute("aria-pressed", "true"));
    expect(up().className).toContain("bg-success");
    expect(up()).toHaveTextContent("4");
    fireEvent.click(down());
    await waitFor(() => expect(down()).toHaveAttribute("aria-pressed", "true"));
    expect(down().className).toContain("bg-primary");
    expect(up()).toHaveAttribute("aria-pressed", "false");
    fireEvent.click(down());
    await waitFor(() => expect(down()).toHaveAttribute("aria-pressed", "false"));
    expect(api.voteDealPost.mock.calls).toEqual([["d1", "UP"], ["d1", "DOWN"]]);
    expect(api.unvoteDealPost).toHaveBeenCalledWith("d1");
  });
  it("oy isteği başarısızsa sayı değişmez ve hata görünür", async () => {
    api.voteDealPost.mockRejectedValue(new ApiHttpError(500));
    wrap(<DealCard post={base} />);
    fireEvent.click(screen.getByRole("button", { name: "Yukarı oy, 3" }));
    expect(await screen.findByRole("alert")).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Yukarı oy, 3" })).toHaveAttribute("aria-pressed", "false");
  });
  it("önizleme modunda etkileşimli düğme yoktur ve İngilizce metinler çevrilir", () => {
    wrap(<DealCard post={{ ...base, mine: true }} preview />, en as unknown as typeof tr, "en");
    expect(screen.getByText("25% off")).toBeInTheDocument();
    expect(screen.queryByRole("link")).toBeNull();
    expect(screen.queryByRole("button", { name: "Edit" })).toBeNull();
  });
});

describe("Kampanya formu ve görsel yükleme", () => {
  const fill = async (title = "Yeni kampanya") => {
    fireEvent.change(await screen.findByLabelText("Başlık"), { target: { value: title } });
    fireEvent.change(screen.getByLabelText("Açıklama"), { target: { value: "Yeterince uzun açıklama metni." } });
  };
  const editing = (post: DealPost = base, onSaved = vi.fn(), onClose = vi.fn()) => wrap(<DealEditForm post={{ ...post, mine: true }} onClose={onClose} onSaved={onSaved} />);
  const picker = () => document.getElementById("deal-image-input") as HTMLInputElement;

  it("görselsiz kayıt yalnız gönderiyi günceller; görsel ucu çağrılmaz", async () => {
    api.updateDealPost.mockResolvedValue(base);
    const onClose = vi.fn();
    editing(base, vi.fn(), onClose);
    fireEvent.submit((await screen.findByLabelText("Başlık")).closest("form")!);
    await waitFor(() => expect(onClose).toHaveBeenCalled());
    expect(api.putDealImage).not.toHaveBeenCalled();
    expect(api.deleteDealImage).not.toHaveBeenCalled();
  });
  it("görsel seçilince önce gönderi kaydedilir, sonra görsel yüklenir", async () => {
    api.updateDealPost.mockResolvedValue(base);
    api.putDealImage.mockResolvedValue({ width: 10, height: 10, mimeType: "image/png", version: 1 });
    const onClose = vi.fn();
    editing(base, vi.fn(), onClose);
    await fill();
    fireEvent.change(picker(), { target: { files: [png()] } });
    expect(screen.getByAltText("Seçilen kampanya görseli önizlemesi")).toHaveAttribute("src", "blob:preview");
    fireEvent.submit(screen.getByLabelText("Başlık").closest("form")!);
    await waitFor(() => expect(onClose).toHaveBeenCalled());
    expect(api.putDealImage).toHaveBeenCalledWith("d1", expect.any(File));
    expect(api.updateDealPost.mock.invocationCallOrder[0]).toBeLessThan(api.putDealImage.mock.invocationCallOrder[0]);
  });
  it("geçersiz tür ve fazla büyük dosya sunucuya gitmeden anlaşılır hata verir", async () => {
    editing();
    await fill();
    fireEvent.change(picker(), { target: { files: [png("a.svg", "image/svg+xml")] } });
    expect(await screen.findByRole("alert")).toHaveTextContent("Yalnız JPEG ve PNG");
    fireEvent.change(picker(), { target: { files: [png("big.png", "image/png", 2 * 1024 * 1024 + 1)] } });
    expect(await screen.findByRole("alert")).toHaveTextContent("çok büyük");
    expect(api.putDealImage).not.toHaveBeenCalled();
  });
  it("yükleme başarısız olursa gönderi bir kez kaydedilir; yeniden deneme gönderiyi tekrar oluşturmaz", async () => {
    api.updateDealPost.mockResolvedValue(base);
    api.putDealImage.mockRejectedValueOnce(new ApiHttpError(429)).mockResolvedValueOnce({ width: 1, height: 1, mimeType: "image/png", version: 2 });
    const onClose = vi.fn();
    editing(base, vi.fn(), onClose);
    await fill();
    fireEvent.change(picker(), { target: { files: [png()] } });
    fireEvent.submit(screen.getByLabelText("Başlık").closest("form")!);
    expect(await screen.findByRole("alert")).toHaveTextContent("yükleme sınırına");
    expect(onClose).not.toHaveBeenCalled();
    fireEvent.click(screen.getByRole("button", { name: "Görseli yeniden dene" }));
    await waitFor(() => expect(onClose).toHaveBeenCalled());
    expect(api.updateDealPost).toHaveBeenCalledTimes(1);
    expect(api.putDealImage).toHaveBeenCalledTimes(2);
  });
  it("başarısız yüklemeden sonra görselsiz devam edilebilir", async () => {
    api.updateDealPost.mockResolvedValue(base);
    api.putDealImage.mockRejectedValue(new ApiHttpError(500));
    const onClose = vi.fn();
    editing(base, vi.fn(), onClose);
    await fill();
    fireEvent.change(picker(), { target: { files: [png()] } });
    fireEvent.submit(screen.getByLabelText("Başlık").closest("form")!);
    fireEvent.click(await screen.findByRole("button", { name: "Görselsiz devam et" }));
    expect(onClose).toHaveBeenCalled();
  });
  it("mevcut görseli kaldırınca silme ucu çağrılır; yetkisiz (404) silme anlaşılır hata verir", async () => {
    const withImage = { ...base, image: { width: 10, height: 10, mimeType: "image/png", version: 1 } };
    api.updateDealPost.mockResolvedValue(withImage);
    api.deleteDealImage.mockRejectedValueOnce(new ApiHttpError(404));
    editing(withImage);
    await fill();
    fireEvent.click(screen.getByRole("button", { name: "Görseli kaldır" }));
    fireEvent.submit(screen.getByLabelText("Başlık").closest("form")!);
    expect(await screen.findByRole("alert")).toHaveTextContent("yetkin yok");
    expect(api.deleteDealImage).toHaveBeenCalledWith("d1");
  });
  it("yeni kampanya paylaşılmadan önce onay modalı açılır; vazgeçilirse istek gitmez, onaylanırsa gider", async () => {
    api.createDealPost.mockResolvedValue(base);
    const onSaved = vi.fn();
    wrap(<DealCreateForm onCancel={vi.fn()} onSaved={onSaved} />);
    await fill();
    const form = screen.getByLabelText("Başlık").closest("form")!;
    fireEvent.submit(form);
    expect(await screen.findByText("Kampanyayı paylaşmak istiyor musun?")).toBeInTheDocument();
    expect(api.createDealPost).not.toHaveBeenCalled();
    fireEvent.click(within(document.querySelector("dialog")!).getByText("Vazgeç"));
    expect(api.createDealPost).not.toHaveBeenCalled();
    fireEvent.submit(form);
    fireEvent.click(await screen.findByRole("button", { name: "Evet, paylaş" }));
    await waitFor(() => expect(onSaved).toHaveBeenCalled());
    expect(api.createDealPost).toHaveBeenCalledTimes(1);
  });
  it("geçersiz fiyat onay modalı açılmadan bildirilir", async () => {
    wrap(<DealCreateForm onCancel={vi.fn()} onSaved={vi.fn()} />);
    await fill();
    fireEvent.change(document.querySelector('input[name="newPrice"]')!, { target: { value: "abc" } });
    const form = screen.getByLabelText("Başlık").closest("form")!;
    form.reportValidity = () => true;
    fireEvent.submit(form);
    expect(await screen.findByRole("alert")).toBeInTheDocument();
    expect(screen.queryByText("Kampanyayı paylaşmak istiyor musun?")).toBeNull();
  });
  it("düzenlemede formda olmayan mağaza adı korunur", async () => {
    api.updateDealPost.mockResolvedValue(base);
    editing();
    fireEvent.submit((await screen.findByLabelText("Başlık")).closest("form")!);
    await waitFor(() => expect(api.updateDealPost).toHaveBeenCalled());
    expect(api.updateDealPost.mock.calls[0][1]).toMatchObject({ sourceName: "Mağaza" });
  });
  describe("bağlantıdan doldurma", () => {
    const source = () => document.querySelector<HTMLInputElement>('input[name="sourceUrl"]')!;
    const leave = (url: string) => { fireEvent.change(source(), { target: { value: url } }); fireEvent.blur(source()); };
    const ok = { status: "OK" as const, title: "Bağlantı başlığı", description: "Bağlantıdan gelen açıklama", image: { mimeType: "image/png", base64: btoa("png") } };
    const create = async () => { wrap(<DealCreateForm onCancel={vi.fn()} onSaved={vi.fn()} />); await screen.findByLabelText("Başlık"); };

    it("boş başlık, açıklama ve görseli doldurur; aynı bağlantıyı tekrar sormaz", async () => {
      api.dealLinkPreview.mockResolvedValue(ok);
      await create();
      leave("https://shop.example/x");
      expect(await screen.findByText(/bağlantıdan dolduruldu/)).toBeInTheDocument();
      expect(screen.getByLabelText("Başlık")).toHaveValue("Bağlantı başlığı");
      expect(screen.getByLabelText("Açıklama")).toHaveValue("Bağlantıdan gelen açıklama");
      expect(screen.getByAltText("Seçilen kampanya görseli önizlemesi")).toHaveAttribute("src", "blob:preview");
      fireEvent.blur(source());
      expect(api.dealLinkPreview).toHaveBeenCalledTimes(1);
    });
    it("kullanıcının yazdığı başlığı ve seçtiği görseli ezmez", async () => {
      api.dealLinkPreview.mockResolvedValue(ok);
      await create();
      await fill("Kendi başlığım");
      fireEvent.change(picker(), { target: { files: [png("benim.png")] } });
      vi.mocked(URL.createObjectURL).mockClear();
      leave("https://shop.example/x");
      expect(await screen.findByText(/yeni bir bilgi yok/)).toBeInTheDocument();
      expect(screen.getByLabelText("Başlık")).toHaveValue("Kendi başlığım");
      expect(URL.createObjectURL).not.toHaveBeenCalled();
    });
    it("desteklenmeyen site, alınamayan bilgi ve hız sınırı için sakin mesaj verir; form kullanılabilir kalır", async () => {
      api.dealLinkPreview.mockResolvedValueOnce({ status: "UNSUPPORTED_HOST", title: null, description: null, image: null })
        .mockResolvedValueOnce({ status: "UNAVAILABLE", title: null, description: null, image: null })
        .mockRejectedValueOnce(new ApiHttpError(429));
      await create();
      leave("https://a.example/1");
      expect(await screen.findByText(/Bu siteden bilgi alınamıyor/)).toBeInTheDocument();
      leave("https://a.example/2");
      expect(await screen.findByText(/Bu bağlantıdan bilgi alınamadı/)).toBeInTheDocument();
      leave("https://a.example/3");
      expect(await screen.findByText(/çok fazla deneme/)).toBeInTheDocument();
      expect(screen.getByLabelText("Başlık")).toBeEnabled();
    });
    it("geçersiz adreste istek gitmez; geç gelen eski yanıt yenisini ezmez", async () => {
      let finish: (value: typeof ok) => void = () => undefined;
      api.dealLinkPreview.mockReturnValueOnce(new Promise((resolve) => { finish = resolve; })).mockResolvedValueOnce({ ...ok, title: "Yeni" });
      await create();
      leave("http://a.example");
      leave("javascript:alert(1)");
      expect(api.dealLinkPreview).not.toHaveBeenCalled();
      leave("https://a.example/eski");
      leave("https://a.example/yeni");
      await waitFor(() => expect(screen.getByLabelText("Başlık")).toHaveValue("Yeni"));
      finish({ ...ok, title: "Eski" });
      await Promise.resolve();
      expect(screen.getByLabelText("Başlık")).toHaveValue("Yeni");
    });
  });
  it("çift gönderimi engeller: yavaş kayıt sürerken ikinci gönderim yeni istek başlatmaz", async () => {
    let finish: (post: DealPost) => void = () => undefined;
    api.updateDealPost.mockReturnValue(new Promise<DealPost>((resolve) => { finish = resolve; }));
    editing();
    await fill();
    const form = screen.getByLabelText("Başlık").closest("form")!;
    fireEvent.submit(form);
    fireEvent.submit(form);
    expect(api.updateDealPost).toHaveBeenCalledTimes(1);
    finish(base);
  });
});
