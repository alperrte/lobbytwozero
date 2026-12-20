import { fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { NextIntlClientProvider } from "next-intl";
import { createElement, type ReactNode } from "react";
import { beforeEach, describe, expect, it, vi } from "vitest";
import tr from "@/shared/lib/i18n/messages/tr.json";
import type { Viewer } from "../hooks/use-viewer";
import * as api from "../services/content-api";
import * as save from "../services/content-save";
import type { EditorDraft } from "../services/content-save";
import type { ContentDetail } from "../types/content.types";
import { collectIssues, ContentEditorScreen } from "./content-editor-screen";

const ME = "11111111-1111-4111-8111-111111111111";
const DRAFT_ID = "33333333-3333-4333-8333-333333333333";
const push = vi.fn();
let viewer: Viewer = { status: "guest", accountId: null, isAdmin: false, canModerate: false };

vi.mock("../hooks/use-viewer", () => ({ useViewer: () => viewer }));
vi.mock("@/shared/lib/i18n/navigation", () => ({
  useRouter: () => ({ push, replace: vi.fn() }),
  usePathname: () => "/community/news/new",
  Link: ({ href, children, ...rest }: { href: unknown; children: ReactNode }) =>
    createElement("a", { href: typeof href === "string" ? href : JSON.stringify(href), ...rest }, children)
}));
vi.mock("next/navigation", () => ({ usePathname: () => "/tr/topluluk/haberler/paylas", useSearchParams: () => new URLSearchParams() }));
vi.mock("../services/content-api", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../services/content-api")>()),
  fetchCategories: vi.fn().mockResolvedValue([
    { code: "PATCH", kind: "TOPIC", nameTr: "Yama", nameEn: "Patch" },
    { code: "PC", kind: "PLATFORM", nameTr: "PC", nameEn: "PC" },
    { code: "RPG", kind: "GENRE", nameTr: "RPG", nameEn: "RPG" }
  ]),
  fetchAuthorCards: vi.fn().mockResolvedValue([]),
  fetchGameCards: vi.fn().mockResolvedValue([]),
  searchGames: vi.fn().mockResolvedValue([]),
  fetchLatestDraft: vi.fn().mockResolvedValue(null),
  deleteContent: vi.fn(),
  fetchContent: vi.fn()
}));
vi.mock("../services/content-save", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../services/content-save")>()),
  saveContent: vi.fn(),
  loadBaseline: vi.fn(),
  baselineFrom: vi.fn()
}));

function detail(patch: Partial<ContentDetail> = {}): ContentDetail {
  return {
    interaction: { upvoteCount: 0, downvoteCount: 0, score: 0, commentCount: 0, myVote: null },
    id: DRAFT_ID,
    authorId: ME,
    type: "NEWS",
    status: "DRAFT",
    locale: "tr",
    title: "Kayıtlı taslak başlığı",
    summary: null,
    body: "Taslak gövdesi",
    images: [],
    createdAt: "2026-12-18T10:00:00Z",
    updatedAt: "2026-12-18T10:00:00Z",
    publishedAt: null,
    availableLocales: ["tr"],
    gameId: null,
    categories: ["RPG"],
    sources: [],
    sourcePublicationDate: null,
    featured: false,
    removedAt: null,
    removalReason: null,
    eventId: null,
    campaign: null,
    ...patch
  } as ContentDetail;
}

function renderEditor(mode: "news" | "announcement", onPublished?: (id: string) => void, simpleAnnouncement = false) {
  return render(
    <NextIntlClientProvider locale="tr" messages={tr} timeZone="Europe/Istanbul">
      <ContentEditorScreen mode={mode} embedded={Boolean(onPublished)} onPublished={onPublished} simpleAnnouncement={simpleAnnouncement} />
    </NextIntlClientProvider>
  );
}

const signedIn = (isAdmin = false): Viewer => ({ status: "authenticated", accountId: ME, isAdmin, canModerate: isAdmin });
const titleField = () => screen.getByRole("textbox", { name: /^Başlık/ });
const bodyField = () => screen.getByRole("textbox", { name: /^Haber metni/ });

