import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { availableActions, CommunityReportsPanel } from "./community-reports-panel";

const api = vi.hoisted(() => ({ reportQueue: vi.fn(), target: vi.fn(), moderate: vi.fn() }));
vi.mock("@/features/community", () => ({ communityAdminApi: api, MODERATION_REASON_MAX: 500 }));

const POST = "11111111-1111-4111-8111-111111111111";
const AUTHOR = "22222222-2222-4222-8222-222222222222";

const group = {
  targetType: "POST",
  targetId: POST,
  postId: POST,
  authorId: AUTHOR,
  targetStatus: "VISIBLE",
  preview: "Bu gönderi raporlandı",
  reportCount: 3,
  reasons: { SPAM: 2, HARASSMENT: 1 },
  firstReportedAt: "2026-12-01T10:00:00Z",
  lastReportedAt: "2026-12-02T10:00:00Z"
};

function target(status: "VISIBLE" | "HIDDEN" | "DELETED", reportStatus: "OPEN" | "RESOLVED" = "OPEN") {
  return {
    targetType: "POST",
    targetId: POST,
    postId: POST,
    parentCommentId: null,
    authorId: AUTHOR,
    status,
    title: "Başlık",
    body: status === "DELETED" ? null : "Gönderi metni",
    createdAt: "2026-12-01T09:00:00Z",
    updatedAt: "2026-12-01T09:00:00Z",
    reports: [{ id: "r1", reason: "SPAM", detail: "reklam", status: reportStatus, createdAt: "2026-12-01T10:00:00Z" }],
    history: reportStatus === "RESOLVED" ? [{ action: "HIDE", reason: "spam içerik", createdAt: "2026-12-03T10:00:00Z" }] : []
  };
}

describe("availableActions", () => {
  it("içerik durumuna ve açık rapora göre yalnız uygulanabilir işlemleri verir", () => {
    expect(availableActions("VISIBLE", 1)).toEqual(["HIDE", "REMOVE", "DISMISS"]);
    expect(availableActions("HIDDEN", 0)).toEqual(["RESTORE", "REMOVE"]);
    expect(availableActions("DELETED", 0)).toEqual([]);
  });
});

describe("CommunityReportsPanel", () => {
  beforeEach(() => {
    api.reportQueue.mockReset();
    api.target.mockReset();
    api.moderate.mockReset();
  });

  it("açık rapor gruplarını listeler ve rozet sayısını bildirir", async () => {
    api.reportQueue.mockResolvedValue({ items: [group], page: 0, hasMore: false });
    const onCount = vi.fn();
    render(<CommunityReportsPanel onCount={onCount} />);
    expect(await screen.findByText("Bu gönderi raporlandı")).toBeInTheDocument();
    expect(screen.getByText("Spam ×2, Taciz ×1")).toBeInTheDocument();
    expect(screen.getByText("3 rapor")).toBeInTheDocument();
    expect(api.reportQueue).toHaveBeenCalledWith({ status: "OPEN", targetType: null, page: 0, size: 20 }, expect.any(AbortSignal));
    expect(onCount).toHaveBeenCalledWith(1);
  });

  it("boş kuyrukta dürüst boş durum gösterir", async () => {
    api.reportQueue.mockResolvedValue({ items: [], page: 0, hasMore: false });
    render(<CommunityReportsPanel onCount={() => undefined} />);
    expect(await screen.findByText("Bekleyen rapor yok")).toBeInTheDocument();
  });

  it("yetkisiz yanıtta hatayı gösterir, rozet yazmaz", async () => {
    api.reportQueue.mockRejectedValue(Object.assign(new Error("forbidden"), { status: 403 }));
    const onCount = vi.fn();
    render(<CommunityReportsPanel onCount={onCount} />);
    expect(await screen.findByRole("alert")).toBeInTheDocument();
    expect(onCount).not.toHaveBeenCalled();
  });

  it("içerik açılınca rapor ve işlemleri gösterir; gerekçesiz işlem gönderilmez", async () => {
    api.reportQueue.mockResolvedValue({ items: [group], page: 0, hasMore: false });
    api.target.mockResolvedValue(target("VISIBLE"));
    render(<CommunityReportsPanel onCount={() => undefined} />);
    fireEvent.click(await screen.findByRole("button", { name: /Bu gönderi raporlandı/ }));
    expect(await screen.findByText("Gönderi metni")).toBeInTheDocument();
    expect(screen.getByText("reklam")).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Yeniden yayınla" })).not.toBeInTheDocument();

    fireEvent.click(screen.getByRole("button", { name: "Gizle" }));
    expect(screen.getByRole("alert")).toHaveTextContent("Gerekçe zorunludur.");
    expect(api.moderate).not.toHaveBeenCalled();
  });

  it("gerekçeli gizleme uygulanır, sonuç bildirilir ve kuyruk yenilenir", async () => {
    api.reportQueue.mockResolvedValue({ items: [group], page: 0, hasMore: false });
    api.target.mockResolvedValue(target("VISIBLE"));
    api.moderate.mockResolvedValue(target("HIDDEN", "RESOLVED"));
    render(<CommunityReportsPanel onCount={() => undefined} />);
    fireEvent.click(await screen.findByRole("button", { name: /Bu gönderi raporlandı/ }));
    fireEvent.change(await screen.findByLabelText(/Gerekçe/), { target: { value: "  spam içerik  " } });
    fireEvent.click(screen.getByRole("button", { name: "Gizle" }));

    await waitFor(() => expect(api.moderate).toHaveBeenCalledWith("POST", POST, "HIDE", "spam içerik"));
    expect(await screen.findByText(/İçerik gizlendi/)).toBeInTheDocument();
    await waitFor(() => expect(api.reportQueue).toHaveBeenCalledTimes(2));
  });

  it("kaldırma iki adımlıdır", async () => {
    api.reportQueue.mockResolvedValue({ items: [group], page: 0, hasMore: false });
    api.target.mockResolvedValue(target("VISIBLE"));
    api.moderate.mockResolvedValue(target("DELETED", "RESOLVED"));
    render(<CommunityReportsPanel onCount={() => undefined} />);
    fireEvent.click(await screen.findByRole("button", { name: /Bu gönderi raporlandı/ }));
    fireEvent.change(await screen.findByLabelText(/Gerekçe/), { target: { value: "yasa dışı" } });
    fireEvent.click(screen.getByRole("button", { name: "Kaldır" }));
    expect(api.moderate).not.toHaveBeenCalled();
    fireEvent.click(screen.getByRole("button", { name: "Evet, kaldır" }));
    await waitFor(() => expect(api.moderate).toHaveBeenCalledWith("POST", POST, "REMOVE", "yasa dışı"));
  });

  it("durum çakışmasında (409) hatayı gösterir", async () => {
    api.reportQueue.mockResolvedValue({ items: [group], page: 0, hasMore: false });
    api.target.mockResolvedValue(target("VISIBLE"));
    api.moderate.mockRejectedValue(Object.assign(new Error("conflict"), { status: 409 }));
    render(<CommunityReportsPanel onCount={() => undefined} />);
    fireEvent.click(await screen.findByRole("button", { name: /Bu gönderi raporlandı/ }));
    fireEvent.change(await screen.findByLabelText(/Gerekçe/), { target: { value: "neden" } });
    fireEvent.click(screen.getByRole("button", { name: "Gizle" }));
    expect(await screen.findByRole("alert")).toBeInTheDocument();
  });
});
