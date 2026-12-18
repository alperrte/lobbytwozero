import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { CommunityForumsPanel } from "./community-forums-panel";

const api = vi.hoisted(() => ({ forums: vi.fn(), moderateForum: vi.fn(), updateForum: vi.fn() }));
vi.mock("@/features/community", () => ({
  communityAdminApi: api,
  MODERATION_REASON_MAX: 500,
  // Gerçek form (doğrulama, oyun seçici, 409) Forumlar sayfasının testlerinde; burada yalnız panel akışı denenir.
  ForumCreateForm: ({ onCancel, onCreated }: { onCancel: () => void; onCreated: () => void }) => (
    <div>
      <button type="button" onClick={onCreated}>Forumu oluştur</button>
      <button type="button" onClick={onCancel}>Vazgeç</button>
    </div>
  )
}));

const FORUM = "33333333-3333-4333-8333-333333333333";

function forum(status: "VISIBLE" | "HIDDEN", title = "Strateji Oyunları") {
  return {
    id: FORUM,
    gameId: null,
    slug: "strateji",
    title,
    description: "Strateji sohbetleri",
    status,
    createdAt: "2026-12-01T09:00:00Z",
    updatedAt: "2026-12-01T09:00:00Z"
  };
}

describe("CommunityForumsPanel", () => {
  beforeEach(() => {
    api.forums.mockReset();
    api.moderateForum.mockReset();
    api.updateForum.mockReset();
  });

  it("yeni forum panelden oluşturulur; liste yenilenir ve sonuç bildirilir", async () => {
    api.forums.mockResolvedValue({ items: [forum("VISIBLE")], page: 0, hasMore: false });
    render(<CommunityForumsPanel />);
    await screen.findByText("Strateji Oyunları");
    const toggle = screen.getByRole("button", { name: "Yeni forum" });
    fireEvent.click(toggle);
    expect(toggle).toHaveAttribute("aria-expanded", "true");

    fireEvent.click(screen.getByRole("button", { name: "Forumu oluştur" }));

    expect(await screen.findByText("Forum oluşturuldu.")).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Forumu oluştur" })).not.toBeInTheDocument();
    await waitFor(() => expect(api.forums).toHaveBeenCalledTimes(2));
  });

  it("gizli forumlar dahil listeler", async () => {
    api.forums.mockResolvedValue({ items: [forum("HIDDEN")], page: 0, hasMore: false });
    render(<CommunityForumsPanel />);
    expect(await screen.findByText("Strateji Oyunları")).toBeInTheDocument();
    expect(screen.getByText(/Gizli/)).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Yeniden aç" })).toBeInTheDocument();
    expect(api.forums).toHaveBeenCalledWith({ status: null, page: 0, size: 20 }, expect.any(AbortSignal));
  });

  it("gerekçeyle gizler ve satırı günceller", async () => {
    api.forums.mockResolvedValue({ items: [forum("VISIBLE")], page: 0, hasMore: false });
    api.moderateForum.mockResolvedValue(forum("HIDDEN"));
    render(<CommunityForumsPanel />);
    fireEvent.click(await screen.findByRole("button", { name: "Gizle" }));
    fireEvent.change(screen.getByLabelText(/Gerekçe/), { target: { value: "kural ihlali" } });
    // Satırdaki aç/kapa düğmesi ile formdaki işlem düğmesi aynı adı taşır; formdaki sonuncudur.
    const buttons = screen.getAllByRole("button", { name: "Gizle" });
    fireEvent.click(buttons[buttons.length - 1]);
    await waitFor(() => expect(api.moderateForum).toHaveBeenCalledWith(FORUM, "HIDE", "kural ihlali"));
    expect(await screen.findByText("Forum gizlendi.")).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Yeniden aç" })).toBeInTheDocument();
  });

  it("başlığı düzenler; boş açıklama gönderilmez", async () => {
    api.forums.mockResolvedValue({ items: [forum("VISIBLE")], page: 0, hasMore: false });
    api.updateForum.mockResolvedValue(forum("VISIBLE", "Yeni Başlık"));
    render(<CommunityForumsPanel />);
    fireEvent.click(await screen.findByRole("button", { name: "Düzenle" }));
    fireEvent.change(screen.getByLabelText(/Başlık/), { target: { value: " Yeni Başlık " } });
    fireEvent.change(screen.getByLabelText(/Açıklama/), { target: { value: "   " } });
    fireEvent.click(screen.getByRole("button", { name: "Kaydet" }));
    await waitFor(() => expect(api.updateForum).toHaveBeenCalledWith(FORUM, { title: "Yeni Başlık", description: undefined }));
    expect(await screen.findByText("Yeni Başlık")).toBeInTheDocument();
  });

  it("boş başlık gönderilmez", async () => {
    api.forums.mockResolvedValue({ items: [forum("VISIBLE")], page: 0, hasMore: false });
    render(<CommunityForumsPanel />);
    fireEvent.click(await screen.findByRole("button", { name: "Düzenle" }));
    fireEvent.change(screen.getByLabelText(/Başlık/), { target: { value: "  " } });
    fireEvent.click(screen.getByRole("button", { name: "Kaydet" }));
    expect(screen.getByRole("alert")).toHaveTextContent("Başlık boş olamaz.");
    expect(api.updateForum).not.toHaveBeenCalled();
  });
});
