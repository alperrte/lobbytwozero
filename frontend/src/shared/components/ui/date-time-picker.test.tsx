import { fireEvent, render, screen } from "@testing-library/react";
import { NextIntlClientProvider } from "next-intl";
import { describe, expect, it, vi } from "vitest";
import { DateTimePicker, type DateTimePickerLabels } from "./date-time-picker";

const labels: DateTimePickerLabels = {
  placeholder: "gg.aa.yyyy", open: "Takvimi aç", dialog: "Tarih seç", today: "Bugün", clear: "Temizle", prevMonth: "Önceki ay", nextMonth: "Sonraki ay",
  month: "Ay", year: "Yıl", invalid: "Geçersiz {example}", hour: "Saat", minute: "Dakika"
};
const view = (props: Partial<React.ComponentProps<typeof DateTimePicker>> = {}) => render(
  <NextIntlClientProvider locale="tr" messages={{}}><DateTimePicker id="dt" name="endsAt" labels={labels} {...props} /></NextIntlClientProvider>);
const hidden = () => document.querySelector<HTMLInputElement>('input[type="hidden"][name="endsAt"]')!;

describe("DateTimePicker", () => {
  it("varsayılan değeri tarih ve saate böler; gizli alan yerel biçimi taşır", () => {
    view({ defaultValue: "2026-12-05T18:30" });
    expect(screen.getByRole("textbox")).toHaveValue("05.12.2026");
    expect(hidden().value).toBe("2026-12-05T18:30");
  });
  it("tarih yazılınca varsayılan saatle (23:59) değer üretir ve bildirir", () => {
    const onValueChange = vi.fn();
    view({ onValueChange });
    expect(hidden().value).toBe("");
    fireEvent.change(screen.getByRole("textbox"), { target: { value: "10.12.2026" } });
    expect(hidden().value).toBe("2026-12-10T23:59");
    expect(onValueChange).toHaveBeenLastCalledWith("2026-12-10T23:59");
  });
  it("tarih seçilmeden saat seçimi kapalıdır; tarih temizlenince değer boşalır", () => {
    view({ defaultValue: "2026-12-05T18:30" });
    fireEvent.change(screen.getByRole("textbox"), { target: { value: "" } });
    expect(hidden().value).toBe("");
    expect(screen.getByRole("combobox", { name: "Saat" })).toBeDisabled();
  });
  it("kapalıyken tarih, takvim ve saat değiştirilemez", () => {
    view({ defaultValue: "2026-12-05T18:30", disabled: true });
    expect(screen.getByRole("textbox")).toBeDisabled();
    expect(screen.getByRole("button", { name: "Takvimi aç" })).toBeDisabled();
    expect(screen.getByRole("combobox", { name: "Saat" })).toBeDisabled();
  });
  it("beş dakikalık ızgaraya uymayan mevcut dakika korunur", () => {
    view({ defaultValue: "2026-12-05T18:07" });
    expect(hidden().value).toBe("2026-12-05T18:07");
  });
  it("bugün yerel güne göredir (UTC bir gün geride olsa da) ve min öncesi günler kapalıdır", () => {
    vi.useFakeTimers({ toFake: ["Date"] });
    try {
      vi.setSystemTime(new Date(2026, 10, 30, 0, 30));
      view({ min: "2026-11-30" });
      fireEvent.click(screen.getByRole("button", { name: "Takvimi aç" }));
      expect(screen.getByRole("gridcell", { name: /30 Kasım 2026/ })).toHaveAttribute("aria-current", "date");
      expect(screen.getByRole("gridcell", { name: /29 Kasım 2026/ })).toBeDisabled();
      fireEvent.click(screen.getByRole("button", { name: "Bugün" }));
      expect(hidden().value).toBe("2026-11-30T23:59");
    } finally {
      vi.useRealTimers();
    }
  });
  it("altta yer yoksa takvim yukarı açılır", () => {
    const box = vi.spyOn(HTMLElement.prototype, "getBoundingClientRect").mockReturnValue({ top: 700, bottom: 744 } as DOMRect);
    view();
    fireEvent.click(screen.getByRole("button", { name: "Takvimi aç" }));
    expect(screen.getByRole("dialog")).toHaveClass("bottom-full");
    box.mockRestore();
  });
});