function draft(patch: Partial<EditorDraft> = {}): EditorDraft {
  return {
    type: "NEWS",
    defaultLocale: "tr",
    texts: { tr: { title: "Yeni sezon başlıyor", summary: "", body: "" }, en: { title: "", summary: "", body: "" } },
    categories: [],
    sources: [],
    sourcePublicationDate: "",
    gameId: "",
    eventId: "",
    pendingImages: [],
    removedImageIds: [],
    campaign: { enabled: false, startsAt: "", endsAt: "" },
    ...patch
  };
}

beforeEach(() => {
  vi.clearAllMocks();
  vi.mocked(api.fetchLatestDraft).mockResolvedValue(null);
  Element.prototype.scrollIntoView = vi.fn();
});

describe("collectIssues (yayın ve taslak doğrulaması ayrıdır)", () => {
  it("görsel yoksa yayın için gövde en az 30 karakterdir; taslakta gövde zorunlu değildir", () => {
    expect(collectIssues(draft(), true, false, false).texts.tr.body).toBe("tooShortForPublish");
    expect(collectIssues(draft(), false, false, false).texts.tr.body).toBeUndefined();
  });

  it("geçerli bir görsel varsa yayın için gövde zorunlu değildir; başlık kuralı aynen kalır", () => {
    expect(collectIssues(draft(), true, false, true).texts.tr.body).toBeUndefined();
    const shortTitle = draft({ texts: { tr: { title: "Kısa", summary: "", body: "" }, en: { title: "", summary: "", body: "" } } });
    expect(collectIssues(shortTitle, true, false, true).texts.tr.title).toBe("tooShortForPublish");
  });
});

