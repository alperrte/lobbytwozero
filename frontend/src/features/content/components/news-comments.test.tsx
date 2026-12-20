import { fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { NextIntlClientProvider } from "next-intl";
import { createElement, type ReactNode } from "react";
import { beforeEach, describe, expect, it, vi } from "vitest";
import tr from "@/shared/lib/i18n/messages/tr.json";
import type { Viewer } from "../hooks/use-viewer";
import * as api from "../services/content-api";
import type { NewsComment } from "../types/content.types";
import { commentIssue, NewsComments } from "./news-comments";

const ID = "33333333-3333-4333-8333-333333333333";
const ME = "11111111-1111-4111-8111-111111111111";
const OTHER = "22222222-2222-4222-8222-222222222222";
const ROOT = "55555555-5555-4555-8555-555555555555";
const REPLY = "66666666-6666-4666-8666-666666666666";
const search = vi.hoisted(() => ({ value: "" }));

vi.mock("next/navigation", () => ({
  usePathname: () => "/tr/topluluk/haberler/x",
  useSearchParams: () => new URLSearchParams(search.value)
}));
vi.mock("@/shared/lib/i18n/navigation", () => ({
  Link: ({ href, children, ...rest }: { href: unknown; children: ReactNode }) =>
    createElement("a", { href: typeof href === "string" ? href : JSON.stringify(href), ...rest }, children)
}));
vi.mock("../hooks/use-directory", () => ({
  useAuthors: () => (id: string) => ({ state: "found", value: { userId: id, displayName: id === ME ? "Ben" : "Ada", username: null, avatarUrl: null } })
}));
vi.mock("../services/content-api", () => ({ fetchComments: vi.fn(), createComment: vi.fn(), deleteComment: vi.fn() }));

const comment = (id: string, authorId: string, body: string, parentId: string | null = null): NewsComment => ({
  id,
  contentId: ID,
  parentId,
  authorId,
  body,
  status: "VISIBLE",
  createdAt: "2026-12-19T10:00:00Z"
});

const guest: Viewer = { status: "guest", accountId: null, isAdmin: false, canModerate: false };
const member: Viewer = { status: "authenticated", accountId: ME, isAdmin: false, canModerate: false };
const moderator: Viewer = { status: "authenticated", accountId: OTHER, isAdmin: false, canModerate: true };

let count = 0;
const onCountChange = vi.fn((next: (value: number) => number) => {
  count = next(count);
});

function mount(viewer: Viewer, interactive = true) {
  return render(
    <NextIntlClientProvider locale="tr" messages={tr} timeZone="Europe/Istanbul">
      <NewsComments contentId={ID} viewer={viewer} interactive={interactive} onCountChange={onCountChange} />
    </NextIntlClientProvider>
  );
}

beforeEach(() => {
  Element.prototype.scrollIntoView = vi.fn();
  vi.clearAllMocks();
  count = 0;
  search.value = "";
  vi.mocked(api.fetchComments).mockResolvedValue({
    items: [comment(ROOT, OTHER, "İlk yorum"), comment(REPLY, ME, "Benim yanıtım", ROOT)],
    nextCursor: null,
    commentCount: 2
  });
});

describe("commentIssue", () => {
  it("boş, çok uzun ve denetim karakterli yorumu reddeder", () => {
    expect(commentIssue("   ")).toBe("required");
    expect(commentIssue("a".repeat(2001))).toBe("tooLong");
    expect(commentIssue("merhaba\u0007")).toBe("control");
    expect(commentIssue("Güzel haber\nteşekkürler")).toBeNull();
  });
});

describe("NewsComments", () => {
  it("misafir yorumları okur, yazamaz ve yanıtlayamaz; giriş bağlantısı görür", async () => {
    mount(guest);
    expect(await screen.findByText("İlk yorum")).toBeInTheDocument();
    expect(screen.getByText("Benim yanıtım")).toBeInTheDocument();
    expect(screen.getByRole("link", { name: "Giriş yap" })).toBeInTheDocument();
    expect(screen.queryByRole("textbox")).not.toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Yanıtla" })).not.toBeInTheDocument();
    expect(count).toBe(2);
  });

  it("yorum yazar; sayaç yalnız sunucu onayından sonra artar, ek liste isteği atılmaz", async () => {
    vi.mocked(api.createComment).mockResolvedValue(comment("77777777-7777-4777-8777-777777777777", ME, "Yeni yorum"));
    mount(member);
    await screen.findByText("İlk yorum");
    fireEvent.click(screen.getByRole("button", { name: "Yorum yap" }));
    expect(await screen.findByText("Yorum boş olamaz.")).toBeInTheDocument();
    expect(api.createComment).not.toHaveBeenCalled();

    fireEvent.change(screen.getByRole("textbox", { name: "Yorumun" }), { target: { value: "  Yeni yorum " } });
    fireEvent.click(screen.getByRole("button", { name: "Yorum yap" }));
    expect(await screen.findByText("Yeni yorum", { selector: "p" })).toBeInTheDocument();
    expect(api.createComment).toHaveBeenCalledWith(ID, "Yeni yorum", null);
    expect(count).toBe(3);
    expect(api.fetchComments).toHaveBeenCalledTimes(1);
  });

  it("kök yoruma tek seviye yanıt verilir; yanıtın altında yanıtla düğmesi yoktur", async () => {
    vi.mocked(api.createComment).mockResolvedValue(comment("88888888-8888-4888-8888-888888888888", ME, "Katılıyorum", ROOT));
    mount(member);
    await screen.findByText("İlk yorum");
    const replyButtons = screen.getAllByRole("button", { name: "Yanıtla" });
    expect(replyButtons).toHaveLength(1);
    fireEvent.click(replyButtons[0]);
    fireEvent.change(screen.getByRole("textbox", { name: "Yanıtın" }), { target: { value: "Katılıyorum" } });
    fireEvent.click(screen.getAllByRole("button", { name: "Yanıtla" }).at(-1) as HTMLElement);
    expect(await screen.findByText("Katılıyorum", { selector: "p" })).toBeInTheDocument();
    expect(api.createComment).toHaveBeenCalledWith(ID, "Katılıyorum", ROOT);
  });

  it("kullanıcı yalnız kendi yorumunu siler; başkasının yorumunda sil düğmesi yoktur", async () => {
    vi.mocked(api.deleteComment).mockResolvedValue(undefined);
    mount(member);
    const own = (await screen.findByText("Benim yanıtım")).closest("[id^='comment-']") as HTMLElement;
    const others = screen.getByText("İlk yorum").closest("[id^='comment-']") as HTMLElement;
    expect(within(others).queryByRole("button", { name: "Sil" })).not.toBeInTheDocument();
    fireEvent.click(within(own).getByRole("button", { name: "Sil" }));
    const dialog = await screen.findByRole("dialog");
    fireEvent.click(within(dialog).getByRole("button", { name: "Sil" }));
    await waitFor(() => expect(api.deleteComment).toHaveBeenCalledWith(ID, REPLY));
    await waitFor(() => expect(api.fetchComments).toHaveBeenCalledTimes(2));
  });

  it("moderatör başkasının yorumunu kaldırabilir", async () => {
    mount(moderator);
    const others = (await screen.findByText("Benim yanıtım")).closest("[id^='comment-']") as HTMLElement;
    expect(within(others).getByRole("button", { name: "Kaldır" })).toBeInTheDocument();
  });

  it("silinen ve kaldırılan yorum metni gösterilmez, yer tutucu görünür", async () => {
    vi.mocked(api.fetchComments).mockResolvedValue({
      items: [
        { ...comment(ROOT, OTHER, ""), status: "REMOVED", body: null, authorId: null },
        { ...comment(REPLY, ME, "", ROOT), status: "DELETED", body: null, authorId: null }
      ],
      nextCursor: null,
      commentCount: 0
    });
    mount(member);
    expect(await screen.findByText("Bu yorum moderasyon nedeniyle kaldırıldı.")).toBeInTheDocument();
    expect(screen.getByText("Bu yorum silindi.")).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Sil" })).not.toBeInTheDocument();
  });

  it("bildirimden gelen ?comment= hedef yorumu vurgular", async () => {
    search.value = `comment=${ROOT}`;
    mount(member);
    await screen.findByText("İlk yorum");
    expect(document.getElementById(`comment-${ROOT}`)?.className).toMatch(/ring-1/);
  });

  it("yoruma kapalı içerikte form yoktur", async () => {
    mount(member, false);
    expect(screen.getByText("Bu içerik yoruma açık değil.")).toBeInTheDocument();
    expect(screen.queryByRole("textbox")).not.toBeInTheDocument();
  });
});
