import { fireEvent, render, screen, within } from "@testing-library/react";
import { NextIntlClientProvider } from "next-intl";
import { describe, expect, it, vi } from "vitest";
import tr from "@/shared/lib/i18n/messages/tr.json";
import type { Category, FilterOptions } from "../types/hardware";
import { CatalogFilters, type FilterOptionsState } from "./catalog-filters";

const option = (value: string, label = value) => ({ value, label, count: 1 });
const ready = (options: FilterOptions): FilterOptionsState => ({ data: options, loading: false, reload: vi.fn() });
function show(category: Category | undefined, state: FilterOptionsState, query = "") {
  const onApply = vi.fn();
  render(<NextIntlClientProvider locale="tr" messages={tr}><CatalogFilters category={category} search={new URLSearchParams(query)} filterOptions={state} onApply={onApply} /></NextIntlClientProvider>);
  return onApply;
}
const select = (name: string) => screen.getByRole("combobox", { name });
/** Özel açılır listeyi açar ve seçenek etiketlerini döndürür. */
const optionLabels = (name: string) => {
  fireEvent.click(select(name));
  const labels = within(screen.getByRole("listbox")).getAllByRole("option").map((item) => item.textContent);
  fireEvent.keyDown(select(name), { key: "Escape" });
  return labels;
};
/** Çoklu seçimde liste açık kalır; seçimler bitince Esc ile kapatılır. */
const pick = (name: string, ...labels: string[]) => {
  fireEvent.click(select(name));
  for (const label of labels) fireEvent.click(within(screen.getByRole("listbox")).getByRole("option", { name: label }));
  fireEvent.keyDown(select(name), { key: "Escape" });
};
const hidden = (name: string) => Array.from(document.querySelectorAll<HTMLInputElement>(`input[type=hidden][name=${name}]`)).map((input) => input.value);

