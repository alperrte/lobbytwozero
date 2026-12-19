import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { NextIntlClientProvider } from "next-intl";
import { afterEach, describe, expect, it, vi } from "vitest";
import messages from "@/shared/lib/i18n/messages/tr.json";
import { Pager } from "./pager";

function mount(props: Partial<Parameters<typeof Pager>[0]> = {}) {
  const onChange = vi.fn();
  render(<NextIntlClientProvider locale="tr" messages={messages}><Pager page={5} pageCount={20} onChange={onChange} {...props} /></NextIntlClientProvider>);
  return onChange;
}
afterEach(cleanup);

describe("Pager", () => {
  it("varsayılanda yalnız Önceki/Sonraki vardır; ilk sayfada Önceki kapalıdır", () => {
    mount({ page: 1 });
    expect(screen.getByRole("button", { name: messages.Pager.previous })).toBeDisabled();
    expect(screen.queryByRole("button", { name: messages.Pager.firstLabel })).toBeNull();
  });
  it("edges: en başa ve en sona gider", () => {
    const onChange = mount({ edges: true });
    fireEvent.click(screen.getByRole("button", { name: messages.Pager.firstLabel }));
    fireEvent.click(screen.getByRole("button", { name: messages.Pager.lastLabel }));
    expect(onChange.mock.calls).toEqual([[1], [20]]);
  });
  it("sayfa numarası yazılıp Enter ile doğrudan o sayfaya gidilir; üst sınıra sıkıştırılır", () => {
    const onChange = mount();
    const input = screen.getByRole("textbox", { name: messages.Pager.page });
    fireEvent.change(input, { target: { value: "77" } });
    fireEvent.submit(input.closest("form")!);
    expect(onChange).toHaveBeenLastCalledWith(20);
    fireEvent.change(input, { target: { value: "12" } });
    fireEvent.submit(input.closest("form")!);
    expect(onChange).toHaveBeenLastCalledWith(12);
  });
  it("hideUnavailable: son sayfada Sonraki/Son, ilk sayfada Önceki/İlk görünmez", () => {
    mount({ page: 20, edges: true, hideUnavailable: true });
    expect(screen.queryByRole("button", { name: messages.Pager.next })).toBeNull();
    expect(screen.queryByRole("button", { name: messages.Pager.lastLabel })).toBeNull();
    expect(screen.getByRole("button", { name: messages.Pager.previous })).toBeEnabled();
    cleanup();
    mount({ page: 1, edges: true, hideUnavailable: true });
    expect(screen.queryByRole("button", { name: messages.Pager.previous })).toBeNull();
    expect(screen.queryByRole("button", { name: messages.Pager.firstLabel })).toBeNull();
    expect(screen.getByRole("button", { name: messages.Pager.next })).toBeEnabled();
  });
  it("hideUnavailable: tek sayfada hiçbir şey çizilmez", () => {
    mount({ page: 1, pageCount: 1, hideUnavailable: true });
    expect(screen.queryByRole("navigation")).toBeNull();
  });
});
