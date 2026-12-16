import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { askPermission, claimAlert, playChime, showBrowserNotification } from "./alerts";

const created: Array<{ title: string; onclick: (() => void) | null; close: () => void }> = [];
const requestPermission = vi.fn(async () => "granted");

function stubNotification(permission: string) {
  class FakeNotification {
    static permission = permission;
    static requestPermission = requestPermission;
    onclick: (() => void) | null = null;
    close = vi.fn();
    constructor(public title: string) {
      created.push(this);
    }
  }
  vi.stubGlobal("Notification", FakeNotification);
}

describe("uyarılar", () => {
  beforeEach(() => {
    localStorage.clear();
    created.length = 0;
    requestPermission.mockClear();
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
  });

  it("aynı bildirim yalnız bir kez sahiplenilir", () => {
    expect(claimAlert("n1:1")).toBe(true);
    expect(claimAlert("n1:1")).toBe(false);
    expect(claimAlert("n1:2")).toBe(true);
  });

  it("tarayıcı bildirimi yalnız izin varken ve sekme arkadayken gösterilir", () => {
    const open = vi.fn();
    vi.spyOn(document, "hasFocus").mockReturnValue(false);
    stubNotification("denied");
    showBrowserNotification("Deniz", open);
    expect(created).toHaveLength(0);

    stubNotification("granted");
    showBrowserNotification("Deniz", open);
    expect(created).toHaveLength(1);
    created[0]?.onclick?.();
    expect(open).toHaveBeenCalled();

    vi.spyOn(document, "hasFocus").mockReturnValue(true);
    showBrowserNotification("Deniz", open);
    expect(created).toHaveLength(1);
  });

  it("izin yalnız henüz sorulmadıysa istenir", () => {
    stubNotification("granted");
    askPermission();
    expect(requestPermission).not.toHaveBeenCalled();
    stubNotification("default");
    askPermission();
    expect(requestPermission).toHaveBeenCalledTimes(1);
  });

  it("destek yoksa sessizce geçer", () => {
    vi.stubGlobal("Notification", undefined);
    vi.stubGlobal("AudioContext", undefined);
    expect(() => {
      askPermission();
      showBrowserNotification("Deniz", vi.fn());
      playChime();
    }).not.toThrow();
  });

  it("kısa bir ton çalar", () => {
    const oscillator = { frequency: { value: 0 }, connect: vi.fn(), start: vi.fn(), stop: vi.fn(), onended: null };
    const gain = { gain: { setValueAtTime: vi.fn(), exponentialRampToValueAtTime: vi.fn() }, connect: vi.fn() };
    vi.stubGlobal(
      "AudioContext",
      class {
        currentTime = 0;
        state = "running";
        destination = {};
        resume = vi.fn(async () => undefined);
        createOscillator = () => oscillator;
        createGain = () => gain;
      }
    );
    playChime();
    expect(oscillator.start).toHaveBeenCalled();
    expect(oscillator.stop).toHaveBeenCalled();
  });
});
