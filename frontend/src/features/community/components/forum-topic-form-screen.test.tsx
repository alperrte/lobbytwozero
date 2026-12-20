import { act, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { NextIntlClientProvider } from "next-intl";
import { createElement, type ReactNode } from "react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { ApiHttpError } from "@/shared/lib/api/client";
import tr from "@/shared/lib/i18n/messages/tr.json";
import * as api from "../services/community-api";
import { rememberLastList } from "../services/feed-query";
import { resetPublishFlow } from "../services/publish-flow";
import type { Forum, PostView } from "../types/community.types";
import { ForumTopicFormScreen } from "./forum-topic-form-screen";

const push = vi.fn();
vi.mock("@/features/auth", () => ({
  useRequireSession: () => ({ status: "authenticated", me: { accountId: "11111111-1111-4111-8111-111111111111", roles: [] } })
}));
vi.mock("@/shared/lib/i18n/navigation", () => ({
  useRouter: () => ({ push }),
  usePathname: () => "/community/forums/[forumId]/new",
  Link: ({ href, children, ...rest }: { href: unknown; children: ReactNode }) =>
    createElement("a", { href: typeof href === "string" ? href : JSON.stringify(href), ...rest }, children)
}));
vi.mock("../services/community-api", () => ({
  createPost: vi.fn(),
  uploadPostImage: vi.fn(),
  fetchForum: vi.fn(),
  fetchAuthorCards: vi.fn().mockResolvedValue([]),
  fetchGameCards: vi.fn().mockResolvedValue([])
}));

const FORUM_ID = "0198a3c2-aaaa-7d44-9a55-3f1c2b4d5e01";
const GAME = "0198a3c2-bbbb-7d44-9a55-3f1c2b4d5e02";
const COVER = "https://cdn.example.test/hades.jpg";
const forum: Forum = {
  id: FORUM_ID,
  gameId: GAME,
  slug: "hades-forumu",
  title: "Hades Forumu",
  description: null,
  status: "VISIBLE",
  createdAt: "2026-12-01T10:00:00Z",
  updatedAt: "2026-12-01T10:00:00Z"
};

function mount(forumId = FORUM_ID) {
  return render(
    <NextIntlClientProvider locale="tr" messages={tr}>
      <ForumTopicFormScreen forumId={forumId} />
    </NextIntlClientProvider>
  );
}
const submit = () => screen.getByRole("button", { name: "Konuyu yayınla" });
const titleField = () => screen.getByLabelText(/^Başlık/);
const bodyField = () => screen.getByLabelText(/^Metin/);

beforeEach(() => {
  vi.clearAllMocks();
  vi.mocked(api.fetchForum).mockResolvedValue(forum);
  vi.mocked(api.fetchAuthorCards).mockResolvedValue([]);
  vi.mocked(api.fetchGameCards).mockResolvedValue([{ gameId: GAME, title: "Hades", coverUrl: COVER }]);
});
afterEach(() => {
  act(() => resetPublishFlow());
});

vi.setConfig({ testTimeout: 20_000 });

describe("Forum konusu oluşturma ekranı", () => {
  it("forum otomatik seçilidir; bağlı oyunun gerçek adı ve kapağı gösterilir", async () => {
    const { container } = mount();
    expect(await screen.findByText("Hades Forumu")).toBeInTheDocument();
    // Bağlam kartı (önizleme de oyun adını gösterir; burada kartın kendisi denetlenir).
    await waitFor(() => expect(screen.getAllByRole("definition").map((node) => node.textContent)).toEqual(["Hades Forumu", "Hades"]));
    expect(container.querySelector(`img[src="${COVER}"]`)).not.toBeNull();
    // Konu ekranında gönderi türü ve oyun seçimi yoktur: forum ve oyun adresten gelir.
    expect(screen.queryAllByRole("radio")).toHaveLength(0);
    expect(screen.queryByRole("searchbox")).toBeNull();
  });

  it("üstte büyük 'Yeni konu' başlığı ve açıklaması yerine 'Akışa dön' bağlantısı vardır; akışın son kapsamı korunur", async () => {
    rememberLastList({ kind: "forum", forumId: FORUM_ID });
    const view = mount();
    await screen.findByText("Hades Forumu");
    expect(screen.getByRole("heading", { level: 1, name: "Yeni konu" })).toHaveClass("sr-only");
    expect(screen.queryByText(/Konunu forumda başlat/)).toBeNull();
    expect(screen.getByRole("link", { name: "Akışa dön" })).toHaveAttribute("href", "/community");
    view.unmount();

    rememberLastList({ kind: "feed", query: { scope: "following", sort: "liked" } });
    mount();
    await screen.findByText("Hades Forumu");
    expect(JSON.parse(screen.getByRole("link", { name: "Akışa dön" }).getAttribute("href") ?? "{}")).toEqual({
      pathname: "/community",
      query: { scope: "following", sort: "liked" }
    });
    expect(submit()).toBeInTheDocument();
  });

  it("alan sırası: konu başlığı, açıklama, görseller; düğme 'Konuyu yayınla'", async () => {
    mount();
    await screen.findByText("Hades Forumu");
    const headings = screen.getAllByRole("heading", { level: 2 }).map((node) => node.textContent);
    expect(headings.slice(0, 3)).toEqual(["Konu başlığı", "Açıklama", "Görseller"]);
    expect(submit()).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Paylaş" })).toBeNull();
  });

  it("başlık zorunludur ve 120 karakterle sınırlıdır; boş başlıkla onay açılmaz, istek gitmez", async () => {
    mount();
    await screen.findByText("Hades Forumu");
    expect(titleField()).toHaveAttribute("maxLength", "120");
    fireEvent.change(bodyField(), { target: { value: "Ayrıntılar" } });
    fireEvent.click(submit());
    expect(screen.getByText("Bu alan zorunlu.")).toBeInTheDocument();
    expect(titleField()).toHaveAttribute("aria-invalid", "true");
    expect(screen.queryByRole("dialog")).toBeNull();
    expect(api.createPost).not.toHaveBeenCalled();
  });

  it("onaylanınca konu başlık, açıklama ve forum kimliğiyle yayınlanır; başarıda forumun konu listesine dönülür", async () => {
    vi.mocked(api.createPost).mockResolvedValue({ id: "topic-1" } as PostView);
    mount();
    await screen.findByText("Hades Forumu");
    fireEvent.change(titleField(), { target: { value: "  Son bölüm nasıl geçilir?  " } });
    fireEvent.change(bodyField(), { target: { value: "Zagreus ile takıldım." } });
    fireEvent.click(submit());
    const dialog = await screen.findByRole("dialog");
    expect(within(dialog).getByText("Konu yayınlansın mı?")).toBeInTheDocument();
    await act(async () => {
      fireEvent.click(within(dialog).getByRole("button", { name: "Konuyu yayınla" }));
    });
    await waitFor(() =>
      expect(api.createPost).toHaveBeenCalledWith({ forumId: FORUM_ID, title: "Son bölüm nasıl geçilir?", body: "Zagreus ile takıldım." })
    );
    await waitFor(() => expect(push).toHaveBeenCalledWith({ pathname: "/community/forums/[forumId]", params: { forumId: FORUM_ID } }));
  });

  it("forum bulunamazsa (404) dürüst boş durum gösterilir ve form çizilmez", async () => {
    vi.mocked(api.fetchForum).mockRejectedValue(new ApiHttpError(404));
    mount();
    expect(await screen.findByText(tr.Community.forum.notFoundTitle)).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Konuyu yayınla" })).toBeNull();
  });

  it("geçersiz forum kimliğinde istek atılmaz", () => {
    mount("gecersiz");
    expect(screen.getByText(tr.Community.forum.notFoundTitle)).toBeInTheDocument();
    expect(api.fetchForum).not.toHaveBeenCalled();
  });
});
