import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { MAX_VOICE_MS, startVoiceRecording, toWaveform, voiceMimeType } from "./voice-recorder";

const stopTrack = vi.fn();
const recorders: FakeRecorder[] = [];

class FakeRecorder {
  static supported = ["audio/webm;codecs=opus"];
  static isTypeSupported(type: string) {
    return FakeRecorder.supported.includes(type);
  }
  state = "inactive";
  ondataavailable: ((event: { data: Blob }) => void) | null = null;
  onstop: (() => void) | null = null;
  constructor(
    public stream: unknown,
    public options: { mimeType: string; audioBitsPerSecond: number }
  ) {
    recorders.push(this);
  }
  start() {
    this.state = "recording";
  }
  stop() {
    this.state = "inactive";
    this.ondataavailable?.({ data: new Blob(["ses"]) });
    this.onstop?.();
  }
}

beforeEach(() => {
  vi.useFakeTimers();
  stopTrack.mockReset();
  recorders.length = 0;
  FakeRecorder.supported = ["audio/webm;codecs=opus"];
  vi.stubGlobal("MediaRecorder", FakeRecorder);
  Object.defineProperty(navigator, "mediaDevices", {
    configurable: true,
    value: { getUserMedia: vi.fn(async () => ({ getTracks: () => [{ stop: stopTrack }] })) }
  });
});

afterEach(() => {
  vi.useRealTimers();
  vi.unstubAllGlobals();
});

describe("voiceMimeType", () => {
  it("sunucunun kabul ettiği Opus kaplarını seçer; desteklenmiyorsa null", () => {
    expect(voiceMimeType()).toBe("audio/webm;codecs=opus");
    FakeRecorder.supported = ["audio/ogg;codecs=opus"];
    expect(voiceMimeType()).toBe("audio/ogg;codecs=opus");
    FakeRecorder.supported = ["audio/mp4"];
    expect(voiceMimeType()).toBeNull();
    vi.stubGlobal("MediaRecorder", undefined);
    expect(voiceMimeType()).toBeNull();
  });
});

describe("toWaveform", () => {
  it("her zaman 64 adet 0-100 tam sayı verir", () => {
    for (const levels of [[], [0.2], Array.from({ length: 1200 }, (_, index) => index / 1200)]) {
      const bars = toWaveform(levels);
      expect(bars).toHaveLength(64);
      expect(bars.every((value) => Number.isInteger(value) && value >= 0 && value <= 100)).toBe(true);
    }
  });

  it("en yüksek düzeyi 100'e ölçekler", () => {
    const bars = toWaveform([0, 0.25, 0.5]);
    expect(bars[0]).toBe(0);
    expect(bars.at(-1)).toBe(100);
    expect(Math.max(...bars)).toBe(100);
  });
});

describe("startVoiceRecording", () => {
  it("32 kbit/sn kaydeder; durunca parametresiz türle blob verir ve mikrofonu bırakır", async () => {
    const recording = await startVoiceRecording(() => undefined);
    expect(recorders[0]?.options).toEqual({ mimeType: "audio/webm;codecs=opus", audioBitsPerSecond: 32_000 });
    vi.advanceTimersByTime(2_000);
    const clip = await recording.stop();
    expect(clip.blob.type).toBe("audio/webm");
    expect(clip.durationMs).toBeGreaterThanOrEqual(2_000);
    expect(clip.waveform).toHaveLength(64);
    expect(stopTrack).toHaveBeenCalled();
  });

  it("iki dakikada kendiliğinden durur", async () => {
    const onLimit = vi.fn();
    const recording = await startVoiceRecording(onLimit);
    vi.advanceTimersByTime(MAX_VOICE_MS);
    expect(onLimit).toHaveBeenCalled();
    expect(recorders[0]?.state).toBe("inactive");
    await expect(recording.stop()).resolves.toMatchObject({ durationMs: MAX_VOICE_MS });
  });

  it("vazgeçince mikrofon bırakılır", async () => {
    const recording = await startVoiceRecording(() => undefined);
    recording.cancel();
    expect(recorders[0]?.state).toBe("inactive");
    expect(stopTrack).toHaveBeenCalled();
  });
});
