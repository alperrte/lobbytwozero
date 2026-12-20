import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { BodyText } from "./body-text";

describe("BodyText (düz metin gövde)", () => {
  it("boş satırla ayrılan blokları paragraf yapar; tek satır sonlarını korur; boş blokları atlar", () => {
    const { container } = render(<BodyText body={"\n\nBirinci paragraf\nikinci satır\n\n\n   \n\nİkinci paragraf\n"} />);
    const paragraphs = container.querySelectorAll("p");
    expect(paragraphs).toHaveLength(2);
    expect(paragraphs[0].textContent).toBe("Birinci paragraf\nikinci satır");
    expect(paragraphs[0]).toHaveClass("whitespace-pre-line");
    expect(paragraphs[1].textContent).toBe("İkinci paragraf");
  });

  it("HTML yorumlanmaz, metin olarak gösterilir", () => {
    const { container } = render(<BodyText body={'<img src=x onerror="alert(1)"><b>kalın</b>'} />);
    expect(container.querySelector("img")).toBeNull();
    expect(container.querySelector("b")).toBeNull();
    expect(screen.getByText('<img src=x onerror="alert(1)"><b>kalın</b>')).toBeInTheDocument();
  });

  it("varsayılan detay ölçüsü ile önizlemedeki kompakt ölçü çakışmaz", () => {
    const base = render(<BodyText body="Metin" />).container.firstElementChild!;
    expect(base).toHaveClass("text-base", "space-y-5");
    expect(base).not.toHaveClass("text-[0.9375rem]");
    const compact = render(<BodyText body="Metin" size="compact" className="mt-4" />).container.firstElementChild!;
    expect(compact).toHaveClass("text-[0.9375rem]", "space-y-4", "mt-4");
    expect(compact).not.toHaveClass("text-base", "space-y-5");
  });
});
