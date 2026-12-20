import { describe, expect, it } from "vitest";
import { ovalButtonClass } from "@/shared/components/ui/button-styles";
import { button, ovalButton, ovalPrimaryButton, primaryButton, subtleButton } from "./hardware-ui";

describe("hardware-ui düğme dışa aktarımları", () => {
  it("eski adlar tek yardımcıya eşlenir; kare düğme kalmaz", () => {
    expect(button).toBe(ovalButtonClass({ variant: "secondary" }));
    expect(ovalButton).toBe(button);
    expect(primaryButton).toBe(ovalButtonClass({ variant: "primary" }));
    expect(ovalPrimaryButton).toBe(primaryButton);
    expect(subtleButton).toBe(ovalButtonClass({ variant: "outline" }));
    for (const value of [button, primaryButton, subtleButton]) expect(value).not.toContain("rounded-control");
  });
});
