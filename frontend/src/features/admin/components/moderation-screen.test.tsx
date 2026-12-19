import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { NextIntlClientProvider } from "next-intl";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { ApiHttpError } from "@/shared/lib/api/client";
import en from "@/shared/lib/i18n/messages/en.json";
import { ModerationScreen } from "./moderation-screen";

const mocks = vi.hoisted(() => ({
  roles: ["MODERATOR"],
  api: vi.fn(),
  fetchPost: vi.fn(),
  target: vi.fn()
}));

vi.mock("@/features/auth", () => ({
  useRequireSession: () => ({ status: "authenticated", me: { accountId: "moderator-1", roles: mocks.roles } })
}));
vi.mock("@/shared/lib/api/client", async (importOriginal) => ({
  ...await importOriginal<typeof import("@/shared/lib/api/client")>(),
  apiRequest: mocks.api
}));
vi.mock("@/features/community/services/community-api", () => ({ fetchPost: mocks.fetchPost }));
vi.mock("@/features/community/services/community-admin-api", () => ({ communityAdminApi: { target: mocks.target } }));
vi.mock("@/features/community/services/comment-chain", () => ({
  commentHref: (postId: string, commentId: string) => ({ pathname: `/community/posts/${postId}#${commentId}` })
}));
vi.mock("@/shared/lib/i18n/navigation", () => ({
  Link: ({ children, href }: { children: React.ReactNode; href: { pathname: string } }) => <a href={href.pathname}>{children}</a>
}));

const caseRow = { id: "case-1", targetType: "POST", targetId: "post-1", postId: "post-1", authorId: "author-1", reportCount: 2, status: "OPEN", pendingAction: null, failedAction: null };
const commentRow = { ...caseRow, id: "case-2", targetType: "COMMENT", targetId: "comment-1", postId: null };

function mount() {
  render(<NextIntlClientProvider locale="en" messages={en}><ModerationScreen /></NextIntlClientProvider>);
}

beforeEach(() => {
  mocks.roles = ["MODERATOR"];
  mocks.api.mockReset();
  mocks.fetchPost.mockReset();
  mocks.target.mockReset();
  document.cookie = "XSRF-TOKEN=test-csrf; path=/";
});
afterEach(() => {
  cleanup();
  document.cookie = "XSRF-TOKEN=; Max-Age=0; path=/";
});