describe("CatalogFilters", () => {
  it("CPU: çekirdek sayısı ve marka çoklu seçilir, taban hızı ve TDP elle girilir", () => {
    const onApply = show("CPU", ready({ brandId: [option("brand-1", "AMD"), option("brand-2", "Intel")], coreCount: [option("6"), option("8"), option("12")] }));
    expect(screen.getAllByRole("spinbutton")).toHaveLength(4);
    expect(optionLabels("Çekirdek sayısı")).toEqual(["6", "8", "12"]);
    pick("Çekirdek sayısı", "6", "12");
    pick("Marka", "AMD", "Intel");
    fireEvent.change(document.querySelector("input[name=minClockMhz]")!, { target: { value: "3000" } });
    fireEvent.change(document.querySelector("input[name=maxPowerWatts]")!, { target: { value: "105" } });
    fireEvent.click(screen.getByRole("button", { name: "Filtreleri uygula" }));
    expect(onApply).toHaveBeenCalledWith(expect.objectContaining({ coreCount: ["6", "12"], brandId: ["brand-1", "brand-2"], minClockMhz: "3000", maxPowerWatts: "105", page: "0" }));
    expect(onApply.mock.calls[0][0]).not.toHaveProperty("minCoreCount");
  });

  it("tek satır düzen: ara başlık yok, aralık kutuları yer tutucu ve alan adını taşıyan erişilebilir adla gelir", () => {
    show("CPU", ready({ brandId: [], coreCount: [] }));
    expect(screen.queryByRole("heading", { level: 3 })).toBeNull();
    const min = screen.getByRole("spinbutton", { name: "Taban hızı En az" });
    expect(min).toHaveAttribute("placeholder", "Min");
    expect(min).toHaveAttribute("name", "minClockMhz");
    expect(screen.getByRole("spinbutton", { name: "TDP En fazla" })).toHaveAttribute("name", "maxPowerWatts");
    expect(screen.getByRole("group", { name: "Taban hızı (MHz)" })).toBeInTheDocument();
  });

  it("seçili değerler tetikleyicide özetlenir ve URL'deki tekrarlanan parametreler seçili gelir", () => {
    show("MOTHERBOARD", ready({ brandId: [], socket: [option("AM5"), option("AM4"), option("LGA1700")] }), "socket=AM5&socket=LGA1700");
    expect(select("İşlemci soketi").textContent).toContain("AM5");
    expect(select("İşlemci soketi").textContent).toContain("+1");
    expect(hidden("socket")).toEqual(["AM5", "LGA1700"]);
  });

  it("seçim kaldırılınca boş dizi gider ve URL'deki eski değer temizlenir", () => {
    const onApply = show("MOTHERBOARD", ready({ brandId: [], socket: [option("AM5")] }), "socket=AM5");
    pick("İşlemci soketi", "AM5");
    fireEvent.click(screen.getByRole("button", { name: "Filtreleri uygula" }));
    expect(onApply).toHaveBeenCalledWith(expect.objectContaining({ socket: [] }));
  });

  it("GPU: Marka, Üretici (NVIDIA/AMD/Intel), Model ve Video belleği çoklu seçilir", () => {
    const onApply = show("GPU", ready({ brandId: [option("b1", "ASUS")], gpuVendor: [option("NVIDIA"), option("AMD"), option("INTEL")], chipset: [option("GeForce RTX 4070")], capacityGb: [option("8"), option("12")] }));
    expect(optionLabels("Üretici")).toEqual(["NVIDIA", "AMD", "Intel"]);
    pick("Üretici", "NVIDIA", "Intel");
    pick("Video belleği", "8 GB", "12 GB");
    fireEvent.click(screen.getByRole("button", { name: "Filtreleri uygula" }));
    expect(onApply).toHaveBeenCalledWith(expect.objectContaining({ gpuVendor: ["NVIDIA", "INTEL"], capacityGb: ["8", "12"], chipset: [], brandId: [] }));
  });

  it("CPU: tümleşik grafik onay kutusu işaretliyken true gider, işaretsizken URL'deki eski değer boşaltılır", () => {
    const onApply = show("CPU", ready({ brandId: [] }));
    fireEvent.click(screen.getByRole("checkbox", { name: "Tümleşik grafik" }));
    fireEvent.click(screen.getByRole("button", { name: "Filtreleri uygula" }));
    expect(onApply).toHaveBeenLastCalledWith(expect.objectContaining({ integratedGraphics: "true", page: "0" }));
  });

  it("CPU: URL'de integratedGraphics=true ise kutu işaretli gelir ve işareti kaldırınca değer boş gider", () => {
    const onApply = show("CPU", ready({ brandId: [] }), "integratedGraphics=true");
    const box = screen.getByRole("checkbox", { name: "Tümleşik grafik" }) as HTMLInputElement;
    expect(box.checked).toBe(true);
    fireEvent.click(box);
    fireEvent.click(screen.getByRole("button", { name: "Filtreleri uygula" }));
    expect(onApply).toHaveBeenLastCalledWith(expect.objectContaining({ integratedGraphics: "" }));
  });

  it("onay kutusu yalnız işlemcide görünür", () => {
    show("GPU", ready({ brandId: [] }));
    expect(screen.queryByRole("checkbox")).toBeNull();
  });

  it("GPU: model ve video belleği; RAM: hız ve CAS değerleri birimle gösterilir", () => {
    show("GPU", ready({ brandId: [], chipset: [option("GeForce RTX 4070")], capacityGb: [option("12"), option("16")] }));
    expect(select("Model")).toBeDefined();
    expect(optionLabels("Video belleği")).toEqual(["12 GB", "16 GB"]);
  });

  it("RAM: bellek türü, kapasite, hız ve CAS açılır listeleri gelir", () => {
    show("RAM", ready({ brandId: [], memoryType: [option("DDR5")], capacityGb: [option("32")], clockMhz: [option("6000")], casLatency: [option("30")] }));
    expect(optionLabels("Hız")).toContain("6.000 MT/s");
    expect(optionLabels("CAS gecikmesi")).toContain("CL30");
    expect(select("Toplam kapasite")).toBeDefined();
    expect(select("Bellek türü")).toBeDefined();
  });

  it("anakart alanlarını sunar, seçimi aynı adlı parametreyle gönderir", () => {
    const onApply = show("MOTHERBOARD", ready({ brandId: [], socket: [option("AM5")], formFactor: [option("ATX")], maximumMemoryGb: [option("192")], memorySlots: [option("4")] }), "maximumMemoryGb=192");
    expect(select("Azami bellek").textContent).toBe("192 GB");
    expect(hidden("maximumMemoryGb")).toEqual(["192"]);
    for (const label of ["İşlemci soketi", "Form faktörü", "Bellek yuvası"]) expect(select(label)).toBeDefined();
    pick("Bellek yuvası", "4");
    fireEvent.click(screen.getByRole("button", { name: "Filtreleri uygula" }));
    expect(onApply).toHaveBeenCalledWith(expect.objectContaining({ maximumMemoryGb: ["192"], memorySlots: ["4"] }));
  });

  it("depolama: tür, kapasite ve arayüz çoklu seçim olarak gelir", () => {
    show("STORAGE", ready({ brandId: [], storageType: [option("SSD")], capacityGb: [option("1000")], interfaceType: [option("M.2 PCIe 4.0 X4")] }));
    expect(select("Depolama türü")).toBeDefined();
    expect(optionLabels("Kapasite")).toContain("1 TB");
    expect(select("Arayüz")).toBeDefined();
  });

  it("kategori yokken yalnız marka; yüklenirken liste kilitli; hatada yeniden dene sunulur", () => {
    const reload = vi.fn();
    show(undefined, { loading: false, error: new Error("x"), reload });
    expect(screen.queryAllByRole("combobox")).toHaveLength(1);
    fireEvent.click(screen.getByRole("button", { name: "Yeniden yükle" }));
    expect(reload).toHaveBeenCalled();
  });

  it("seçenekler yüklenirken açılır listeler devre dışıdır", () => {
    show("GPU", { loading: true, reload: vi.fn() });
    for (const box of screen.getAllByRole("combobox")) expect((box as HTMLButtonElement).disabled).toBe(true);
  });

  it("en az en fazladan büyükse göndermez", () => {
    const onApply = show("CPU", ready({ brandId: [], coreCount: [] }));
    fireEvent.change(document.querySelector("input[name=minPowerWatts]")!, { target: { value: "200" } });
    fireEvent.change(document.querySelector("input[name=maxPowerWatts]")!, { target: { value: "100" } });
    fireEvent.click(screen.getByRole("button", { name: "Filtreleri uygula" }));
    expect(onApply).not.toHaveBeenCalled();
  });

  it("Tümünü temizle filtre parametrelerini boşaltır", () => {
    const onApply = show("RAM", ready({ brandId: [] }), "casLatency=30&brandId=x");
    fireEvent.click(screen.getByRole("button", { name: "Tümünü temizle" }));
    expect(onApply).toHaveBeenCalledWith(expect.objectContaining({ casLatency: "", brandId: "", brand: "", minCapacityGb: "", capacityGb: "", gpuVendor: "", page: "0" }));
  });

  it("kategori seçiliyken eski teknik değer notu gösterilmez", () => {
    show("CPU", ready({ brandId: [] }));
    expect(screen.queryByText(/yalnız kayıtlı teknik değerlerle/)).toBeNull();
  });

  it("kategori yokken kategori seçme yönlendirmesi gösterilir", () => {
    show(undefined, ready({ brandId: [] }));
    expect(screen.getByText(/bir kategori seç/)).toBeDefined();
  });
});

