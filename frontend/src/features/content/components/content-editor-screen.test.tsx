import { act, fireEvent, render, screen } from "@testing-library/react";
import { NextIntlClientProvider } from "next-intl";
import { createElement, type ReactNode } from "react";
import { beforeEach, describe, expect, it, vi } from "vitest";
import en from "@/shared/lib/i18n/messages/en.json";
import tr from "@/shared/lib/i18n/messages/tr.json";
import type { Viewer } from "../hooks/use-viewer";
import * as api from "../services/content-api";
import { ContentEditorScreen } from "./content-editor-screen";

let viewer: Viewer = { status: "guest", accountId: null, isAdmin: false, canModerate: false };

vi.mock("../hooks/use-viewer", () => ({ useViewer: () => viewer }));
vi.mock("@/shared/lib/i18n/navigation", () => ({
  useRouter: () => ({ push: vi.fn(), replace: vi.fn() }),
  usePathname: () => "/news/new",
  Link: ({ href, children, ...rest }: { href: unknown; children: ReactNode }) =>
    createElement("a", { href: typeof href === "string" ? href : JSON.stringify(href), ...rest }, children)
}));
vi.mock("next/navigation", () => ({ usePathname: () => "/tr/haberler/yeni", useSearchParams: () => new URLSearchParams() }));
vi.mock("../services/content-api", () => ({
  fetchCategories: vi.fn().mockResolvedValue([
    { code: "PATCH", kind: "TOPIC", nameTr: "Yama", nameEn: "Patch" },
    { code: "PC", kind: "PLATFORM", nameTr: "PC", nameEn: "PC" }
  ]),
  fetchAuthorCards: vi.fn().mockResolvedValue([]),
  fetchGameCards: vi.fn().mockResolvedValue([]),
  searchGames: vi.fn().mockResolvedValue([]),
  createDraft: vi.fn(),
  fetchContent: vi.fn()
}));

function renderEditor(mode: "news" | "announcement") {
  return render(
    <NextIntlClientProvider locale="tr" messages={tr} timeZone="Europe/Istanbul">
      <ContentEditorScreen mode={mode} />
    </NextIntlClientProvider>
  );
}

beforeEach(() => {
  vi.clearAllMocks();
});

describe("ContentEditorScreen", () => {
  it("misafire giriş daveti gösterir, form göstermez", () => {
    viewer = { status: "guest", accountId: null, isAdmin: false, canModerate: false };
    renderEditor("news");
    expect(screen.getByRole("heading", { name: "İçerik yazmak için giriş yap" })).toBeInTheDocument();
    expect(screen.queryByLabelText(/Başlık/)).not.toBeInTheDocument();
  });

  it("resmî duyuru formu yalnız yöneticiye açılır", () => {
    viewer = { status: "authenticated", accountId: "11111111-1111-4111-8111-111111111111", isAdmin: false, canModerate: false };
    renderEditor("announcement");
    expect(screen.getByRole("heading", { name: "Bu sayfa yalnız yöneticilere açık" })).toBeInTheDocument();
  });

  it("boş başlıkla kaydetmede istek atmaz, hata özetini gösterir", () => {
    viewer = { status: "authenticated", accountId: "11111111-1111-4111-8111-111111111111", isAdmin: false, canModerate: false };
    renderEditor("news");
    fireEvent.click(screen.getByRole("button", { name: "Taslağı kaydet" }));
    expect(screen.getByRole("heading", { name: /alanı düzelt/ })).toBeInTheDocument();
    expect(screen.getByRole("link", { name: /Başlık: Bu alan zorunlu/ })).toBeInTheDocument();
    expect(api.createDraft).not.toHaveBeenCalled();
  });

  it("yazılan metin canlı önizlemede görünür; yönetici ayarları kullanıcıya gizlidir", () => {
    viewer = { status: "authenticated", accountId: "11111111-1111-4111-8111-111111111111", isAdmin: false, canModerate: false };
    renderEditor("news");
    fireEvent.change(screen.getByRole("textbox", { name: /^Başlık/ }), { target: { value: "Turnuva finali" } });
    const preview = screen.getByRole("region", { name: "İçerik önizlemesi" });
    expect(preview).toHaveTextContent("Turnuva finali");
    expect(screen.queryByRole("heading", { name: "Yönetici ayarları" })).not.toBeInTheDocument();
  });

  it("yönetici duyuru formunda yönetici ayarlarını görür", () => {
    viewer = { status: "authenticated", accountId: "11111111-1111-4111-8111-111111111111", isAdmin: true, canModerate: true };
    renderEditor("announcement");
    expect(screen.getByRole("heading", { name: "Yönetici ayarları" })).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Duyuruyu yayımla" })).toBeInTheDocument();
  });

  it("dil sekmeleri klavyeyle gezilir; Home/End sekme sırasına göre çalışır (İngilizce arayüzde ana dil English)", async () => {
    viewer = { status: "authenticated", accountId: "11111111-1111-4111-8111-111111111111", isAdmin: false, canModerate: false };
    render(
      <NextIntlClientProvider locale="en" messages={en} timeZone="Europe/Istanbul">
        <ContentEditorScreen mode="news" />
      </NextIntlClientProvider>
    );
    const [first, last] = screen.getAllByRole("tab");
    expect(first).toHaveAttribute("aria-selected", "true");
    expect(first).toHaveTextContent(/English/);
    fireEvent.keyDown(first, { key: "End" });
    await act(() => new Promise((resolve) => requestAnimationFrame(() => resolve(undefined))));
    expect(last).toHaveAttribute("aria-selected", "true");
    expect(last).toHaveFocus();
    fireEvent.keyDown(last, { key: "Home" });
    await act(() => new Promise((resolve) => requestAnimationFrame(() => resolve(undefined))));
    expect(first).toHaveAttribute("aria-selected", "true");
    expect(first).toHaveFocus();
  });

  it("içerik dili görünür TR/EN seçimidir; İngilizce seçilince ilk sekme English olur ve Türkçe isteğe bağlı çeviri kalır", () => {
    viewer = { status: "authenticated", accountId: "11111111-1111-4111-8111-111111111111", isAdmin: false, canModerate: false };
    renderEditor("news");
    const group = screen.getByRole("group", { name: "İçerik dili" });
    expect(group).toHaveTextContent("otomatik çeviri yapılmaz");
    expect(screen.getByRole("radio", { name: /Türkçe/ })).toBeChecked();
    fireEvent.click(screen.getByRole("radio", { name: /English/ }));
    const [first, last] = screen.getAllByRole("tab");
    expect(first).toHaveTextContent(/English.*içerik dili/);
    expect(first).toHaveAttribute("aria-selected", "true");
    expect(last).toHaveTextContent(/Türkçe.*isteğe bağlı çeviri/);
  });

  it("kategori seçimi Konu ve Platform alanlarına ayrılır; ikisi aynı sınırı paylaşır", async () => {
    viewer = { status: "authenticated", accountId: "11111111-1111-4111-8111-111111111111", isAdmin: false, canModerate: false };
    renderEditor("news");
    const categories = screen.getByRole("group", { name: "Kategoriler" });
    expect(categories).toHaveTextContent("Konu");
    expect(categories).toHaveTextContent("Platform");
    expect(await screen.findByText(/0 \/ \d+ kategori seçildi \(konu ve platform birlikte sayılır\)/)).toBeInTheDocument();
  });
});