describe("Community moderation screen", () => {
  it("does not load cases for a player", () => {
    mocks.roles = ["PLAYER"];
    mount();
    expect(screen.getByText("A moderator or administrator account is required.")).toBeInTheDocument();
    expect(mocks.api).not.toHaveBeenCalled();
  });

  it("keeps spoilers hidden until requested and refreshes the case after a HIDE decision", async () => {
    mocks.api.mockResolvedValueOnce([caseRow]).mockResolvedValueOnce({ applyStatus: "PENDING_APPLY" })
      .mockResolvedValueOnce([{ ...caseRow, pendingAction: "HIDE" }]);
    mocks.fetchPost.mockResolvedValue({ title: "Avengers Tower", body: "The rooftop", contentType: "EASTER_EGGS" });
    mount();
    fireEvent.click(await screen.findByRole("button", { name: "Reveal post preview" }));
    expect(mocks.fetchPost).toHaveBeenCalledWith("post-1");
    expect(await screen.findByRole("heading", { name: "Avengers Tower" })).toBeInTheDocument();
    fireEvent.change(screen.getByRole("textbox", { name: "Decision reason" }), { target: { value: "Reviewed the report" } });
    fireEvent.click(screen.getByRole("button", { name: "Hide post" }));
    await waitFor(() => expect(mocks.api).toHaveBeenCalledWith("/api/v1/admin/moderation/cases/case-1/actions", expect.objectContaining({
      method: "POST", body: JSON.stringify({ action: "HIDE", reason: "Reviewed the report" }),
      headers: expect.objectContaining({ "X-XSRF-TOKEN": "test-csrf", "Content-Type": "application/json" })
    })));
    expect(await screen.findByText("Waiting for Community to apply the decision.")).toBeInTheDocument();
    expect(screen.queryByText("Avengers Tower")).not.toBeInTheDocument();
  });

  it("allows an admin to RESTORE with CSRF and prevents duplicate decisions while the case refreshes", async () => {
    mocks.roles = ["ADMIN"];
    mocks.api.mockResolvedValueOnce([{ ...caseRow, status: "RESOLVED" }])
      .mockResolvedValueOnce({ applyStatus: "PENDING_APPLY" })
      .mockReturnValueOnce(new Promise(() => {}));
    mount();
    const button = await screen.findByRole("button", { name: "Restore post" });
    expect(screen.queryByRole("button", { name: "Reveal post preview" })).not.toBeInTheDocument();
    expect(mocks.fetchPost).not.toHaveBeenCalled();
    fireEvent.change(screen.getByRole("textbox"), { target: { value: "Restore after review" } });
    fireEvent.click(button);
    expect(button).toBeDisabled();
    await screen.findByText("Decision recorded.");
    expect(button).toBeDisabled();
    fireEvent.submit(button.closest("form")!);
    expect(mocks.api.mock.calls.filter(([, options]) => options.method === "POST")).toHaveLength(1);
    expect(mocks.api).toHaveBeenCalledWith("/api/v1/admin/moderation/cases/case-1/actions", expect.objectContaining({
      body: JSON.stringify({ action: "RESTORE", reason: "Restore after review" }),
      headers: expect.objectContaining({ "X-XSRF-TOKEN": "test-csrf" })
    }));
  });

  it("does not submit a decision when CSRF cannot be obtained", async () => {
    document.cookie = "XSRF-TOKEN=; Max-Age=0; path=/";
    mocks.api.mockResolvedValueOnce([caseRow]).mockResolvedValueOnce(undefined);
    mount();
    const button = await screen.findByRole("button", { name: "Hide post" });
    fireEvent.change(screen.getByRole("textbox"), { target: { value: "Reviewed the report" } });
    fireEvent.click(button);
    await screen.findByText(/decision could not be recorded/i);
    expect(mocks.api.mock.calls.map(([path]) => path)).toEqual(["/api/v1/admin/moderation/cases?page=0", "/api/v1/auth/csrf"]);
    expect(button).toBeEnabled();
  });

  it("retries an explicit CSRF rejection once with a refreshed token and reports a second rejection", async () => {
    const rejected = new ApiHttpError(403, { code: "CSRF_TOKEN_INVALID" });
    mocks.api.mockResolvedValueOnce([caseRow]).mockRejectedValueOnce(rejected)
      .mockImplementationOnce(async () => { document.cookie = "XSRF-TOKEN=refreshed-csrf; path=/"; })
      .mockRejectedValueOnce(rejected);
    mount();
    const button = await screen.findByRole("button", { name: "Hide post" });
    fireEvent.change(screen.getByRole("textbox"), { target: { value: "Reviewed the report" } });
    fireEvent.click(button);
    await screen.findByText(/decision could not be recorded/i);
    expect(mocks.api.mock.calls.filter(([, options]) => options.method === "POST")
      .map(([, options]) => options.headers["X-XSRF-TOKEN"])).toEqual(["test-csrf", "refreshed-csrf"]);
    expect(button).toBeEnabled();
  });

  it("tells the moderator when the last decision could not be delivered and still offers a new decision", async () => {
    mocks.api.mockResolvedValueOnce([{ ...caseRow, failedAction: "HIDE" }]);
    mount();
    expect(await screen.findByText(/could not be delivered to Community/i)).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Hide post" })).toBeEnabled();
  });

  it("previews a reported comment from Community and hides it with a comment decision", async () => {
    mocks.api.mockResolvedValueOnce([commentRow]).mockResolvedValueOnce({ applyStatus: "PENDING_APPLY" })
      .mockResolvedValueOnce([{ ...commentRow, pendingAction: "HIDE" }]);
    mocks.target.mockResolvedValue({ targetType: "COMMENT", targetId: "comment-1", postId: "post-9", body: "Rude reply" });
    mount();
    expect(await screen.findByText("Community comment comment-1")).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Hide post" })).not.toBeInTheDocument();
    fireEvent.click(screen.getByRole("button", { name: "Reveal comment preview" }));
    expect(mocks.target).toHaveBeenCalledWith("COMMENT", "comment-1");
    expect(mocks.fetchPost).not.toHaveBeenCalled();
    expect(await screen.findByText("Rude reply")).toBeInTheDocument();
    expect(screen.getByRole("link", { name: "Open the comment in its post" })).toHaveAttribute("href", "/community/posts/post-9#comment-1");
    fireEvent.change(screen.getByRole("textbox", { name: "Decision reason" }), { target: { value: "Abusive reply" } });
    fireEvent.click(screen.getByRole("button", { name: "Hide comment" }));
    await waitFor(() => expect(mocks.api).toHaveBeenCalledWith("/api/v1/admin/moderation/cases/case-2/actions", expect.objectContaining({
      method: "POST", body: JSON.stringify({ action: "HIDE", reason: "Abusive reply" })
    })));
    expect(await screen.findByText("Waiting for Community to apply the decision.")).toBeInTheDocument();
  });

  it("dismisses a report without hiding the content", async () => {
    mocks.api.mockResolvedValueOnce([caseRow]).mockResolvedValueOnce({ applyStatus: "PENDING_APPLY" })
      .mockResolvedValueOnce([{ ...caseRow, pendingAction: "DISMISS" }]);
    mount();
    fireEvent.change(await screen.findByRole("textbox", { name: "Decision reason" }), { target: { value: "No rule was broken" } });
    fireEvent.click(screen.getByRole("button", { name: "Dismiss report" }));
    await waitFor(() => expect(mocks.api).toHaveBeenCalledWith("/api/v1/admin/moderation/cases/case-1/actions", expect.objectContaining({
      method: "POST", body: JSON.stringify({ action: "DISMISS", reason: "No rule was broken" })
    })));
  });

  it("shows a dismissed case without a decision form", async () => {
    mocks.api.mockResolvedValueOnce([{ ...commentRow, status: "DISMISSED" }]);
    mount();
    expect(await screen.findByText(/Report dismissed/)).toBeInTheDocument();
    expect(screen.queryByRole("textbox")).not.toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Reveal comment preview" })).not.toBeInTheDocument();
  });

  it("offers no decision form on the moderator's own comment", async () => {
    mocks.api.mockResolvedValueOnce([{ ...commentRow, authorId: "moderator-1" }]);
    mount();
    expect(await screen.findByText("You cannot decide on your own comment.")).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Hide comment" })).not.toBeInTheDocument();
  });

  it("offers no decision form on the moderator's own post", async () => {
    mocks.api.mockResolvedValueOnce([{ ...caseRow, authorId: "moderator-1" }]);
    mount();
    expect(await screen.findByText("You cannot decide on your own post.")).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Hide post" })).not.toBeInTheDocument();
  });
});
