import { render, screen, within } from "@testing-library/react";
import { expect, it } from "vitest";
import { FieldError } from "./field-error";
import { StatusPanel } from "./status-panel";

it("alan hatasını erişilebilir açıklama ve canlı uyarı olarak sunar", () => {
  render(<>
    <input aria-label="Başlık" aria-describedby="title-error" aria-invalid />
    <FieldError id="title-error" announcement="alert" icon>Başlık gerekli.</FieldError>
  </>);
  const error = screen.getByRole("alert");
  expect(error).toHaveAttribute("id", "title-error");
  expect(error.querySelector("svg")).toHaveAttribute("aria-hidden", "true");
  expect(screen.getByRole("textbox", { name: "Başlık" })).toHaveAccessibleDescription("Başlık gerekli.");
});

it("durum ve hata duyurularını ayırır ve hata eylemine erişim sağlar", () => {
  const { rerender } = render(<StatusPanel role="status">Yükleniyor.</StatusPanel>);
  expect(screen.getByRole("status")).toHaveTextContent("Yükleniyor.");
  rerender(<StatusPanel role="alert">Bir hata oluştu. <button type="button">Tekrar dene</button></StatusPanel>);
  expect(screen.queryByRole("status")).toBeNull();
  expect(within(screen.getByRole("alert")).getByRole("button", { name: "Tekrar dene" })).toBeEnabled();
});
