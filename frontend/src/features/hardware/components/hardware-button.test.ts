import { describe, expect, it } from "vitest";
import { hardwareButtonClass, hardwareButtonFrame, type HardwareButtonVariant } from "./hardware-button";
import { button, ovalButton, ovalPrimaryButton, primaryButton, subtleButton } from "./hardware-ui";

const measured = ["rounded-xl", "min-h-11", "px-5", "py-2", "text-sm", "font-semibold", "border", "gap-2", "transition-colors", "focus-visible:outline-2", "focus-visible:outline-offset-2", "focus-visible:outline-focus"];
const has = (value: string, ...tokens: string[]) => tokens.every((token) => value.split(/\s+/).includes(token));

describe("hardwareButtonClass", () => {
  it("varsayılan düğme ölçülmüş standarttır: 12px yuvarlak, 44px, 8x20 dolgu, 14px/600", () => {
    expect(has(hardwareButtonClass(), ...measured, "border-control-border", "bg-surface", "text-text-primary", "hover:bg-surface-elevated")).toBe(true);
  });
  it.each<[HardwareButtonVariant, string[]]>([
    ["primary", ["border-primary", "bg-primary", "text-primary-foreground", "hover:bg-secondary"]],
    ["secondary", ["border-control-border", "bg-surface", "hover:bg-surface-elevated"]],
    ["outline", ["border-control-border", "bg-transparent", "hover:bg-surface-elevated"]],
    ["ghost", ["border-transparent", "bg-transparent", "hover:bg-surface-elevated"]],
    ["quiet", ["border-transparent", "bg-transparent", "text-text-secondary", "hover:text-text-primary"]],
    ["destructive", ["border-primary/40", "bg-primary/10", "text-brand-text"]]
  ])("%s ortak tabanı korur ve kendi renklerini ekler", (variant, tokens) => {
    expect(has(hardwareButtonClass({ variant }), ...measured, ...tokens)).toBe(true);
  });
  it("icon varyantı 44x44 kare ve aynı yarıçaptadır", () => {
    const value = hardwareButtonClass({ variant: "icon" });
    expect(has(value, "size-11", "p-0", "rounded-xl")).toBe(true);
    expect(has(value, "px-5")).toBe(false);
  });
  it("compact boyut yalnız yüksekliği 40px yapar (SearchField ile hizalama), yarıçap değişmez", () => {
    const value = hardwareButtonClass({ size: "compact" });
    expect(has(value, "min-h-10", "rounded-xl")).toBe(true);
    expect(has(value, "min-h-11")).toBe(false);
    expect(has(hardwareButtonClass({ variant: "icon", size: "compact" }), "size-10")).toBe(true);
  });
  it("iconOnly her varyanta kare ölçü verir; metin dolgusu ile çakışmaz", () => {
    const value = hardwareButtonClass({ variant: "quiet", size: "compact", iconOnly: true });
    expect(has(value, "size-10", "p-0", "text-text-secondary")).toBe(true);
    expect(value).not.toMatch(/\b(px-4|min-h-10)\b/);
  });
  it("çerçeve renk taşımaz; renkler çağırandadır", () => {
    const value = hardwareButtonFrame("compact");
    expect(has(value, "rounded-xl", "min-h-10", "border", "focus-visible:outline-focus")).toBe(true);
    expect(value).not.toMatch(/\b(bg|text|border)-(transparent|surface|primary|control-border|text-primary)\b/);
  });
  it("tek düğmede aynı özelliği iki kez yazan sınıf yoktur (cn çakışma ayıklamaz)", () => {
    const groups = [/^px-/, /^py-/, /^min-h-/, /^gap-/, /^bg-/, /^text-text-|^text-primary-foreground|^text-brand-text/, /^border-(?!$)/];
    for (const variant of ["primary", "secondary", "outline", "ghost", "quiet", "destructive", "icon"] as const) {
      for (const iconOnly of [false, true]) {
        const tokens = hardwareButtonClass({ variant, size: "compact", iconOnly }).split(/\s+/);
        for (const group of groups) expect(tokens.filter((token) => group.test(token)).length, `${variant} ${String(group)}`).toBeLessThanOrEqual(1);
      }
    }
  });
  it("pasif ve yükleniyor durumlarını tanımlar, hareket azaltmaya uyar; ek sınıf eklenir", () => {
    const value = hardwareButtonClass({ className: "w-full" });
    expect(has(value, "disabled:cursor-not-allowed", "disabled:opacity-50", "aria-busy:cursor-progress", "active:translate-y-px", "motion-reduce:transition-none", "w-full")).toBe(true);
  });
  it("hiçbir varyant kare (rounded-control/rounded-full) köşe kullanmaz", () => {
    for (const variant of ["primary", "secondary", "outline", "ghost", "quiet", "destructive", "icon"] as const) {
      expect(hardwareButtonClass({ variant })).not.toMatch(/rounded-(control|full|panel|none)/);
    }
  });
});

describe("hardware-ui düğme dışa aktarımları", () => {
  it("eski adlar tek yardımcıya eşlenir; kare düğme kalmaz", () => {
    expect(button).toBe(hardwareButtonClass({ variant: "secondary" }));
    expect(ovalButton).toBe(button);
    expect(primaryButton).toBe(hardwareButtonClass({ variant: "primary" }));
    expect(ovalPrimaryButton).toBe(primaryButton);
    expect(subtleButton).toBe(hardwareButtonClass({ variant: "outline" }));
    for (const value of [button, primaryButton, subtleButton]) expect(value).not.toContain("rounded-control");
  });
});
