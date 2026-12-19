import { fireEvent, render, screen, within } from "@testing-library/react";
import { expect, it, vi } from "vitest";
import { PageNavigation } from "./page-navigation";

it("sayfa sınırlarında eylemleri kapatır ve geçerli eylemi çağırır", () => {
  const onPrevious = vi.fn();
  const onNext = vi.fn();
  const props = { label: "Sayfalar", previous: "Önceki", next: "Sonraki", onPrevious, onNext };
  const { rerender } = render(<PageNavigation {...props} hasPrevious={false} hasNext>1 / 2</PageNavigation>);
  const navigation = within(screen.getByRole("navigation", { name: "Sayfalar" }));
  expect(navigation.getByText("1 / 2")).toBeVisible();
  expect(navigation.getByRole("button", { name: "Önceki" })).toBeDisabled();
  fireEvent.click(navigation.getByRole("button", { name: "Sonraki" }));
  expect(onNext).toHaveBeenCalledOnce();

  rerender(<PageNavigation {...props} hasPrevious hasNext={false} />);
  expect(navigation.getByRole("button", { name: "Sonraki" })).toBeDisabled();
  fireEvent.click(navigation.getByRole("button", { name: "Önceki" }));
  expect(onPrevious).toHaveBeenCalledOnce();
});
