import { render, screen, within } from "@testing-library/react";
import type { CSSProperties } from "react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { PageTransition } from "./page-transition";

const navigation = vi.hoisted(() => ({ pathname: "/tr/oyunlar" }));
vi.mock("next/navigation", () => ({ usePathname: () => navigation.pathname }));

function setup(reduceMotion = false, duration = "220ms") {
  navigation.pathname = "/tr/oyunlar";
  const cancel = vi.fn();
  const animate = vi.fn(() => ({ cancel }));
  const addEventListener = vi.fn<MediaQueryList["addEventListener"]>();
  const removeEventListener = vi.fn<MediaQueryList["removeEventListener"]>();
  vi.stubGlobal("matchMedia", vi.fn(() => ({ matches: reduceMotion, addEventListener, removeEventListener })));
  const markup = (heading: string) => <>
    <nav>Gezinme</nav>
    <main style={{ "--ltz-motion-page": duration } as CSSProperties}
      ref={(element) => { if (element) Object.defineProperty(element, "animate", { value: animate, configurable: true }); }}>
      <h1>{heading}</h1>
    </main>
    <PageTransition />
  </>;
  return { ...render(markup("Oyunlar")), markup, animate, cancel, addEventListener, removeEventListener };
}

afterEach(() => {
  vi.restoreAllMocks();
  vi.unstubAllGlobals();
});

describe("PageTransition", () => {
  it("sayfa değiştiğinde animasyonu yeniler ve DOM'u korur", () => {
    const { animate, cancel, markup, rerender } = setup();
    const main = screen.getByRole("main");
    const nav = screen.getByRole("navigation");
    expect(animate).toHaveBeenCalledOnce();
    expect(animate).toHaveBeenCalledWith([{ opacity: 0.78 }, { opacity: 1 }], expect.objectContaining({ duration: 220 }));
    rerender(markup("Oyunlar"));
    expect(animate).toHaveBeenCalledOnce();

    navigation.pathname = "/tr/kutuphane";
    rerender(markup("Kütüphane"));
    expect(animate).toHaveBeenCalledTimes(2);
    expect(cancel).toHaveBeenCalledOnce();
    expect(screen.getByRole("main")).toBe(main);
    expect(screen.getByRole("navigation")).toBe(nav);
    expect(within(main).getByRole("heading", { name: "Kütüphane" })).toBeInTheDocument();
  });

  it("azaltılmış hareket tercihinde animasyon başlatmaz", () => {
    const { animate } = setup(true);
    expect(animate).not.toHaveBeenCalled();
  });

  it("CSS tarafından saniye olarak yazılan süreyi milisaniyeye çevirir", () => {
    const { animate } = setup(false, "0.22s");
    expect(animate).toHaveBeenCalledWith(expect.any(Array), expect.objectContaining({ duration: 220 }));
  });
});
