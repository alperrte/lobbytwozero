import { fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { NextIntlClientProvider } from "next-intl";
import { beforeEach, describe, expect, it, vi } from "vitest";
import tr from "@/shared/lib/i18n/messages/tr.json";

const getRelationship = vi.fn();
const socialApi = { blockUser: vi.fn(), unblockUser: vi.fn() };
vi.mock("@/features/social", () => ({ getRelationship: (...args: unknown[]) => getRelationship(...args), socialApi }));

const { BlockToggle } = await import("./block-toggle");

const renderToggle = () =>
  render(
    <NextIntlClientProvider locale="tr" messages={tr} timeZone="Europe/Istanbul">
      <BlockToggle userId="u1" name="Deniz" />
    </NextIntlClientProvider>
  );

describe("BlockToggle", () => {
  beforeEach(() => {
    getRelationship.mockReset().mockResolvedValue({ userId: "u1", status: "FRIEND", requestId: null });
    socialApi.blockUser.mockReset().mockResolvedValue({});
    socialApi.unblockUser.mockReset().mockResolvedValue(undefined);
  });

  it("onaydan sonra engeller ve engeli kaldır seçeneğine döner", async () => {
    renderToggle();
    fireEvent.click(await screen.findByRole("button", { name: "Engelle" }));
    expect(socialApi.blockUser).not.toHaveBeenCalled();

    fireEvent.click(within(screen.getByRole("dialog")).getByRole("button", { name: "Engelle" }));

    await waitFor(() => expect(socialApi.blockUser).toHaveBeenCalledWith("u1"));
    expect(await screen.findByRole("button", { name: "Engeli kaldır" })).toBeInTheDocument();
    expect(screen.getByRole("status")).toHaveTextContent("Deniz engellendi");
  });

  it("engelliyse kaldırır", async () => {
    getRelationship.mockResolvedValue({ userId: "u1", status: "BLOCKED", requestId: null });
    renderToggle();
    fireEvent.click(await screen.findByRole("button", { name: "Engeli kaldır" }));
    fireEvent.click(within(screen.getByRole("dialog")).getByRole("button", { name: "Engeli kaldır" }));

    await waitFor(() => expect(socialApi.unblockUser).toHaveBeenCalledWith("u1"));
    expect(await screen.findByRole("button", { name: "Engelle" })).toBeInTheDocument();
  });

  it("işlem başarısızsa uyarır ve durum değişmez", async () => {
    socialApi.blockUser.mockRejectedValue(new Error("down"));
    renderToggle();
    fireEvent.click(await screen.findByRole("button", { name: "Engelle" }));
    fireEvent.click(within(screen.getByRole("dialog")).getByRole("button", { name: "Engelle" }));

    expect(await screen.findByRole("alert")).toHaveTextContent("İşlem yapılamadı");
    expect(screen.getByRole("button", { name: "Engelle" })).toBeInTheDocument();
  });

  it("ilişki okunamazsa düğme gösterilmez", async () => {
    getRelationship.mockRejectedValue(new Error("down"));
    renderToggle();
    await waitFor(() => expect(getRelationship).toHaveBeenCalled());
    expect(screen.queryByRole("button")).not.toBeInTheDocument();
  });
});
