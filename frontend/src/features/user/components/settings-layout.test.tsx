import { act, cleanup, render, screen } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { SettingsNav, useActiveSection, useHashTarget } from "./settings-layout";

const IDS = ["gizlilik", "tercihler", "yas"];

/** Bölümlerin ekrandaki üst kenarını (px) taklit eder; jsdom yerleşim hesaplamaz. */
function placeSections(tops: Record<string, number>) {
  for (const [id, top] of Object.entries(tops)) {
    const element = document.getElementById(id);
    if (element) element.getBoundingClientRect = () => ({ top, bottom: top + 300 }) as DOMRect;
  }
}

function setScroll({ y, height }: { y: number; height: number }) {
  Object.defineProperty(window, "scrollY", { configurable: true, value: y });
  Object.defineProperty(window, "innerHeight", { configurable: true, value: 800 });
  Object.defineProperty(document.documentElement, "scrollHeight", { configurable: true, value: height });
}

function Probe() {
  const active = useActiveSection(IDS);
  return (
    <>
      {IDS.map((id) => (
        <section key={id} id={id} />
      ))}
      <output data-testid="active">{active}</output>
    </>
  );
}

beforeEach(() => {
  // Çerçeve hemen çalıştırılır; dönen 0, kodun "bekleyen çerçeve yok" durumuyla aynıdır.
  vi.spyOn(window, "requestAnimationFrame").mockImplementation((callback) => {
    callback(0);
    return 0;
  });
  window.history.replaceState(null, "", "/");
});
afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
});

describe("useActiveSection", () => {
  it("başlığı etkin çizgiyi geçmiş son bölümü işaretler", () => {
    setScroll({ y: 0, height: 5000 });
    render(<Probe />);
    placeSections({ gizlilik: -400, tercihler: 100, yas: 900 });
    act(() => {
      window.dispatchEvent(new Event("scroll"));
    });
    expect(screen.getByTestId("active")).toHaveTextContent("tercihler");
  });

  it("sayfanın sonunda üste çıkamayan son bölümü işaretler", () => {
    render(<Probe />);
    placeSections({ gizlilik: -900, tercihler: -200, yas: 500 });
    setScroll({ y: 4200, height: 5000 });
    act(() => {
      window.dispatchEvent(new Event("scroll"));
    });
    expect(screen.getByTestId("active")).toHaveTextContent("yas");
  });

  it("menüden tıklanan bölüm, kullanıcı kendisi kaydırana kadar etkin kalır", () => {
    setScroll({ y: 0, height: 5000 });
    render(<Probe />);
    placeSections({ gizlilik: -400, tercihler: 100, yas: 600 });
    act(() => {
      window.history.replaceState(null, "", "#yas");
      window.dispatchEvent(new HashChangeEvent("hashchange"));
      window.dispatchEvent(new Event("scroll"));
    });
    expect(screen.getByTestId("active")).toHaveTextContent("yas");

    act(() => {
      window.dispatchEvent(new Event("wheel"));
      window.dispatchEvent(new Event("scroll"));
    });
    expect(screen.getByTestId("active")).toHaveTextContent("tercihler");
  });
});

function HashProbe({ late }: { late: boolean }) {
  useHashTarget("tr");
  return late ? null : <section id="yas" />;
}

describe("useHashTarget", () => {
  it("öbür dildeki çapayı bu dile çevirir ve bölüme kaydırır", () => {
    const scroll = vi.fn();
    window.HTMLElement.prototype.scrollIntoView = scroll;
    window.history.replaceState(null, "", "/tr/profil/ayarlar#age");
    render(<HashProbe late={false} />);
    expect(window.location.hash).toBe("#yas");
    expect(scroll).toHaveBeenCalledTimes(1);
  });

  it("geç yüklenen bölümü belirince bulur", async () => {
    const scroll = vi.fn();
    window.HTMLElement.prototype.scrollIntoView = scroll;
    window.history.replaceState(null, "", "/tr/profil/ayarlar#yas");
    const { rerender } = render(<HashProbe late />);
    expect(scroll).not.toHaveBeenCalled();
    rerender(<HashProbe late={false} />);
    await vi.waitFor(() => expect(scroll).toHaveBeenCalled());
  });
});

describe("SettingsNav", () => {
  const groups = [{ id: "g", items: IDS.map((id) => ({ id, label: id, icon: "user" as const })) }];

  /** 300 px genişliğinde şerit ve 150 px'lik başlıklar; yatay kaydırma başlıkların yerini değiştirir. */
  function fakeStrip() {
    vi.spyOn(HTMLElement.prototype, "getBoundingClientRect").mockImplementation(function (this: HTMLElement) {
      const href = this.getAttribute("href");
      if (!href) return { left: 0, right: 300 } as DOMRect;
      const left = IDS.indexOf(href.slice(1)) * 150 - (this.closest("nav > ul")?.scrollLeft ?? 0);
      return { left, right: left + 150 } as DOMRect;
    });
  }

  it("etkin başlık şeridin dışında kalırsa onu görünür alana kaydırır, geri dönünce de izler", () => {
    fakeStrip();
    const { rerender } = render(<SettingsNav label="Bölümler" groups={groups} active="gizlilik" />);
    const strip = screen.getByRole("navigation").querySelector("ul") as HTMLUListElement;
    expect(strip.scrollLeft).toBe(0);

    rerender(<SettingsNav label="Bölümler" groups={groups} active="yas" />);
    expect(strip.scrollLeft).toBe(150);

    rerender(<SettingsNav label="Bölümler" groups={groups} active="gizlilik" />);
    expect(strip.scrollLeft).toBe(0);
  });
});
