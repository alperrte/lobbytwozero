import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { NextIntlClientProvider } from "next-intl";
import { afterEach, beforeAll, describe, expect, it, vi } from "vitest";
import tr from "@/shared/lib/i18n/messages/tr.json";
import { playerTypes } from "../types/profile.types";
import { CountrySelect } from "./country-select";
import { PlayerTypePicker } from "./player-type-picker";

function renderTr(node: React.ReactNode) {
  return render(
    <NextIntlClientProvider locale="tr" messages={tr} timeZone="Europe/Istanbul">
      {node}
    </NextIntlClientProvider>
  );
}

beforeAll(() => {
  Element.prototype.scrollIntoView = vi.fn();
});
afterEach(cleanup);

describe("CountrySelect", () => {
  function open(value: string, onChange = vi.fn()) {
    renderTr(<CountrySelect id="country" value={value} onChange={onChange} />);
    fireEvent.click(screen.getByRole("button"));
    return { onChange, search: screen.getByRole("combobox") };
  }

  it("arar ve Enter ile seçer", () => {
    const { onChange, search } = open("");
    fireEvent.change(search, { target: { value: "türkiye" } });
    fireEvent.keyDown(search, { key: "Enter" });
    expect(onChange).toHaveBeenCalledWith("TR");
  });

  it("seçili ülke varken temizleme satırı sunar", () => {
    const { onChange } = open("TR");
    fireEvent.click(screen.getByRole("option", { name: tr.Profile.countryPicker.clear }));
    expect(onChange).toHaveBeenCalledWith("");
  });

  it("ok tuşları etkin satırı listenin sınırları içinde taşır", () => {
    const { search } = open("");
    const active = () => search.getAttribute("aria-activedescendant");
    const first = active();
    fireEvent.keyDown(search, { key: "ArrowUp" });
    expect(active()).toBe(first);
    fireEvent.keyDown(search, { key: "ArrowDown" });
    expect(active()).not.toBe(first);
    fireEvent.keyDown(search, { key: "End" });
    const last = active();
    fireEvent.keyDown(search, { key: "ArrowDown" });
    expect(active()).toBe(last);
    fireEvent.keyDown(search, { key: "Home" });
    expect(active()).toBe(first);
  });

  it("eşleşme yoksa boş durumu gösterir", () => {
    const { search } = open("");
    fireEvent.change(search, { target: { value: "qqqqqq" } });
    expect(screen.getByText(tr.Profile.countryPicker.empty)).toBeInTheDocument();
  });
});

describe("PlayerTypePicker", () => {
  it("en çok iki tür seçtirir; seçili olan her zaman kaldırılabilir", () => {
    const onChange = vi.fn();
    const chosen = playerTypes.slice(0, 2);
    renderTr(<PlayerTypePicker value={chosen} onChange={onChange} />);
    const buttons = screen.getAllByRole("button");

    expect(buttons[2]).toBeDisabled();
    fireEvent.click(buttons[0] as HTMLElement);
    expect(onChange).toHaveBeenCalledWith([chosen[1]]);
  });

  it("sınır dolmadan yeni tür ekler", () => {
    const onChange = vi.fn();
    renderTr(<PlayerTypePicker value={[]} onChange={onChange} />);
    fireEvent.click(screen.getAllByRole("button")[0] as HTMLElement);
    expect(onChange).toHaveBeenCalledWith([playerTypes[0]]);
  });
});
