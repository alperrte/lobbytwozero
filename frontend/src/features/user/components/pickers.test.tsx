import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { NextIntlClientProvider } from "next-intl";
import { afterEach, beforeAll, describe, expect, it, vi } from "vitest";
import tr from "@/shared/lib/i18n/messages/tr.json";
import { MAX_PLAYER_TYPES, playerTypes } from "../types/profile.types";
import { CountrySelect } from "./country-select";
import { OptionPicker } from "./option-picker";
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
  it("en çok beş tip seçtirir; seçili olan her zaman kaldırılabilir", () => {
    const onChange = vi.fn();
    const chosen = playerTypes.slice(0, MAX_PLAYER_TYPES);
    renderTr(<PlayerTypePicker value={chosen} onChange={onChange} />);
    const buttons = screen.getAllByRole("button");

    expect(MAX_PLAYER_TYPES).toBe(5);
    expect(screen.getByText("5 / 5 seçili")).toBeInTheDocument();
    expect(buttons[MAX_PLAYER_TYPES]).toBeDisabled();
    fireEvent.click(buttons[0] as HTMLElement);
    expect(onChange).toHaveBeenCalledWith(chosen.slice(1));
  });

  it("dördüncü tip seçilebilir (eski sınır 2 değil)", () => {
    const onChange = vi.fn();
    const chosen = playerTypes.slice(0, 3);
    renderTr(<PlayerTypePicker value={chosen} onChange={onChange} />);
    fireEvent.click(screen.getAllByRole("button")[3] as HTMLElement);
    expect(onChange).toHaveBeenCalledWith([...chosen, playerTypes[3]]);
  });

  it("sınır dolmadan yeni tür ekler", () => {
    const onChange = vi.fn();
    renderTr(<PlayerTypePicker value={[]} onChange={onChange} />);
    fireEvent.click(screen.getAllByRole("button")[0] as HTMLElement);
    expect(onChange).toHaveBeenCalledWith([playerTypes[0]]);
  });
});

describe("OptionPicker", () => {
  const options = [
    { code: "steam", label: "Steam", group: "store" },
    { code: "epic", label: "Epic Games", group: "store" },
    { code: "ps5", label: "PlayStation 5", group: "console" }
  ];
  const groups = [
    { id: "store", label: "Mağazalar" },
    { id: "console", label: "Konsol" }
  ];

  it("grupları ayrı kutularda, seçenekleri satır olarak gösterir; sınır dolunca seçilmemişler kapanır", () => {
    const onChange = vi.fn();
    renderTr(<OptionPicker label="Platform" hint="ipucu" options={options} groups={groups} value={["steam"]} onChange={onChange} max={1} />);
    expect(screen.getByText("Mağazalar")).toBeInTheDocument();
    expect(screen.getByText("Konsol")).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Steam", pressed: true })).toBeEnabled();
    expect(screen.getByRole("button", { name: "PlayStation 5", pressed: false })).toBeDisabled();

    fireEvent.click(screen.getByRole("button", { name: "Steam", pressed: true }));
    expect(onChange).toHaveBeenCalledWith([]);
  });

  it("aramayla süzer; eşleşme yoksa boş durumu gösterir", () => {
    renderTr(<OptionPicker label="Tür" hint="ipucu" options={options} value={[]} onChange={vi.fn()} max={10} />);
    const search = screen.getByRole("searchbox", { name: tr.Profile.picker.search });
    fireEvent.change(search, { target: { value: "epic" } });
    expect(screen.getByRole("button", { name: "Epic Games" })).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Steam" })).not.toBeInTheDocument();

    fireEvent.change(search, { target: { value: "zzz" } });
    expect(screen.getByText(tr.Profile.picker.empty)).toBeInTheDocument();
  });

  it("seçili çip seçimi kaldırır", () => {
    const onChange = vi.fn();
    renderTr(<OptionPicker label="Tür" hint="ipucu" options={options} value={["ps5", "steam"]} onChange={onChange} max={10} />);
    fireEvent.click(screen.getByRole("button", { name: "PlayStation 5 seçimini kaldır" }));
    expect(onChange).toHaveBeenCalledWith(["steam"]);
  });
});
