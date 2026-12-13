import { fireEvent, render, screen, within } from "@testing-library/react";
import { NextIntlClientProvider } from "next-intl";
import type { ComponentProps } from "react";
import { describe, expect, it, vi } from "vitest";
import type { TimeLabels } from "../hooks/use-date-labels";
import { EventDateTimeField } from "./event-date-time-field";

const labels: TimeLabels = {
  placeholder: "gg.aa.yyyy", open: "Takvimi aç", dialog: "Tarih seç", today: "Bugün", clear: "Temizle", prevMonth: "Önceki ay", nextMonth: "Sonraki ay",
  month: "Ay", year: "Yıl", invalid: "Geçersiz {example}", hour: "Saat", minute: "Dakika",
  time: "saat", timeDialog: "saat ve dakika seç", done: "Tamam", needDate: "Önce tarihi seç.", afterStart: (time) => `Başlangıç ${time}`
};

function view(props: Partial<ComponentProps<typeof EventDateTimeField>> = {}) {
  const onValueChange = vi.fn();
  render(
    <NextIntlClientProvider locale="tr" messages={{}}>
      <EventDateTimeField id="start" label="Başlangıç" labels={labels} onValueChange={onValueChange} {...props} />
    </NextIntlClientProvider>
  );
  return onValueChange;
}

const trigger = () => screen.getByRole("button", { name: /Başlangıç, saat/ });

