import { render, screen } from "@testing-library/react";
import { NextIntlClientProvider } from "next-intl";
import type { ReactNode } from "react";
import { expect, it } from "vitest";
import { AuthorByline } from "./author-byline";

function Locale({ children }: { children: ReactNode }) {
  return <NextIntlClientProvider locale="tr" timeZone="UTC">{children}</NextIntlClientProvider>;
}

it("yüklenirken ve profil erişilemediğinde kimlik veya profil bağlantısı göstermez", () => {
  const unavailableLabel = "Silinmiş veya erişilemeyen kullanıcı";
  const { rerender } = render(<AuthorByline profile={undefined} resolved={false} unavailableLabel={unavailableLabel} />, { wrapper: Locale });
  expect(screen.getByTestId("author-skeleton")).toHaveAttribute("aria-hidden", "true");
  rerender(<AuthorByline profile={undefined} resolved unavailableLabel={unavailableLabel} />);
  expect(screen.getByText(unavailableLabel)).toBeVisible();
  expect(screen.queryByRole("link")).toBeNull();
});

it("görünen adı düz metin olarak işler ve profil bağlantısını sahipliğe göre seçer", () => {
  const profile = { userId: "author-1", displayName: "<b>Yazar</b>", username: "yazar", avatarUrl: null };
  const { rerender } = render(<AuthorByline profile={profile} resolved unavailableLabel="Erişilemiyor" />, { wrapper: Locale });
  expect(screen.getByText("<b>Yazar</b>")).toBeVisible();
  expect(screen.getByRole("link")).toHaveAttribute("href", "/tr/oyuncular/author-1");
  rerender(<AuthorByline profile={profile} resolved unavailableLabel="Erişilemiyor" own />);
  expect(screen.getByRole("link")).toHaveAttribute("href", "/tr/profil");
});
