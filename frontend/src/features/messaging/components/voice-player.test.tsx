import { fireEvent, render, screen } from "@testing-library/react";
import { NextIntlClientProvider } from "next-intl";
import { afterEach, describe, expect, it, vi } from "vitest";
import tr from "@/shared/lib/i18n/messages/tr.json";
import { VoicePlayer } from "./voice-player";

function renderPlayer() {
  const view = render(
    <NextIntlClientProvider locale="tr" messages={tr}>
      <VoicePlayer src="/ses.webm" durationMs={65000} />
    </NextIntlClientProvider>
  );
  return view.container.querySelector("audio")!;
}

describe("VoicePlayer", () => {
  afterEach(() => vi.restoreAllMocks());

  it("duraklatır, ileri sarar ve bitince başa döner", () => {
    const pause = vi.spyOn(HTMLMediaElement.prototype, "pause").mockImplementation(() => undefined);
    const audio = renderPlayer();
    expect(screen.getByText("1:05")).toBeInTheDocument();

    fireEvent.play(audio);
    fireEvent.click(screen.getByRole("button", { name: "Duraklat" }));
    expect(pause).toHaveBeenCalled();
    fireEvent.pause(audio);

    fireEvent.change(screen.getByRole("slider", { name: "Kayıtta ileri sar" }), { target: { value: "12" } });
    expect(audio.currentTime).toBe(12);
    expect(screen.getByText("0:12")).toBeInTheDocument();

    fireEvent.timeUpdate(audio);
    fireEvent.ended(audio);
    expect(screen.getByText("1:05")).toBeInTheDocument();
  });

  it("çalınamazsa bunu söyler", async () => {
    vi.spyOn(HTMLMediaElement.prototype, "play").mockRejectedValue(new Error("desteklenmiyor"));
    renderPlayer();
    fireEvent.click(screen.getByRole("button", { name: "Oynat" }));
    expect(await screen.findByText("Çalınamadı")).toBeInTheDocument();
  });
});
