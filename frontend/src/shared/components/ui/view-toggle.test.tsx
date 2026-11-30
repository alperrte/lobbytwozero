import { fireEvent, render, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import { ViewToggle } from "./view-toggle";

describe("ViewToggle", () => {
  it("shows visible Grid and List text and reports the chosen view", () => {
    const onChange = vi.fn();
    render(<ViewToggle value="grid" onChange={onChange} groupLabel="View" gridLabel="Grid" listLabel="List" />);
    expect(screen.getByRole("group", { name: "View" })).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Grid" })).toHaveAttribute("aria-pressed", "true");
    expect(screen.getByRole("button", { name: "List" })).toHaveAttribute("aria-pressed", "false");
    expect(screen.getByText("List")).toBeVisible();
    fireEvent.click(screen.getByRole("button", { name: "List" }));
    expect(onChange).toHaveBeenCalledWith("list");
  });
});
