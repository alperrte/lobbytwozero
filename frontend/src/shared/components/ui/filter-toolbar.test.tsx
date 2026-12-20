import { fireEvent, render, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import { FilterToolbar } from "@/shared/components/ui/filter-toolbar";

const setup = (open: boolean, extra: Partial<Parameters<typeof FilterToolbar>[0]> = {}) => {
  const onToggle = vi.fn();
  render(<FilterToolbar
    filter={{ open, onToggle, panelId: "panel-1", label: "Filtreler", count: 0 }}
    search={<input aria-label="Ara" />}
    views={<div role="group" aria-label="Görünüm" />}
    panel={<input aria-label="Alan" />}
    {...extra}
  />);
  return onToggle;
};

describe("FilterToolbar", () => {
  it("solda Filtreler düğmesi ve arama, sağda görünüm seçici; düğme paneli aria ile bağlar", () => {
    setup(false);
    const button = screen.getByRole("button", { name: "Filtreler" });
    expect(button).toHaveAttribute("aria-expanded", "false");
    expect(button).toHaveAttribute("aria-controls", "panel-1");
    const bar = screen.getByTestId("filter-toolbar");
    expect(bar.querySelector("#panel-1")).not.toBeNull();
    const order = [button, screen.getByLabelText("Ara"), screen.getByRole("group", { name: "Görünüm" })];
    for (let index = 1; index < order.length; index++) expect(order[index - 1].compareDocumentPosition(order[index]) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
  });
  it("kapalıyken panel inert, aria-hidden ve satır yüksekliği 0fr'dir; alanlara erişilemez", () => {
    setup(false);
    const panel = document.getElementById("panel-1")!;
    expect(panel).toHaveAttribute("data-state", "closed");
    expect(panel).toHaveAttribute("aria-hidden", "true");
    expect(panel.hasAttribute("inert")).toBe(true);
    expect(panel.className).toContain("grid-rows-[0fr]");
    expect(panel.className).toContain("invisible");
    expect(screen.queryByRole("textbox", { name: "Alan" })).toBeNull();
  });
  it("açıkken panel normal akışta 1fr'dir, inert değildir ve alanlara erişilir; hareket azaltmada geçiş yoktur", () => {
    setup(true);
    const panel = document.getElementById("panel-1")!;
    expect(screen.getByRole("button", { name: "Filtreler" })).toHaveAttribute("aria-expanded", "true");
    expect(panel).toHaveAttribute("data-state", "open");
    expect(panel.hasAttribute("inert")).toBe(false);
    expect(panel.className).toContain("grid-rows-[1fr]");
    expect(panel.className).toContain("motion-reduce:transition-none");
    expect(panel.className).not.toMatch(/\b(fixed|absolute)\b/);
    expect(screen.getByRole("textbox", { name: "Alan" })).toBeInTheDocument();
  });
  it("düğme tıklanınca onToggle çağrılır", () => {
    const onToggle = setup(false);
    fireEvent.click(screen.getByRole("button", { name: "Filtreler" }));
    expect(onToggle).toHaveBeenCalledTimes(1);
  });
  it("açık panelde Escape paneli kapatır ve odağı Filtreler düğmesine döndürür", () => {
    const onToggle = setup(true);
    const field = screen.getByRole("textbox", { name: "Alan" });
    field.focus();
    fireEvent.keyDown(field, { key: "Escape" });
    expect(onToggle).toHaveBeenCalledTimes(1);
    expect(screen.getByRole("button", { name: "Filtreler" })).toHaveFocus();
  });
  it("düğme odaktayken Escape açık paneli kapatır", () => {
    const onToggle = setup(true);
    fireEvent.keyDown(screen.getByRole("button", { name: "Filtreler" }), { key: "Escape" });
    expect(onToggle).toHaveBeenCalledTimes(1);
  });
  it("kapalı panelde Escape onToggle çağırmaz", () => {
    const onToggle = setup(false);
    fireEvent.keyDown(screen.getByRole("button", { name: "Filtreler" }), { key: "Escape" });
    expect(onToggle).not.toHaveBeenCalled();
  });
  it("içteki açık liste Escape'i tükettiyse (preventDefault) panel açık kalır", () => {
    const onToggle = setup(true, { panel: <input aria-label="Alan" onKeyDown={(event) => { if (event.key === "Escape") event.preventDefault(); }} /> });
    fireEvent.keyDown(screen.getByRole("textbox", { name: "Alan" }), { key: "Escape" });
    expect(onToggle).not.toHaveBeenCalled();
  });
  it("etkin filtre sayısı yalnız 0'dan büyükse rozet olarak görünür", () => {
    setup(false, { filter: { open: false, onToggle: vi.fn(), panelId: "panel-1", label: "Filtreler", count: 3 } });
    expect(screen.getByRole("button", { name: /Filtreler/ })).toHaveTextContent("3");
  });
  it("görünüm ve eylem slotu yoksa sağ grup çizilmez; panel verilmezse panel kabı da yoktur", () => {
    render(<FilterToolbar filter={{ open: false, onToggle: vi.fn(), panelId: "x", label: "Filtreler" }} search={<input aria-label="Ara" />} />);
    expect(document.getElementById("x")).toBeNull();
    expect(screen.getByTestId("filter-toolbar").querySelector(".ms-auto")).toBeNull();
  });
});
