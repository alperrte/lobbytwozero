import { describe, expect, it } from "vitest";
import { parseDraft } from "./experience-share";

const valid = { resolution: " 1920X1080 ", preset: "HIGH" as const, fps: "87,5", note: "  " };

describe("experience draft parsing", () => {
  it("normalizes valid values and leaves an empty note out", () => {
    expect(parseDraft(valid)).toEqual({ values: { resolution: "1920x1080", graphicsPreset: "HIGH", avgFps: 87.5 } });
  });
  it("rejects malformed resolution, missing preset and out-of-range FPS", () => {
    expect(parseDraft({ ...valid, resolution: "full hd" })).toEqual({ invalid: "resolution" });
    expect(parseDraft({ ...valid, preset: "" })).toEqual({ invalid: "preset" });
    expect(parseDraft({ ...valid, fps: "" })).toEqual({ invalid: "fps" });
    expect(parseDraft({ ...valid, fps: "0" })).toEqual({ invalid: "fps" });
    expect(parseDraft({ ...valid, fps: "1001" })).toEqual({ invalid: "fps" });
  });
});
