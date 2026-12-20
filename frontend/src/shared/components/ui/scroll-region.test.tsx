import { render, screen, within } from "@testing-library/react";
import { expect, it } from "vitest";
import { ScrollRegion } from "./scroll-region";

it("odaklanabilir alan içinde tablonun semantik yapısını korur", () => {
  render(<ScrollRegion label="Sonuçlar">
    <table><caption>Ölçümler</caption><tbody><tr><th scope="row">FPS</th><td>60</td></tr></tbody></table>
  </ScrollRegion>);
  const region = screen.getByRole("region", { name: "Sonuçlar" });
  expect(region).toHaveAttribute("tabindex", "0");
  expect(within(region).getByRole("table", { name: "Ölçümler" })).toBeVisible();
});
