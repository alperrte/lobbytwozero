import { fireEvent, render, screen, within } from "@testing-library/react";
import { NextIntlClientProvider } from "next-intl";
import { describe, expect, it } from "vitest";
import tr from "@/shared/lib/i18n/messages/tr.json";
import { ContentGallery, type GalleryImage } from "./content-gallery";

const images: GalleryImage[] = [
  { key: "a", src: "https://ltz.example/a.png", alt: "Birinci görsel" },
  { key: "b", src: "https://ltz.example/b.png", alt: "İkinci görsel" },
  { key: "c", src: "https://ltz.example/c.png", alt: "Üçüncü görsel" }
];

function mount(list: GalleryImage[] = images) {
  return render(
    <NextIntlClientProvider locale="tr" messages={tr}>
      <ContentGallery images={list} label="Önizleme görselleri" />
    </NextIntlClientProvider>
  );
}

const shown = () => screen.getByRole("img").getAttribute("alt");
const frame = () => screen.getByRole("group", { name: /görselden/ });
const activeDot = () => {
  const dots = Array.from(screen.getByTestId("gallery-dots").children);
  return dots.findIndex((dot) => dot.className.includes("bg-primary"));
};

describe("ContentGallery (önizleme ve detay carousel'i)", () => {
  it("tek görselde ok, sayaç ve nokta çizilmez", () => {
    mount([images[0]]);
    expect(shown()).toBe("Birinci görsel");
    expect(screen.queryByRole("button", { name: "Sonraki görsel" })).not.toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Önceki görsel" })).not.toBeInTheDocument();
    expect(screen.queryByTestId("gallery-dots")).not.toBeInTheDocument();
    expect(screen.queryByText("1/1")).not.toBeInTheDocument();
  });

  it("görsel yoksa hiçbir şey çizmez", () => {
    const { container } = mount([]);
    expect(container).toBeEmptyDOMElement();
  });

  it("oklarla sırayla gezer; uçlarda ilgili ok kapanır; nokta ve konum etkin görseli izler", () => {
    mount();
    const previous = screen.getByRole("button", { name: "Önceki görsel" });
    const next = screen.getByRole("button", { name: "Sonraki görsel" });
    expect(screen.getByTestId("gallery-dots").children).toHaveLength(3);
    expect(shown()).toBe("Birinci görsel");
    expect(activeDot()).toBe(0);
    expect(previous).toBeDisabled();

    fireEvent.click(next);
    expect(shown()).toBe("İkinci görsel");
    expect(activeDot()).toBe(1);
    expect(screen.getByText("2/3")).toBeInTheDocument();
    expect(frame()).toHaveAccessibleName("3 görselden 2.");

    fireEvent.click(next);
    expect(shown()).toBe("Üçüncü görsel");
    expect(next).toBeDisabled();
    fireEvent.click(previous);
    expect(shown()).toBe("İkinci görsel");
  });

  it("klavye: ←/→ tek adım, Home/End uçlara gider", () => {
    mount();
    fireEvent.keyDown(frame(), { key: "End" });
    expect(shown()).toBe("Üçüncü görsel");
    fireEvent.keyDown(frame(), { key: "ArrowLeft" });
    expect(shown()).toBe("İkinci görsel");
    fireEvent.keyDown(frame(), { key: "Home" });
    expect(shown()).toBe("Birinci görsel");
    fireEvent.keyDown(frame(), { key: "ArrowRight" });
    expect(shown()).toBe("İkinci görsel");
  });

  it("dokunmatik kaydırma: sola kaydırınca sonraki, sağa kaydırınca önceki; kısa veya dikey hareket geçiş yapmaz", () => {
    mount();
    const swipe = (fromX: number, toX: number, fromY = 100, toY = 100) => {
      fireEvent.pointerDown(frame(), { pointerType: "touch", clientX: fromX, clientY: fromY });
      fireEvent.pointerUp(frame(), { pointerType: "touch", clientX: toX, clientY: toY });
    };
    swipe(300, 200);
    expect(shown()).toBe("İkinci görsel");
    swipe(200, 300);
    expect(shown()).toBe("Birinci görsel");
    swipe(300, 280);
    expect(shown()).toBe("Birinci görsel");
    swipe(300, 240, 100, 300);
    expect(shown()).toBe("Birinci görsel");
  });

  it("fare sürüklemesi kaydırma sayılmaz (masaüstünde oklar kullanılır)", () => {
    mount();
    fireEvent.pointerDown(frame(), { pointerType: "mouse", clientX: 300, clientY: 100 });
    fireEvent.pointerUp(frame(), { pointerType: "mouse", clientX: 100, clientY: 100 });
    expect(shown()).toBe("Birinci görsel");
  });

  it("görsel başına açıklama varsa görselle birlikte değişir", () => {
    mount([
      { ...images[0], caption: { text: "Kapak açıklaması", lang: "tr" } },
      { ...images[1], caption: null }
    ]);
    const section = screen.getByRole("region", { name: "Önizleme görselleri" });
    expect(within(section).getByText("Kapak açıklaması")).toBeInTheDocument();
    fireEvent.click(screen.getByRole("button", { name: "Sonraki görsel" }));
    expect(within(section).queryByText("Kapak açıklaması")).not.toBeInTheDocument();
  });
});