describe("EventDateTimeField", () => {
  it("saat ve dakika aynı panelde, iki ayrı listeden seçilir", () => {
    const onValueChange = view({ defaultValue: "2026-12-18T20:00" });
    expect(trigger()).toHaveAccessibleName("Başlangıç, saat: 20:00");
    fireEvent.click(trigger());

    const panel = screen.getByRole("dialog", { name: "Başlangıç: saat ve dakika seç" });
    const hours = within(panel).getByRole("listbox", { name: "Saat" });
    const minutes = within(panel).getByRole("listbox", { name: "Dakika" });
    expect(within(hours).getByRole("option", { name: "20" })).toHaveAttribute("aria-selected", "true");
    expect(within(minutes).getAllByRole("option")).toHaveLength(12);

    fireEvent.click(within(hours).getByRole("option", { name: "21" }));
    fireEvent.click(within(minutes).getByRole("option", { name: "35" }));
    expect(onValueChange).toHaveBeenLastCalledWith("2026-12-18T21:35");
    expect(trigger()).toHaveAccessibleName("Başlangıç, saat: 21:35");

    fireEvent.click(within(panel).getByRole("button", { name: "Tamam" }));
    expect(screen.queryByRole("dialog", { name: /saat ve dakika/ })).not.toBeInTheDocument();
  });

  it("klavye: oklar değeri değiştirir, sağ ok dakikaya geçer, Esc paneli kapatıp düğmeye döner", () => {
    const onValueChange = view({ defaultValue: "2026-12-18T23:55" });
    fireEvent.click(trigger());
    const hours = screen.getByRole("listbox", { name: "Saat" });
    expect(hours).toHaveFocus();

    // 23'te ↓ sınırda kalır; değer değişmediği için bildirim de yapılmaz.
    fireEvent.keyDown(hours, { key: "ArrowDown" });
    expect(onValueChange).not.toHaveBeenCalled();
    fireEvent.keyDown(hours, { key: "ArrowUp" });
    expect(onValueChange).toHaveBeenLastCalledWith("2026-12-18T22:55");
    fireEvent.keyDown(hours, { key: "Home" });
    expect(onValueChange).toHaveBeenLastCalledWith("2026-12-18T00:55");

    fireEvent.keyDown(hours, { key: "ArrowRight" });
    const minutes = screen.getByRole("listbox", { name: "Dakika" });
    expect(minutes).toHaveFocus();
    fireEvent.keyDown(minutes, { key: "ArrowUp" });
    expect(onValueChange).toHaveBeenLastCalledWith("2026-12-18T00:50");

    fireEvent.keyDown(minutes, { key: "Escape" });
    expect(screen.queryByRole("dialog", { name: /saat ve dakika/ })).not.toBeInTheDocument();
    expect(trigger()).toHaveFocus();
  });

  it("adım dışı kayıtlı dakika listede korunur", () => {
    view({ defaultValue: "2026-12-18T20:07" });
    fireEvent.click(trigger());
    const minutes = screen.getByRole("listbox", { name: "Dakika" });
    expect(within(minutes).getByRole("option", { name: "07" })).toHaveAttribute("aria-selected", "true");
    expect(within(minutes).getAllByRole("option")).toHaveLength(13);
  });

  it("aynı günde başlangıç saati ve öncesi kapalıdır; klavye kapalı seçenekleri atlar", () => {
    const onValueChange = view({ defaultValue: "2026-12-25T08:00", after: "2026-12-25T06:10" });
    fireEvent.click(trigger());
    const panel = screen.getByRole("dialog", { name: /saat ve dakika/ });
    expect(within(panel).getByText("Başlangıç 06:10")).toBeInTheDocument();
    const hours = within(panel).getByRole("listbox", { name: "Saat" });
    expect(within(hours).getByRole("option", { name: "05" })).toHaveAttribute("aria-disabled", "true");
    expect(within(hours).getByRole("option", { name: "06" })).not.toHaveAttribute("aria-disabled");

    // 06'ya geçince geçersiz kalan :00 dakikası o saatin ilk uygun dakikasına (06:15) taşınır.
    fireEvent.click(within(hours).getByRole("option", { name: "06" }));
    expect(onValueChange).toHaveBeenLastCalledWith("2026-12-25T06:15");
    const minutes = within(panel).getByRole("listbox", { name: "Dakika" });
    for (const minute of ["00", "05", "10"]) expect(within(minutes).getByRole("option", { name: minute })).toHaveAttribute("aria-disabled", "true");

    // Kapalı seçeneğe tıklamak ve klavyeyle kapalı seçeneğe gitmek değeri değiştirmez.
    onValueChange.mockClear();
    fireEvent.click(within(minutes).getByRole("option", { name: "05" }));
    fireEvent.keyDown(minutes, { key: "ArrowUp" });
    fireEvent.keyDown(minutes, { key: "Home" });
    fireEvent.keyDown(hours, { key: "ArrowUp" });
    expect(onValueChange).not.toHaveBeenCalled();
    fireEvent.keyDown(minutes, { key: "ArrowDown" });
    expect(onValueChange).toHaveBeenLastCalledWith("2026-12-25T06:20");
  });

  it("farklı günlerde saat kısıtı yoktur; dışarıdan düzeltilen değer alana yansır", () => {
    const onValueChange = vi.fn();
    const field = (value: string) => (
      <NextIntlClientProvider locale="tr" messages={{}}>
        <EventDateTimeField id="end" label="Başlangıç" labels={labels} value={value} after="2026-12-25T20:00" onValueChange={onValueChange} />
      </NextIntlClientProvider>
    );
    const { rerender } = render(field("2026-12-26T04:00"));
    fireEvent.click(trigger());
    const hours = screen.getByRole("listbox", { name: "Saat" });
    expect(within(hours).getByRole("option", { name: "00" })).not.toHaveAttribute("aria-disabled");
    expect(screen.queryByText(/Başlangıç 20:00/)).not.toBeInTheDocument();

    rerender(field("2026-12-25T20:05"));
    expect(trigger()).toHaveAccessibleName("Başlangıç, saat: 20:05");
  });

  it("tarih seçilmeden saat düğmesi kapalıdır; tarih yazılınca varsayılan saatle değer üretir", () => {
    const onValueChange = view({ defaultTime: "20:00" });
    expect(trigger()).toBeDisabled();
    expect(trigger()).toHaveAccessibleDescription("Önce tarihi seç.");
    fireEvent.change(screen.getByRole("textbox"), { target: { value: "18.12.2026" } });
    expect(onValueChange).toHaveBeenLastCalledWith("2026-12-18T20:00");
    expect(trigger()).toBeEnabled();
  });
});
