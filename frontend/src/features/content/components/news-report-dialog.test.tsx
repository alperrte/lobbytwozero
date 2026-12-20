import { fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { NextIntlClientProvider } from "next-intl";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { ApiHttpError } from "@/shared/lib/api/client";
import tr from "@/shared/lib/i18n/messages/tr.json";
import { NEWS_REPORT_REASONS, NewsReportDialog } from "./news-report-dialog";

const send = vi.fn();
const onClose = vi.fn();

function mount(open = true) {
  return render(
    <NextIntlClientProvider locale="tr" messages={tr}>
      <NewsReportDialog open={open} title="Haberi raporla" send={send} onClose={onClose} />
    </NextIntlClientProvider>
  );
}

const submit = () => fireEvent.click(screen.getByRole("button", { name: "Raporu gönder" }));

beforeEach(() => vi.clearAllMocks());

describe("NewsReportDialog (haber ve yorum raporu)", () => {
  it("kapalıyken hiçbir şey çizmez", () => {
    mount(false);
    expect(screen.queryByRole("dialog")).not.toBeInTheDocument();
  });

  it("sunucu listesindeki 8 gerekçeyi aynı sırayla sunar", () => {
    mount();
    const radios = screen.getAllByRole("radio");
    expect(radios).toHaveLength(NEWS_REPORT_REASONS.length);
    expect(radios.map((radio) => (radio as HTMLInputElement).value)).toEqual([...NEWS_REPORT_REASONS]);
  });

  it("gerekçe seçilmeden istek atılmaz; hata seçimle birlikte kalkar", async () => {
    mount();
    submit();
    expect(screen.getByText("Bir rapor nedeni seç.")).toBeInTheDocument();
    expect(send).not.toHaveBeenCalled();
    fireEvent.click(screen.getByRole("radio", { name: "Spam" }));
    expect(screen.queryByText("Bir rapor nedeni seç.")).not.toBeInTheDocument();
  });

  it("500 karakteri aşan açıklama gönderilmez ve alan hatalı işaretlenir", () => {
    mount();
    fireEvent.click(screen.getByRole("radio", { name: "Taciz" }));
    const detail = screen.getByRole("textbox", { name: /Ek açıklama/ });
    fireEvent.change(detail, { target: { value: "a".repeat(501) } });
    submit();
    expect(detail).toHaveAttribute("aria-invalid", "true");
    expect(screen.getByText("Açıklama en çok 500 karakter olabilir.")).toBeInTheDocument();
    expect(send).not.toHaveBeenCalled();
  });

  it("gerekçe ve kırpılmış açıklamayla gönderir; başarı yalnız sunucu yanıtından sonra yazılır", async () => {
    let resolve: (value: unknown) => void = () => undefined;
    send.mockReturnValue(new Promise((done) => (resolve = done)));
    mount();
    fireEvent.click(screen.getByRole("radio", { name: "Yanlış bilgi" }));
    fireEvent.change(screen.getByRole("textbox", { name: /Ek açıklama/ }), { target: { value: "  kaynak uydurma  " } });
    submit();
    expect(send).toHaveBeenCalledWith("MISINFORMATION", "kaynak uydurma");
    expect(await screen.findByRole("button", { name: "Gönderiliyor…" })).toBeDisabled();
    expect(screen.queryByText(tr.Content.report.done)).not.toBeInTheDocument();
    resolve({});
    const done = await screen.findByRole("status");
    expect(done).toHaveTextContent(tr.Content.report.done);
    // Başarı mesajının altındaki "Kapat" (pencerenin köşe düğmesi de aynı adı taşır).
    fireEvent.click(within(done.parentElement!).getByRole("button", { name: "Kapat" }));
    expect(onClose).toHaveBeenCalled();
  });

  it.each([
    [409, tr.Content.report.already],
    [422, tr.Content.report.own]
  ])("%i yanıtı kendi mesajıyla gösterilir; form açık kalır", async (status, message) => {
    send.mockRejectedValue(new ApiHttpError(status));
    mount();
    fireEvent.click(screen.getByRole("radio", { name: "Spam" }));
    submit();
    expect(await screen.findByRole("alert")).toHaveTextContent(message);
    expect(screen.queryByRole("status")).not.toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Raporu gönder" })).toBeEnabled();
  });

  it("sunucu hatası gizlenmez ve başarı yazılmaz", async () => {
    send.mockRejectedValue(new ApiHttpError(500));
    mount();
    fireEvent.click(screen.getByRole("radio", { name: "Diğer" }));
    submit();
    await waitFor(() => expect(screen.getByRole("alert")).toBeInTheDocument());
    expect(screen.queryByRole("status")).not.toBeInTheDocument();
  });
});
