import { fireEvent, render, screen } from "@testing-library/react";
import { NextIntlClientProvider } from "next-intl";
import { createElement, type ReactNode } from "react";
import { beforeEach, describe, expect, it, vi } from "vitest";
import tr from "@/shared/lib/i18n/messages/tr.json";
import { CommunityFrame, NewPostLink } from "./community-frame";

const session = vi.hoisted(() => ({ value: { status: "guest" } as Record<string, unknown> }));
const search = vi.hoisted(() => ({ value: "" }));
const path = vi.hoisted(() => ({ value: "/community" }));

vi.mock("@/features/auth", () => ({ useSession: () => session.value }));
vi.mock("next/navigation", () => ({ useSearchParams: () => new URLSearchParams(search.value) }));
vi.mock("@/shared/lib/i18n/navigation", () => ({
  usePathname: () => path.value,
  Link: ({ href, children, ...rest }: { href: unknown; children: ReactNode }) =>
    createElement("a", { href: typeof href === "string" ? href : JSON.stringify(href), ...rest }, children)
}));

function mount() {
  return render(
    <NextIntlClientProvider locale="tr" messages={tr}>
      <CommunityFrame title="Topluluk Akış" description="Açıklama" action={<NewPostLink />}>
        <p>içerik</p>
      </CommunityFrame>
    </NextIntlClientProvider>
  );
}

beforeEach(() => {
  session.value = { status: "guest" };
  search.value = "";
  path.value = "/community";
});

describe("CommunityFrame (ortak içerik containerı)", () => {
  it("başlık, sekmeler ve içerik aynı sarmalayıcıdadır; genişlik/hiza ortak kabuktan gelir (frontend-layout.md)", () => {
    mount();
    const container = screen.getByRole("heading", { level: 1 }).closest("header")?.parentElement as HTMLElement;
    expect(container.className).not.toMatch(/mx-auto|w-\[|max-w-/);
    expect(container.contains(screen.getByRole("navigation"))).toBe(true);
    expect(container.contains(screen.getByText("içerik"))).toBe(true);
  });

  it("Oyun Forumları ayrı sekme değildir; misafir 'Tümü' ve 'Haberler' sekmelerini görür, 'Gönderilerim' burada yoktur", () => {
    mount();
    const links = screen.getAllByRole("link").filter((link) => link.closest("nav") && !link.getAttribute("aria-label"));
    expect(links.map((link) => link.textContent)).toEqual(["Tümü", "Haberler"]);
    expect(links[0]).toHaveAttribute("aria-current", "page");
    expect(links[1]).toHaveAttribute("href", "/community/news");
    expect(links[1]).not.toHaveAttribute("aria-current");
    expect(screen.queryByText("Oyun Forumları")).toBeNull();
    expect(screen.getByRole("heading", { level: 1 })).toHaveTextContent("Topluluk Akış");
  });

  it("oturumlu kullanıcı 'Tümü' ve 'Takip ettiklerim' sekmelerini görür; sekme değişimi süzgeçleri korur", () => {
    session.value = { status: "authenticated", me: { accountId: "a", roles: ["PLAYER"] } };
    search.value = "scope=following&sort=popular&q=rehber";
    mount();
    const links = screen.getAllByRole("link").filter((link) => link.closest("nav") && !link.getAttribute("aria-label"));
    expect(links.map((link) => link.textContent)).toEqual(["Tümü", "Takip ettiklerim", "Haberler"]);
    expect(links[1]).toHaveAttribute("aria-current", "page");
    expect(links[0]).not.toHaveAttribute("aria-current");
    expect(JSON.parse(links[0].getAttribute("href") as string)).toEqual({ pathname: "/community", query: { q: "rehber", sort: "popular" } });
    expect(JSON.parse(links[1].getAttribute("href") as string)).toEqual({ pathname: "/community", query: { scope: "following", q: "rehber", sort: "popular" } });
  });

  it.each(["/community/news", "/community/news/0198a3c2-aaaa-7d44-9a55-3f1c2b4d5e66"])(
    "Haberler sekmesi haber adreslerinde etkindir, Tümü değildir: %s",
    (pathname) => {
      path.value = pathname;
      mount();
      const links = screen.getAllByRole("link").filter((link) => link.closest("nav") && !link.getAttribute("aria-label"));
      expect(links.find((link) => link.textContent === "Haberler")).toHaveAttribute("aria-current", "page");
      expect(links.find((link) => link.textContent === "Tümü")).not.toHaveAttribute("aria-current");
    }
  );

  it("gizli başlıkta büyük başlık ve açıklama görünmez; h1 ekran okuyucuya kalır ve eylem sekme satırına taşınır", () => {
    render(
      <NextIntlClientProvider locale="tr" messages={tr}>
        <CommunityFrame title="Topluluk Akış" headingHidden action={<NewPostLink inline />}>
          <p>içerik</p>
        </CommunityFrame>
      </NextIntlClientProvider>
    );
    const heading = screen.getByRole("heading", { level: 1 });
    expect(heading).toHaveTextContent("Topluluk Akış");
    expect(heading).toHaveClass("sr-only");
    expect(document.querySelector("header")).toBeNull();
    const create = screen.getByRole("link", { name: "Gönderi oluştur" });
    expect(screen.getByRole("navigation").contains(create)).toBe(true);
    expect(create.parentElement?.className).not.toContain("mt-4");
  });

  it("'Gönderi oluştur' yalnız '+' ikonlu 40×40 butondur; erişilebilir adı ve ipucu aynıdır; oluşturma sayfasına gider", () => {
    mount();
    const link = screen.getByRole("link", { name: "Gönderi oluştur" });
    expect(link).toHaveAttribute("href", "/community/new");
    expect(link.className).toContain("size-10");
    expect(link.className).toContain("bg-primary");
    expect(link.textContent).toBe("");
    expect(screen.queryByRole("tooltip")).toBeNull();
    fireEvent.mouseEnter(link);
    expect(screen.getByRole("tooltip")).toHaveTextContent("Gönderi oluştur");
    expect(link).toHaveAttribute("aria-describedby", screen.getByRole("tooltip").id);
    fireEvent.keyDown(document, { key: "Escape" });
    expect(screen.queryByRole("tooltip")).toBeNull();
    fireEvent.focus(link);
    expect(screen.getByRole("tooltip")).toBeInTheDocument();
    fireEvent.blur(link);
    expect(screen.queryByRole("tooltip")).toBeNull();
  });
});