describe("CatalogFilters: ilk açılış ve kategori geçişi (GPU regresyonu)", () => {
  const gpuNames = ["Marka", "Üretici", "Model", "Video belleği"];
  const names = () => screen.getAllByRole("combobox").map((box) => box.getAttribute("aria-label") ?? box.textContent);
  const frame = (category: Category | undefined, state: FilterOptionsState) => (
    <NextIntlClientProvider locale="tr" messages={tr}><CatalogFilters category={category} search={new URLSearchParams()} filterOptions={state} onApply={vi.fn()} /></NextIntlClientProvider>
  );
  const gpuOptions: FilterOptions = { brandId: [option("b1", "ASUS")], gpuVendor: [option("NVIDIA")], chipset: [option("GeForce RTX 4070")], capacityGb: [option("8")] };

  it("GPU doğrudan açılınca seçenekler yüklenirken bile dört alanın hepsi çizilir", () => {
    show("GPU", { loading: true, reload: vi.fn() });
    for (const name of gpuNames) expect(screen.getByRole("combobox", { name })).toBeDefined();
    expect(screen.getAllByRole("combobox")).toHaveLength(4);
    expect(screen.queryByText(/bir kategori seç/)).toBeNull();
  });

  it("GPU doğrudan açılınca seçenekler yüklendikten sonra da aynı dört alan vardır", () => {
    show("GPU", ready(gpuOptions));
    for (const name of gpuNames) expect((screen.getByRole("combobox", { name }) as HTMLButtonElement).disabled).toBe(false);
    expect(screen.getAllByRole("combobox")).toHaveLength(4);
  });

  it("yavaş (hâlâ bekleyen) seçenekler alanları gizlemez; yüklenince yalnız etkinleşir", () => {
    const { rerender } = render(frame("GPU", { loading: true, reload: vi.fn() }));
    expect(screen.getAllByRole("combobox")).toHaveLength(4);
    for (const box of screen.getAllByRole("combobox")) expect((box as HTMLButtonElement).disabled).toBe(true);
    rerender(frame("GPU", ready(gpuOptions)));
    expect(screen.getAllByRole("combobox")).toHaveLength(4);
    for (const box of screen.getAllByRole("combobox")) expect((box as HTMLButtonElement).disabled).toBe(false);
  });

  it("CPU'dan GPU'ya geçince yalnız GPU alanları gösterilir; CPU alanı ve sayı girişleri kalmaz", () => {
    const { rerender } = render(frame("CPU", ready({ brandId: [], coreCount: [option("6")] })));
    expect(screen.getByRole("combobox", { name: "Çekirdek sayısı" })).toBeDefined();
    rerender(frame("GPU", { loading: true, reload: vi.fn() }));
    expect(screen.queryByRole("combobox", { name: "Çekirdek sayısı" })).toBeNull();
    expect(screen.queryAllByRole("spinbutton")).toHaveLength(0);
    for (const name of gpuNames) expect(screen.getByRole("combobox", { name })).toBeDefined();
    rerender(frame("GPU", ready(gpuOptions)));
    expect(screen.getAllByRole("combobox")).toHaveLength(4);
    expect(names().length).toBe(4);
  });

  it("kategori seçiliyken yalnız Marka + kategori ipucu görünmez; ipucu yalnız kategorisiz durumdadır", () => {
    show("GPU", ready(gpuOptions));
    expect(screen.queryByText(/bir kategori seç/)).toBeNull();
  });

  it("kategori yokken yalnız Marka ve kategori seçme ipucu görünür", () => {
    show(undefined, ready({ brandId: [option("b1", "ASUS")] }));
    expect(screen.getAllByRole("combobox")).toHaveLength(1);
    expect(screen.getByRole("combobox", { name: "Marka" })).toBeDefined();
    expect(screen.getByText(/bir kategori seç/)).toBeDefined();
  });
});