describe("ContentEditorScreen", () => {
  it("ADMIN Haber Paylaş formunda yönetici ve kampanya alanları göstermez", async () => {
    viewer = signedIn(true);
    renderEditor("news");
    expect(await screen.findByRole("textbox", { name: /^Başlık/ })).toBeInTheDocument();
    expect(screen.queryByRole("heading", { name: "Yönetici ayarları" })).not.toBeInTheDocument();
    expect(screen.queryByRole("checkbox", { name: /Bu içerik bir kampanya/ })).not.toBeInTheDocument();
  });

  it("sade resmî duyuru formu yalnız gerekli alanları gösterir ve onaydan sonra paylaşır", async () => {
    viewer = signedIn(true);
    vi.mocked(save.saveContent).mockResolvedValue(DRAFT_ID);
    renderEditor("announcement", undefined, true);
    const title = await screen.findByRole("textbox", { name: /^Başlık/ });
    const body = screen.getByRole("textbox", { name: /^Duyuru metni/ });
    expect(api.fetchLatestDraft).not.toHaveBeenCalled();
    expect(screen.getByRole("link", { name: "Haberlere dön" })).toBeInTheDocument();
    expect(screen.queryByRole("textbox", { name: /^Özet/ })).not.toBeInTheDocument();
    expect(screen.queryByText("Kategoriler")).not.toBeInTheDocument();
    expect(screen.queryByText("Kaynaklar")).not.toBeInTheDocument();
    expect(screen.queryByRole("heading", { name: "Yönetici ayarları" })).not.toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Taslak oluştur" })).not.toBeInTheDocument();
    fireEvent.click(screen.getByRole("button", { name: "Paylaş" }));
    expect(title).toHaveAttribute("aria-invalid", "true");
    expect(save.saveContent).not.toHaveBeenCalled();
    fireEvent.change(title, { target: { value: "LTZ duyurusu" } });
    fireEvent.change(body, { target: { value: "Bu duyuru manuel kontrol için paylaşılmaktadır." } });
    fireEvent.click(screen.getByRole("button", { name: "Paylaş" }));
    const dialog = await screen.findByRole("dialog");
    expect(within(dialog).getByText("Resmi duyuruyu paylaşmak istiyor musun?")).toBeInTheDocument();
    fireEvent.click(within(dialog).getByRole("button", { name: "Paylaş" }));
    await waitFor(() => expect(save.saveContent).toHaveBeenCalledTimes(1));
    expect(vi.mocked(save.saveContent).mock.calls[0][2]).toMatchObject({ publish: true, isAdmin: true });
    await waitFor(() => expect(push).toHaveBeenCalledWith("/community/news"));
  });
  it("misafire giriş daveti gösterir; taslak isteği atılmaz", () => {
    viewer = { status: "guest", accountId: null, isAdmin: false, canModerate: false };
    renderEditor("news");
    expect(screen.getByRole("heading", { name: "İçerik yazmak için giriş yap" })).toBeInTheDocument();
    expect(screen.queryByLabelText(/Başlık/)).not.toBeInTheDocument();
    expect(api.fetchLatestDraft).not.toHaveBeenCalled();
  });

  it("resmî duyuru editörü yalnız yöneticiye açılır", () => {
    viewer = signedIn();
    renderEditor("announcement", undefined, true);
    expect(screen.getByRole("heading", { name: "Bu sayfa yalnız yöneticilere açık" })).toBeInTheDocument();
    expect(api.fetchLatestDraft).not.toHaveBeenCalled();
  });

  it("\"Haber Paylaş\" açılışında oyun listesi istenmez; kayıtlı taslak yoksa boş form açılır", async () => {
    viewer = signedIn();
    renderEditor("news");
    expect(screen.getByRole("heading", { level: 1, name: "Haber Paylaş" })).toBeInTheDocument();
    expect(await screen.findByRole("textbox", { name: /^Başlık/ })).toHaveValue("");
    expect(api.fetchLatestDraft).toHaveBeenCalledTimes(1);
    expect(api.fetchLatestDraft).toHaveBeenCalledWith("NEWS", expect.any(AbortSignal));
    expect(api.searchGames).not.toHaveBeenCalled();
    expect(api.fetchGameCards).not.toHaveBeenCalled();
    expect(screen.getByRole("button", { name: "Taslak oluştur" })).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Yayımla" })).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Taslağı sil" })).not.toBeInTheDocument();
    // Eski yapıdaki gereksiz alanlar yoktur: içerik türü seçimi ve "Taslaklarım" bağlantısı.
    expect(screen.queryByRole("group", { name: "İçerik dili" })).not.toBeInTheDocument();
    expect(screen.queryByRole("link", { name: /Taslaklarım/ })).not.toBeInTheDocument();
  });

  it("en son kaydedilen taslak otomatik yüklenir ve bildirilir", async () => {
    viewer = signedIn();
    const saved = detail();
    vi.mocked(api.fetchLatestDraft).mockResolvedValue(saved);
    vi.mocked(save.baselineFrom).mockResolvedValue({ detail: saved, translation: null });
    renderEditor("news");
    expect(await screen.findByRole("textbox", { name: /^Başlık/ })).toHaveValue("Kayıtlı taslak başlığı");
    expect(bodyField()).toHaveValue("Taslak gövdesi");
    expect(screen.getByText(tr.Content.editor.draftRestored)).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Taslağı sil" })).toBeInTheDocument();
  });

  it("boş başlıkla \"Taslak oluştur\" istek atmaz, hatayı alanın altında gösterir", async () => {
    viewer = signedIn();
    renderEditor("news");
    await screen.findByRole("textbox", { name: /^Başlık/ });
    fireEvent.click(screen.getByRole("button", { name: "Taslak oluştur" }));
    expect(titleField()).toHaveAttribute("aria-invalid", "true");
    expect(screen.getByText("Bu alan zorunlu.")).toBeInTheDocument();
    expect(save.saveContent).not.toHaveBeenCalled();
    fireEvent.change(titleField(), { target: { value: "Düzeltilmiş başlık" } });
    expect(titleField()).not.toHaveAttribute("aria-invalid");
    expect(screen.queryByText("Bu alan zorunlu.")).not.toBeInTheDocument();
  });

  it("görselsiz haber kısa gövdeyle yayımlanmaz; taslak olarak kaydedilir ve sayfada kalınır", async () => {
    viewer = signedIn();
    const stored = detail({ title: "Yeni sezon başlıyor", body: "Kısa" });
    vi.mocked(save.saveContent).mockResolvedValue(DRAFT_ID);
    vi.mocked(save.loadBaseline).mockResolvedValue({ detail: stored, translation: null });
    renderEditor("news");
    fireEvent.change(await screen.findByRole("textbox", { name: /^Başlık/ }), { target: { value: "Yeni sezon başlıyor" } });
    fireEvent.change(bodyField(), { target: { value: "Kısa" } });

    fireEvent.click(screen.getByRole("button", { name: "Yayımla" }));
    expect(bodyField()).toHaveAttribute("aria-invalid", "true");
    expect(screen.getByText(/Yayın için en az 30 karakter gerekli/)).toBeInTheDocument();
    expect(save.saveContent).not.toHaveBeenCalled();

    fireEvent.click(screen.getByRole("button", { name: "Taslak oluştur" }));
    await waitFor(() => expect(save.saveContent).toHaveBeenCalledTimes(1));
    expect(vi.mocked(save.saveContent).mock.calls[0][2]).toMatchObject({ publish: false, isAdmin: false });
    expect(await screen.findByText("Taslak kaydedildi.")).toBeInTheDocument();
    expect(save.loadBaseline).toHaveBeenCalledWith(DRAFT_ID);
    expect(push).not.toHaveBeenCalled();
  });

  it("onaydan sonra yayımlanınca Topluluk → Haberler akışına gidilir", async () => {
    viewer = signedIn();
    vi.mocked(save.saveContent).mockResolvedValue(DRAFT_ID);
    renderEditor("news");
    fireEvent.change(await screen.findByRole("textbox", { name: /^Başlık/ }), { target: { value: "Yeni sezon başlıyor" } });
    fireEvent.change(bodyField(), { target: { value: "Yeni sezon bu hafta başlıyor; ayrıntılar aşağıda." } });
    fireEvent.click(screen.getByRole("button", { name: "Yayımla" }));
    expect(screen.getByText("Haberi paylaşmak istiyor musun?")).toBeInTheDocument();
    expect(save.saveContent).not.toHaveBeenCalled();
    fireEvent.click(screen.getByRole("button", { name: "Paylaş" }));
    await waitFor(() => expect(push).toHaveBeenCalledWith("/community/news"));
    expect(vi.mocked(save.saveContent).mock.calls[0][2]).toMatchObject({ publish: true, featureAfterPublish: false });
  });

  it("yönetim panelinde (gömülü) yayımlanınca sayfadan ayrılmaz, geri çağrı çalışır", async () => {
    viewer = signedIn(true);
    vi.mocked(save.saveContent).mockResolvedValue(DRAFT_ID);
    const onPublished = vi.fn();
    renderEditor("announcement", onPublished);
    expect(screen.getByRole("heading", { level: 1, name: "Resmî duyuru oluştur" })).toBeInTheDocument();
    expect(await screen.findByRole("heading", { name: "Yönetici ayarları" })).toBeInTheDocument();
    expect(api.fetchLatestDraft).toHaveBeenCalledWith("ANNOUNCEMENT", expect.any(AbortSignal));
    fireEvent.change(titleField(), { target: { value: "Bakım duyurusu" } });
    fireEvent.change(bodyField(), { target: { value: "Sunucular cuma gecesi iki saat bakımda olacak." } });
    fireEvent.click(screen.getByRole("button", { name: /Duyuruyu yayımla|Yayımla/ }));
    await waitFor(() => expect(onPublished).toHaveBeenCalledWith(DRAFT_ID));
    expect(push).not.toHaveBeenCalled();
    expect(screen.queryByRole("link", { name: "Vazgeç" })).not.toBeInTheDocument();
  });

  it("yazılan metin önizlemede görünür; yönetici ayarları kullanıcıya gizlidir", async () => {
    viewer = signedIn();
    renderEditor("news");
    fireEvent.change(await screen.findByRole("textbox", { name: /^Başlık/ }), { target: { value: "Turnuva finali" } });
    expect(await screen.findByRole("article", { name: "İçerik önizlemesi" })).toHaveTextContent("Turnuva finali");
    expect(screen.queryByRole("heading", { name: "Yönetici ayarları" })).not.toBeInTheDocument();
  });

  it("kaynak alanları sürekli görünür; boş kaynak yayını engellemez", async () => {
    viewer = signedIn();
    renderEditor("news");
    await screen.findByRole("textbox", { name: /^Başlık/ });
    expect(screen.getAllByRole("textbox", { name: /^Başlık/ })).toHaveLength(1);
    expect(screen.getByRole("textbox", { name: /^Kaynak adı/ })).toBeInTheDocument();
    expect(screen.getByRole("textbox", { name: /^Bağlantı/ })).toBeInTheDocument();
    expect(screen.getByRole("button", { name: tr.Content.editor.addSource })).toBeInTheDocument();
    expect(collectIssues(draft({ sources: [{ key: "k", title: "", url: "" }] }), true, false, false).sources).toEqual({});
  });

  it("yayımda genel hata kutusu yoktur; ilk hatalı alana kaydırılıp odaklanılır, hata alan düzelince kalkar", async () => {
    viewer = signedIn();
    renderEditor("news");
    fireEvent.change(await screen.findByRole("textbox", { name: /^Başlık/ }), { target: { value: "Yeni sezon başlıyor" } });
    fireEvent.click(screen.getByRole("button", { name: "Yayımla" }));

    expect(bodyField()).toHaveAttribute("aria-invalid", "true");
    await waitFor(() => expect(bodyField()).toHaveFocus());
    expect(Element.prototype.scrollIntoView).toHaveBeenCalledWith(expect.objectContaining({ block: "center" }));
    expect(screen.queryByText(/alanı düzelt/)).not.toBeInTheDocument();
    expect(save.saveContent).not.toHaveBeenCalled();

    fireEvent.change(bodyField(), { target: { value: "Yeni sezon bu hafta başlıyor; ayrıntılar aşağıda." } });
    expect(bodyField()).not.toHaveAttribute("aria-invalid");
    expect(screen.queryByText(/Yayın için en az 30 karakter gerekli/)).not.toBeInTheDocument();
  });

  it("kaynak bağlantısı isteğe bağlıdır; girilirse yalnız https kabul edilir ve hata alanın altında gösterilir", async () => {
    viewer = signedIn();
    vi.mocked(save.saveContent).mockResolvedValue(DRAFT_ID);
    renderEditor("news");
    fireEvent.change(await screen.findByRole("textbox", { name: /^Başlık/ }), { target: { value: "Yeni sezon başlıyor" } });
    fireEvent.change(bodyField(), { target: { value: "Yeni sezon bu hafta başlıyor; ayrıntılar aşağıda." } });
    const link = screen.getByRole("textbox", { name: /^Bağlantı/ });
    expect(link).not.toBeRequired();

    fireEvent.change(link, { target: { value: "http://ltz.example/haber" } });
    fireEvent.click(screen.getByRole("button", { name: "Yayımla" }));
    expect(link).toHaveAttribute("aria-invalid", "true");
    expect(screen.getByText("Geçerli bir https bağlantısı gir.")).toBeInTheDocument();
    await waitFor(() => expect(link).toHaveFocus());
    expect(save.saveContent).not.toHaveBeenCalled();

    // Bağlantı silinince (ad da boş) satır tamamen boştur: yayını engellemez ve kaydedilmez.
    fireEvent.change(link, { target: { value: "" } });
    expect(link).not.toHaveAttribute("aria-invalid");
    fireEvent.click(screen.getByRole("button", { name: "Yayımla" }));
    fireEvent.click(await screen.findByRole("button", { name: "Paylaş" }));
    await waitFor(() => expect(save.saveContent).toHaveBeenCalledTimes(1));
    const sentDraft = vi.mocked(save.saveContent).mock.calls[0][0];
    expect(sentDraft.sources.every((source) => source.url === "" && source.title === "")).toBe(true);
  });
});
