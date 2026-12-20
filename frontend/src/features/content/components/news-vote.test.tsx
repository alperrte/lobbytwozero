import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import { NextIntlClientProvider } from "next-intl";
import { useState } from "react";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { ApiHttpError } from "@/shared/lib/api/client";
import tr from "@/shared/lib/i18n/messages/tr.json";
import * as api from "../services/content-api";
import type { Interaction } from "../types/content.types";
import { NewsVote } from "./news-vote";

vi.mock("../services/content-api", () => ({ voteContent: vi.fn(), clearContentVote: vi.fn() }));

const ID = "33333333-3333-4333-8333-333333333333";
const START: Interaction = { upvoteCount: 2, downvoteCount: 1, score: 1, commentCount: 0, myVote: null };
const onLogin = vi.fn();

function Harness({ guest = false, initial = START }: { guest?: boolean; initial?: Interaction }) {
  const [interaction, setInteraction] = useState(initial);
  return <NewsVote contentId={ID} interaction={interaction} guest={guest} onLogin={onLogin} onChange={setInteraction} />;
}

function mount(props: { guest?: boolean; initial?: Interaction } = {}) {
  return render(
    <NextIntlClientProvider locale="tr" messages={tr}>
      <Harness {...props} />
    </NextIntlClientProvider>
  );
}

const state = (myVote: Interaction["myVote"], up: number, down: number) => ({ contentId: ID, myVote, upvoteCount: up, downvoteCount: down, score: up - down });

beforeEach(() => vi.clearAllMocks());

describe("NewsVote (Topluluk oyuyla aynı kurallar)", () => {
  it("misafir oy veremez, giriş istenir; istek atılmaz", () => {
    mount({ guest: true });
    fireEvent.click(screen.getByRole("button", { name: /Yukarı oy ver/ }));
    expect(onLogin).toHaveBeenCalledTimes(1);
    expect(api.voteContent).not.toHaveBeenCalled();
  });

  it("yukarı oy verir, aynı oka yeniden basınca geri alır; sayaçlar yalnız sunucu yanıtıyla değişir", async () => {
    vi.mocked(api.voteContent).mockResolvedValue(state("UP", 3, 1));
    vi.mocked(api.clearContentVote).mockResolvedValue(state(null, 2, 1));
    mount();
    expect(screen.getByRole("group", { name: "Haber oyu: 2 yukarı oy, 1 aşağı oy" })).toBeInTheDocument();

    fireEvent.click(screen.getByRole("button", { name: "Yukarı oy ver, şu an 2 yukarı oy" }));
    const remove = await screen.findByRole("button", { name: "Yukarı oyu geri al, şu an 3 yukarı oy" });
    expect(remove).toHaveAttribute("aria-pressed", "true");
    expect(screen.getByRole("group", { name: "Haber oyu: 3 yukarı oy, 1 aşağı oy" })).toBeInTheDocument();
    expect(api.voteContent).toHaveBeenCalledWith(ID, "UP");

    fireEvent.click(remove);
    expect(await screen.findByRole("group", { name: "Haber oyu: 2 yukarı oy, 1 aşağı oy" })).toBeInTheDocument();
    expect(api.clearContentVote).toHaveBeenCalledWith(ID);
  });

  it("karşı oka basmak yönü değiştirir (kişi başı tek oy)", async () => {
    vi.mocked(api.voteContent).mockResolvedValue(state("DOWN", 2, 2));
    mount({ initial: { ...START, upvoteCount: 3, score: 2, myVote: "UP" } });
    fireEvent.click(screen.getByRole("button", { name: "Aşağı oy ver, şu an 1 aşağı oy" }));
    expect(await screen.findByRole("button", { name: "Aşağı oyu geri al, şu an 2 aşağı oy" })).toHaveAttribute("aria-pressed", "true");
    expect(api.voteContent).toHaveBeenCalledWith(ID, "DOWN");
    expect(api.clearContentVote).not.toHaveBeenCalled();
    expect(screen.getByRole("group", { name: "Haber oyu: 2 yukarı oy, 2 aşağı oy" })).toBeInTheDocument();
  });

  it("yayımlanmamış içerikte (409) sayaç değişmez, hata gösterilir", async () => {
    vi.mocked(api.voteContent).mockRejectedValue(new ApiHttpError(409));
    mount();
    fireEvent.click(screen.getByRole("button", { name: /Yukarı oy ver/ }));
    expect(await screen.findByRole("alert")).toHaveTextContent(tr.Content.errors.notInteractive);
    await waitFor(() => expect(screen.getByRole("group", { name: "Haber oyu: 2 yukarı oy, 1 aşağı oy" })).toBeInTheDocument());
  });
});
